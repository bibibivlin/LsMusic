package com.linxyi.lsmusic.playback

import android.content.Intent
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionError
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class LocalPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
        .add(SessionCommand(COMMAND_SLEEP_BOUNDARY, Bundle.EMPTY))
        .add(SessionCommand(COMMAND_QUEUE_CONTROLS, Bundle.EMPTY))
        .build()
    private var playerCommands = queueCommands(previous = false, next = false)
    private var sleepBoundaryToken: String? = null
    private var sleepBoundaryQueueId: String? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            setHandleAudioBecomingNoisy(true)
        }
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_IDLE) clearSleepBoundary(player, completed = false)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (sleepBoundaryQueueId != null && mediaItem?.mediaId != sleepBoundaryQueueId) {
                    clearSleepBoundary(player, completed = false)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (sleepBoundaryToken == null || playWhenReady) return
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    clearSleepBoundary(player, completed = true)
                    player.stop()
                    player.seekTo(0L)
                } else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    clearSleepBoundary(player, completed = false)
                }
            }
        })
        // A drag updates the app queue without moving a live ExoPlayer item. Route
        // system skip commands through that same queue, including shuffle/repeat.
        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun seekToNext() = skip(next = true)
            override fun seekToNextMediaItem() = skip(next = true)
            override fun seekToPrevious() = skip(next = false)
            override fun seekToPreviousMediaItem() = skip(next = false)

            // Expose both capabilities to MediaSession. Its per-controller command
            // mask below decides which skips the application queue actually allows.
            override fun getAvailableCommands(): Player.Commands {
                val commands = super.getAvailableCommands()
                if (currentMediaItem == null) return commands
                return commands.buildUpon().addAll(
                    Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                ).build()
            }

            override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

            // ForwardingPlayer normally delivers ExoPlayer's raw command set to
            // listeners. After a removal that can hide skips even when our queue
            // allows them. Keep change notifications consistent with the getter.
            private val listeners = mutableMapOf<Player.Listener, Player.Listener>()

            override fun addListener(listener: Player.Listener) {
                val wrapper = listeners.getOrPut(listener) {
                    object : Player.Listener by listener {
                        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
                            listener.onAvailableCommandsChanged(getAvailableCommands())
                        }
                    }
                }
                super.addListener(wrapper)
            }

            override fun removeListener(listener: Player.Listener) {
                listeners.remove(listener)?.let { super.removeListener(it) }
            }

            private fun skip(next: Boolean) {
                val item = currentMediaItem ?: return
                val owner = item.mediaMetadata.extras?.getString(EXTRA_OWNER) ?: return
                sendBroadcast(Intent(ACTION_QUEUE_SKIP).setPackage(packageName).apply {
                    putExtra(EXTRA_OWNER, owner)
                    putExtra(EXTRA_QUEUE_ID, item.mediaId)
                    putExtra(EXTRA_NEXT, next)
                })
            }
        }
        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(PlaybackNotificationIntent.create(this))
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
                    MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .setAvailablePlayerCommands(playerCommands)
                        .build()

                // The queue and alarm live in the owner's ViewModel. When it is finally
                // cleared, don't leave ExoPlayer repeating its last item indefinitely.
                override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
                    if (!ownsCurrentItem(controller, player)) return
                    player.stop()
                    player.clearMediaItems()
                    stopSelf()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle,
                ): ListenableFuture<SessionResult> {
                    if (!ownsCurrentItem(controller, player)) {
                        return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
                    }
                    val queueId = args.getString(EXTRA_QUEUE_ID)
                    if (customCommand.customAction == COMMAND_QUEUE_CONTROLS) {
                        if (queueId == null || player.currentMediaItem?.mediaId != queueId) {
                            return Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
                        }
                        val commands = queueCommands(args.getBoolean(EXTRA_PREVIOUS), args.getBoolean(EXTRA_NEXT))
                        if (commands != playerCommands) {
                            playerCommands = commands
                            session.connectedControllers.forEach {
                                session.setAvailableCommands(it, sessionCommands, commands)
                            }
                        }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    if (customCommand.customAction != COMMAND_SLEEP_BOUNDARY) {
                        return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
                    }
                    val token = args.getString(EXTRA_TIMER_TOKEN)
                    if (token != null && player.currentMediaItem?.mediaId != queueId) {
                        return Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
                    }
                    sleepBoundaryToken = token
                    sleepBoundaryQueueId = queueId
                    player.pauseAtEndOfMediaItems = token != null
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SHUTDOWN) {
            releasePlayback()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun queueCommands(previous: Boolean, next: Boolean): Player.Commands =
        MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
            .removeIf(Player.COMMAND_SEEK_TO_PREVIOUS, !previous)
            .removeIf(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, !previous)
            .removeIf(Player.COMMAND_SEEK_TO_NEXT, !next)
            .removeIf(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, !next)
            .build()

    private fun ownsCurrentItem(controller: MediaSession.ControllerInfo, player: Player): Boolean {
        if (controller.uid != applicationInfo.uid) return false
        return ownsLocalPlayback(
            controller.connectionHints.getString(EXTRA_OWNER),
            player.currentMediaItem?.mediaMetadata?.extras?.getString(EXTRA_OWNER),
        )
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // MediaSessionService would otherwise keep a playing foreground session alive.
        pauseAllPlayersAndStopSelf()
        mediaSession?.player?.clearMediaItems()
    }

    override fun onDestroy() {
        releasePlayback()
        super.onDestroy()
    }

    private fun releasePlayback() {
        mediaSession?.run {
            player.stop()
            player.clearMediaItems()
            player.release()
            release()
        }
        mediaSession = null
    }

    private fun clearSleepBoundary(player: ExoPlayer, completed: Boolean) {
        val token = sleepBoundaryToken ?: return
        sleepBoundaryToken = null
        sleepBoundaryQueueId = null
        player.pauseAtEndOfMediaItems = false
        sendBroadcast(Intent(ACTION_SLEEP_BOUNDARY).setPackage(packageName).apply {
            putExtra(EXTRA_TIMER_TOKEN, token)
            putExtra(EXTRA_COMPLETED, completed)
        })
    }

    companion object {
        const val ACTION_QUEUE_SKIP = "com.linxyi.lsmusic.action.LOCAL_QUEUE_SKIP"
        const val COMMAND_QUEUE_CONTROLS = "com.linxyi.lsmusic.command.QUEUE_CONTROLS"
        const val EXTRA_PREVIOUS = "local_queue_previous"
        const val EXTRA_NEXT = "local_queue_next"
        const val EXTRA_OWNER = "local_playback_owner"
        const val COMMAND_SLEEP_BOUNDARY = "com.linxyi.lsmusic.command.SLEEP_BOUNDARY"
        const val ACTION_SLEEP_BOUNDARY = "com.linxyi.lsmusic.action.SLEEP_BOUNDARY"
        const val EXTRA_TIMER_TOKEN = "sleep_timer_token"
        const val EXTRA_QUEUE_ID = "sleep_queue_id"
        const val EXTRA_COMPLETED = "sleep_completed"
        const val ACTION_SHUTDOWN = "com.linxyi.lsmusic.action.SHUTDOWN_LOCAL_PLAYBACK"
    }
}

/** A controller from a closed task must not stop or rearm a newer playback session. */
internal fun ownsLocalPlayback(controllerOwner: String?, currentOwner: String?): Boolean =
    !controllerOwner.isNullOrBlank() && controllerOwner == currentOwner
