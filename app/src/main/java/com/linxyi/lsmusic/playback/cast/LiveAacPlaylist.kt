package com.linxyi.lsmusic.playback.cast

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/** RFC 8216 packed AAC. Only complete immutable segments are visible to HTTP readers. */
internal class LiveAacPlaylist {
    private val segments = LinkedHashMap<Long, ByteArray>()
    private val pending = ByteArrayOutputStream(40 * 1024)
    private var frames = 0L
    @Volatile var segmentCount = 0L
        private set

    val ready: Boolean get() = segmentCount >= WINDOW

    // The media encoder is the only producer. The HTTP threads never see the partial segment.
    fun append(accessUnit: ByteArray) {
        val length = accessUnit.size + 7
        require(accessUnit.isNotEmpty() && length <= 0x1fff)
        if (frames % FRAMES_PER_SEGMENT == 0L) {
            pending.reset()
            pending.write(timestampTag(frames * 1920L)) // 1024 samples at 48 kHz in the 90 kHz MPEG clock.
        }
        // MPEG-4 AAC-LC, 48 kHz, stereo, one raw data block, no CRC.
        pending.write(0xff)
        pending.write(0xf1)
        pending.write(0x4c)
        pending.write(0x80 or (length ushr 11))
        pending.write(length ushr 3)
        pending.write(((length and 7) shl 5) or 0x1f)
        pending.write(0xfc)
        pending.write(accessUnit)
        frames++
        if (frames % FRAMES_PER_SEGMENT == 0L) {
            val complete = pending.toByteArray()
            synchronized(segments) {
                segments[segmentCount] = complete
                if (segments.size > RETAINED) segments.remove(segments.keys.first())
                segmentCount++
            }
        }
    }

    fun playlist(): ByteArray? = synchronized(segments) {
        if (!ready) return null
        val first = segmentCount - WINDOW
        buildString {
            append("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:1\n#EXT-X-MEDIA-SEQUENCE:").append(first).append('\n')
            for (sequence in first until segmentCount) {
                append("#EXTINF:1.002667,\n").append(sequence).append(".aac\n")
            }
        }.toByteArray(Charsets.US_ASCII)
    }

    fun segment(sequence: Long): ByteArray? = synchronized(segments) { segments[sequence] }

    private fun timestampTag(timestamp: Long): ByteArray {
        val payloadLength = OWNER.size + 1 + Long.SIZE_BYTES
        val tagSize = 10 + payloadLength // This ID3v2.3 tag fits in one synchsafe length byte.
        return ByteBuffer.allocate(10 + tagSize).apply {
            put(byteArrayOf(0x49, 0x44, 0x33, 3, 0, 0, 0, 0, 0, tagSize.toByte()))
            put(byteArrayOf(0x50, 0x52, 0x49, 0x56))
            putInt(payloadLength)
            putShort(0)
            put(OWNER)
            put(0)
            putLong(timestamp and 0x1ffffffffL)
        }.array()
    }

    companion object {
        const val FRAMES_PER_SEGMENT = 47  // 1.002667 seconds at 48 kHz.
        const val WINDOW = 4
        private const val RETAINED = 10 // Allow delayed retries of segments from a previous playlist.
        private val OWNER = "com.apple.streaming.transportStreamTimestamp".toByteArray(Charsets.US_ASCII)
    }
}
