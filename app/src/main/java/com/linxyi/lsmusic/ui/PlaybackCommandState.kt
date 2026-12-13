package com.linxyi.lsmusic.ui

import com.linxyi.lsmusic.dlna.RemotePlaybackState

internal data class PlaybackCommandIdentity(
    val rendererId: String?,
    val queueId: String?,
    val playbackGeneration: Long,
    val commandGeneration: Long,
)

/** A buffering player can still resume without another user command. */
internal fun LsMusicUiState.withLocalPlayback(
    stopped: Boolean,
    playWhenReady: Boolean,
    isPlaying: Boolean,
): LsMusicUiState = copy(
    playbackState = when {
        stopped -> RemotePlaybackState.STOPPED
        playWhenReady -> RemotePlaybackState.PLAYING
        else -> RemotePlaybackState.PAUSED
    },
    awaitingPlayback = !stopped && playWhenReady && !isPlaying,
)

/** Without transport state only an advancing position can confirm playback. */
internal fun LsMusicUiState.withoutPlaybackConfirmation(
    positionOnly: Long? = null,
    duration: Long = durationMs,
): LsMusicUiState = copy(
    awaitingPlayback = playbackState == RemotePlaybackState.PLAYING &&
        (positionOnly == null || positionOnly <= positionMs),
    positionMs = positionOnly ?: positionMs,
    durationMs = duration,
)
