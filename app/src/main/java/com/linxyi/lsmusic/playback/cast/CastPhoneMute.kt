package com.linxyi.lsmusic.playback.cast

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.IOException

/** Android retains the last audible media volume for each output while STREAM_MUSIC is muted. */
internal class CastPhoneMute(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val marker = File(context.noBackupFilesDir, MARKER)
    private val handler = Handler(Looper.getMainLooper())
    private var ownsMute = false
    private val checkOverride = object : Runnable {
        override fun run() {
            if (!ownsMute) return
            if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) handler.postDelayed(this, 500)
            else forget() // The user changed the media volume. Leave their new choice alone at Stop.
        }
    }

    fun setMuted(muted: Boolean): Boolean {
        if (!muted) return restore()
        if (ownsMute || audio.isStreamMute(AudioManager.STREAM_MUSIC) || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return true
        if (audio.isVolumeFixed) return false
        return try {
            // A killed projection service cannot unmute in onDestroy. Record ownership before the system call.
            marker.createNewFile()
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
            ownsMute = audio.isStreamMute(AudioManager.STREAM_MUSIC)
            if (ownsMute) handler.postDelayed(checkOverride, 500) else forget()
            ownsMute
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            forget()
            false
        }
    }

    fun restore(): Boolean {
        handler.removeCallbacks(checkOverride)
        if (!ownsMute) return true
        return try {
            if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
            if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) return false
            forget()
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun forget() {
        ownsMute = false
        marker.delete()
    }

    companion object {
        private const val MARKER = "system-audio-owned-media-mute"

        fun recover(context: Context) {
            if (File(context.noBackupFilesDir, MARKER).exists()) {
                CastPhoneMute(context).apply { ownsMute = true }.restore()
            }
        }
    }
}
