package com.linxyi.lsmusic.playback.cast

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.ResultReceiver
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.playback.PlaybackNotificationIntent
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SystemAudioCastService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sessionId: String? = null
    private var receiver: ResultReceiver? = null
    private var projection: MediaProjection? = null
    private var captureJob: Job? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private val phoneMute by lazy { CastPhoneMute(this) }
    private var wavRequested: AtomicBoolean? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.identifier
        if (intent?.action == ACTION_USE_WAV) {
            if (sessionId == null) stopSelf(startId)
            else if (id == sessionId) wavRequested?.set(true)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_MUTE) {
            if (sessionId == null) stopSelf(startId)
            else if (id == sessionId) applyPhoneMute(intent.getBooleanExtra(EXTRA_MUTE, false))
            return START_NOT_STICKY
        }
        if (intent == null || id == null || intent.action != ACTION_START) {
            if (id == sessionId || sessionId == null) finishSession()
            return START_NOT_STICKY
        }
        if (sessionId == id) return START_NOT_STICKY
        releaseSession()
        sessionId = id
        receiver = IntentCompat.getParcelableExtra(intent, EXTRA_RECEIVER, ResultReceiver::class.java)
        try {
            showNotification(id, intent.getStringExtra(EXTRA_NAME).orEmpty())
            val grant = requireNotNull(IntentCompat.getParcelableExtra(intent, EXTRA_GRANT, Intent::class.java))
            val manager = getSystemService(MediaProjectionManager::class.java)
            val mediaProjection = requireNotNull(manager.getMediaProjection(Activity.RESULT_OK, grant))
            projection = mediaProjection
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (sessionId == id) finishSession()
                }
            }
            projectionCallback = callback
            mediaProjection.registerCallback(callback, Handler(mainLooper))
            val localAddress = requireNotNull(intent.getByteArrayExtra(EXTRA_ADDRESS))
            val peer = requireNotNull(intent.getStringExtra(EXTRA_PEER))
            val format = SystemAudioStreamProfile.valueOf(requireNotNull(intent.getStringExtra(EXTRA_FORMAT)))
            val events = requireNotNull(receiver)
            val useWav = AtomicBoolean(false)
            wavRequested = useWav
            applyPhoneMute(intent.getBooleanExtra(EXTRA_MUTE, false))
            captureJob = scope.launch {
                try {
                    val reason = capture(mediaProjection, localAddress, peer, format, events, useWav)
                    if (sessionId == id) finishSession(reason)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (sessionId == id) finishSession(R.string.system_audio_capture_failed)
                }
            }
        } catch (_: Exception) {
            finishSession(R.string.system_audio_capture_failed)
        }
        return START_NOT_STICKY
    }

    private suspend fun capture(
        mediaProjection: MediaProjection,
        localAddress: ByteArray,
        peer: String,
        format: SystemAudioStreamProfile,
        events: ResultReceiver,
        useWav: AtomicBoolean,
    ) = withContext(Dispatchers.IO) {
        val configuration = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .excludeUid(Process.myUid())
            .build()
        check(checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val input = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(CAST_SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
        val minimum = AudioRecord.getMinBufferSize(CAST_SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0)
        val samples = ShortArray(CAST_SAMPLE_RATE / 50 * CAST_CHANNELS)
        val recorder = AudioRecord.Builder().setAudioFormat(input).setAudioPlaybackCaptureConfig(configuration)
            .setBufferSizeInBytes(maxOf(minimum, samples.size * Short.SIZE_BYTES * 4)).build()
        try {
            val address = InetAddress.getByAddress(localAddress)
            val peers = InetAddress.getAllByName(peer).toSet()
            val streaming: (String) -> Unit = { uri -> events.send(STREAMING, Bundle().apply { putString(EXTRA_URI, uri) }) }
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val pcmFormat = if (format == SystemAudioStreamProfile.HLS_AAC) {
                SystemAudioStreamServer(address, peers, format, onFirstAudioWrite = streaming).use { server ->
                    if (!streamHls(recorder, samples, server, events, useWav)) return@withContext R.string.system_audio_renderer_timeout
                }
                currentCoroutineContext().ensureActive()
                SystemAudioStreamProfile.X_WAV
            } else format
            SystemAudioStreamServer(address, peers, pcmFormat, onFirstAudioWrite = streaming).use { server ->
                server.start()
                notifyReady(events, server.uri, pcmFormat)
                while (currentCoroutineContext().isActive && server.millisSinceLastWrite < RECEIVER_TIMEOUT_MS) {
                    val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_NON_BLOCKING)
                    check(count >= 0)
                    if (count == 0) delay(10) else server.publish(pcmFormat.encode(samples, count))
                }
                if (server.finishedFiniteStream) R.string.system_audio_wav_finished else R.string.system_audio_renderer_timeout
            }
        } finally {
            recorder.release()
        }
    }

    /** A rejected playlist or encoder startup can fall back within this same capture grant. */
    private suspend fun streamHls(
        recorder: AudioRecord,
        samples: ShortArray,
        server: SystemAudioStreamServer,
        events: ResultReceiver,
        useWav: AtomicBoolean,
    ): Boolean {
        val playlist = checkNotNull(server.hls)
        try {
            LiveAacEncoder(playlist).use { encoder ->
                server.start()
                var announced = false
                while (currentCoroutineContext().isActive && !useWav.get() && server.millisSinceLastWrite < RECEIVER_TIMEOUT_MS) {
                    val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_NON_BLOCKING)
                    check(count >= 0)
                    if (count == 0) delay(10) else encoder.encode(samples, count)
                    if (!announced && playlist.ready) {
                        announced = true
                        notifyReady(events, server.uri, SystemAudioStreamProfile.HLS_AAC)
                    }
                }
                // After a working stream disconnects, let the renderer keep its new source.
                return useWav.get() || !announced
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return true
        }
    }

    private fun notifyReady(events: ResultReceiver, uri: String, format: SystemAudioStreamProfile) {
        events.send(READY, Bundle().apply {
            putString(EXTRA_URI, uri)
            putString(EXTRA_FORMAT, format.name)
        })
    }

    private fun showNotification(id: String, rendererName: String) {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.system_audio_cast), NotificationManager.IMPORTANCE_LOW),
        )
        val stop = PendingIntent.getService(this, 0, stopIntent(this, id), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.system_audio_cast))
            .setContentText(rendererName)
            .setContentIntent(PlaybackNotificationIntent.create(this))
            .setOngoing(true)
            .addAction(android.R.drawable.ic_delete, getString(R.string.system_audio_stop), stop)
            .build()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private fun releaseSession(error: Int = 0) {
        if (!phoneMute.restore()) receiver?.send(MUTE_UNAVAILABLE, Bundle.EMPTY)
        sessionId = null
        wavRequested = null
        captureJob?.cancel()
        captureJob = null
        projectionCallback?.let { projection?.unregisterCallback(it) }
        projectionCallback = null
        projection?.stop()
        projection = null
        receiver?.send(ENDED, Bundle().apply { putInt(EXTRA_ERROR, error) })
        receiver = null
    }

    private fun applyPhoneMute(muted: Boolean) {
        if (!phoneMute.setMuted(muted)) receiver?.send(MUTE_UNAVAILABLE, Bundle.EMPTY)
    }

    private fun finishSession(error: Int = 0) {
        releaseSession(error)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) = finishSession()

    override fun onDestroy() {
        releaseSession()
        scope.cancel()
        super.onDestroy()
    }

    internal companion object {
        private const val ACTION_START = "system-audio-start"
        private const val ACTION_STOP = "system-audio-stop"
        private const val ACTION_MUTE = "system-audio-mute"
        private const val ACTION_USE_WAV = "system-audio-use-wav"
        private const val EXTRA_MUTE = "mute-phone"
        private const val EXTRA_RECEIVER = "receiver"
        private const val EXTRA_GRANT = "grant"
        private const val EXTRA_ADDRESS = "address"
        private const val EXTRA_PEER = "peer"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_FORMAT = "format"
        private const val EXTRA_URI = "uri"
        private const val EXTRA_ERROR = "error"
        private const val READY = 1
        private const val ENDED = 2
        private const val STREAMING = 3
        private const val MUTE_UNAVAILABLE = 4
        private const val CHANNEL = "system-audio-cast"
        private const val NOTIFICATION_ID = 5024
        private const val RECEIVER_TIMEOUT_MS = 30_000L

        private fun stopIntent(context: Context, id: String) =
            Intent(context, SystemAudioCastService::class.java).setAction(ACTION_STOP).setIdentifier(id)

        fun setPhoneMuted(context: Context, id: String, muted: Boolean) {
            context.startService(Intent(context, SystemAudioCastService::class.java)
                .setAction(ACTION_MUTE).setIdentifier(id).putExtra(EXTRA_MUTE, muted))
        }

        fun useCompatibleWav(context: Context, id: String) {
            context.startService(Intent(context, SystemAudioCastService::class.java).setAction(ACTION_USE_WAV).setIdentifier(id))
        }

        fun stop(context: Context, id: String) {
            val intent = stopIntent(context, id)
            try {
                context.startService(intent)
            } catch (_: IllegalStateException) {
                // Android may already have demoted the service when consent is revoked in the background.
                context.stopService(intent)
            }
        }

        fun start(
            context: Context,
            id: String,
            grant: Intent,
            address: InetAddress,
            peer: String,
            rendererName: String,
            format: SystemAudioStreamProfile,
            mutePhone: Boolean,
            onReady: (String, SystemAudioStreamProfile) -> Unit,
            onStreaming: (String) -> Unit,
            onMuteUnavailable: () -> Unit,
            onEnded: (Int) -> Unit,
        ) {
            val receiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: Bundle) {
                    when (resultCode) {
                        READY -> resultData.getString(EXTRA_URI)?.let {
                            onReady(it, SystemAudioStreamProfile.valueOf(requireNotNull(resultData.getString(EXTRA_FORMAT))))
                        }
                        STREAMING -> resultData.getString(EXTRA_URI)?.let(onStreaming)
                        MUTE_UNAVAILABLE -> onMuteUnavailable()
                        ENDED -> onEnded(resultData.getInt(EXTRA_ERROR))
                    }
                }
            }
            val intent = Intent(context, SystemAudioCastService::class.java).setAction(ACTION_START).setIdentifier(id)
                .putExtra(EXTRA_RECEIVER, receiver).putExtra(EXTRA_GRANT, grant)
                .putExtra(EXTRA_ADDRESS, address.address).putExtra(EXTRA_PEER, peer)
                .putExtra(EXTRA_NAME, rendererName).putExtra(EXTRA_FORMAT, format.name).putExtra(EXTRA_MUTE, mutePhone)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
