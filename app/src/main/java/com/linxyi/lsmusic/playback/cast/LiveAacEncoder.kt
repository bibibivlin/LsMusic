package com.linxyi.lsmusic.playback.cast

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.SystemClock
import java.nio.ByteOrder

internal class LiveAacEncoder(private val playlist: LiveAacPlaylist) : AutoCloseable {
    private val info = MediaCodec.BufferInfo()
    private var inputFrames = 0L
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also { encoder ->
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, CAST_SAMPLE_RATE, CAST_CHANNELS).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 256_000)
            }
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
        } catch (error: Exception) {
            encoder.release()
            throw error
        }
    }

    fun encode(samples: ShortArray, count: Int) {
        require(count % CAST_CHANNELS == 0)
        var offset = 0
        val deadline = SystemClock.elapsedRealtime() + 1000
        while (offset < count) {
            drain()
            val slot = codec.dequeueInputBuffer(10_000)
            if (slot < 0) {
                check(SystemClock.elapsedRealtime() < deadline) { "AAC encoder stalled" }
                continue
            }
            val buffer = checkNotNull(codec.getInputBuffer(slot))
            buffer.clear()
            val room = buffer.remaining() / (CAST_CHANNELS * Short.SIZE_BYTES) * CAST_CHANNELS
            val length = minOf(count - offset, room)
            check(length > 0)
            buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples, offset, length)
            codec.queueInputBuffer(slot, 0, length * Short.SIZE_BYTES, inputFrames * 1_000_000 / CAST_SAMPLE_RATE, 0)
            inputFrames += length / CAST_CHANNELS
            offset += length
        }
        drain()
    }

    private fun drain() {
        while (true) {
            val slot = codec.dequeueOutputBuffer(info, 0)
            if (slot == MediaCodec.INFO_TRY_AGAIN_LATER) return
            if (slot < 0) continue
            try {
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    val buffer = checkNotNull(codec.getOutputBuffer(slot))
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    playlist.append(ByteArray(info.size).also { buffer.get(it) })
                }
            } finally {
                codec.releaseOutputBuffer(slot, false)
            }
        }
    }

    override fun close() = codec.release()
}
