package com.linxyi.lsmusic.ui

import android.content.Context
import android.content.Intent
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.DlnaController
import com.linxyi.lsmusic.dlna.DlnaDevice
import com.linxyi.lsmusic.playback.cast.SystemAudioCastService
import com.linxyi.lsmusic.playback.cast.SystemAudioFormat
import com.linxyi.lsmusic.playback.cast.SystemAudioStreamProfile
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class SystemAudioCastPhase { CHECKING_FORMAT, CONSENT, PREPARING, CONNECTING, CASTING }

data class SystemAudioCastSession(
    val id: String,
    val rendererId: String,
    val phase: SystemAudioCastPhase = SystemAudioCastPhase.CONSENT,
) {
    internal val hasAssignedStream: Boolean
        get() = phase == SystemAudioCastPhase.CONNECTING || phase == SystemAudioCastPhase.CASTING
}

internal class SystemAudioCastController(
    private val context: Context,
    private val dlna: DlnaController,
    private val scope: CoroutineScope,
    private val onChanged: (SystemAudioCastSession?) -> Unit,
    private val onError: (UiText) -> Unit,
) {
    private var profile: SystemAudioStreamProfile? = null
    private var formatCheck: Job? = null
    @Volatile private var session: SystemAudioCastSession? = null
        set(value) {
            field = value
            onChanged(value)
        }

    fun request(rendererId: String, preferred: SystemAudioFormat, lowLatency: Boolean = true): String? {
        if (session != null) return null
        val attempt = SystemAudioCastSession(UUID.randomUUID().toString(), rendererId, SystemAudioCastPhase.CHECKING_FORMAT)
        session = attempt
        formatCheck = scope.launch {
            val selected = dlna.systemAudioProfile(rendererId, preferred, lowLatency)
            if (session?.id != attempt.id) return@launch
            profile = selected
            if (selected == null) {
                session = null
                onError(UiText.Resource(R.string.system_audio_format_unsupported))
            } else session = attempt.copy(phase = SystemAudioCastPhase.CONSENT)
        }
        return attempt.id
    }

    fun setPhoneMuted(muted: Boolean) {
        val active = session ?: return
        if (active.phase == SystemAudioCastPhase.PREPARING || active.hasAssignedStream) {
            try {
                SystemAudioCastService.setPhoneMuted(context, active.id, muted)
            } catch (_: IllegalStateException) {
                onError(UiText.Resource(R.string.system_audio_mute_unavailable))
            }
        }
    }

    fun authorize(id: String, grant: Intent?, renderer: DlnaDevice?, permissionDenied: Boolean, mutePhone: Boolean = false) {
        val attempt = session?.takeIf { it.id == id && it.phase == SystemAudioCastPhase.CONSENT } ?: return
        val format = checkNotNull(profile)
        if (grant == null || renderer?.id != attempt.rendererId) {
            session = null
            if (permissionDenied) onError(UiText.Resource(R.string.system_audio_permission_denied))
            return
        }
        val route = dlna.streamRoute(renderer.id)
        if (route == null) {
            session = null
            onError(UiText.Resource(R.string.error_renderer_unavailable))
            return
        }
        session = attempt.copy(phase = SystemAudioCastPhase.PREPARING)
        var playAccepted = false
        var receivingAudio = false
        val assigned = AtomicReference<String?>(null)
        fun updateStreaming() {
            if (session?.id == id && playAccepted && receivingAudio) {
                session = attempt.copy(phase = SystemAudioCastPhase.CASTING)
            }
        }
        try {
            SystemAudioCastService.start(context, id, grant, route.localAddress, route.rendererHost, renderer.name, format, mutePhone,
                onReady = { uri, actual ->
                    if (session?.id == id) {
                        assigned.set(uri)
                        playAccepted = false
                        receivingAudio = false
                        session = attempt.copy(phase = SystemAudioCastPhase.CONNECTING)
                        dlna.playLiveAudio(renderer.id, uri, actual, isCurrent = { session?.id == id && assigned.get() == uri }, onPlaying = {
                            scope.launch {
                                if (assigned.get() == uri) {
                                    playAccepted = true
                                    updateStreaming()
                                }
                            }
                        }) { error ->
                            scope.launch {
                                if (session?.id != id || !assigned.compareAndSet(uri, null)) return@launch
                                if (actual == SystemAudioStreamProfile.HLS_AAC) {
                                    try {
                                        SystemAudioCastService.useCompatibleWav(context, id)
                                        return@launch
                                    } catch (_: IllegalStateException) {
                                        // Android may already have ended the service.
                                    }
                                }
                                stop(sendRendererStop = false)
                                onError(error)
                            }
                        }
                    }
                },
                onStreaming = { uri ->
                    if (assigned.get() == uri) {
                        receivingAudio = true
                        updateStreaming()
                    }
                },
                onMuteUnavailable = { if (session?.id == id) onError(UiText.Resource(R.string.system_audio_mute_unavailable)) },
                onEnded = { error ->
                    if (session?.id == id) {
                        // Let a receiver finish its buffered tail or continue playing a newly selected source.
                        val stoppedReading = error == R.string.system_audio_renderer_timeout || error == R.string.system_audio_wav_finished
                        stop(sendRendererStop = !stoppedReading, serviceEnded = true)
                        if (error != 0) onError(UiText.Resource(error))
                    }
                },
            )
        } catch (_: RuntimeException) {
            session = null
            onError(UiText.Resource(R.string.system_audio_capture_failed))
        }
    }

    /** Import and exit use the returned renderer for their existing, awaited Stop command. */
    fun stop(sendRendererStop: Boolean = true, serviceEnded: Boolean = false): String? {
        val previous = session ?: return null
        session = null
        formatCheck?.cancel()
        formatCheck = null
        profile = null
        if (!serviceEnded && (previous.phase == SystemAudioCastPhase.PREPARING || previous.hasAssignedStream)) {
            SystemAudioCastService.stop(context, previous.id)
        }
        val renderer = previous.rendererId.takeIf { previous.hasAssignedStream }
        if (sendRendererStop && renderer != null) dlna.stop(renderer)
        return renderer
    }
}
