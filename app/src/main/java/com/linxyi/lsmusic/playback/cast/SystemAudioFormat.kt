package com.linxyi.lsmusic.playback.cast

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal const val CAST_SAMPLE_RATE = 48_000
internal const val CAST_CHANNELS = 2
private const val PCM_FRAME_BYTES = CAST_CHANNELS * Short.SIZE_BYTES
private const val WAV_HEADER_BYTES = 44
// A finite RIFF and HTTP body supports players that require a known WAV length.
private const val COMPAT_WAV_DATA_BYTES = 3L * 60 * 60 * CAST_SAMPLE_RATE * PCM_FRAME_BYTES

enum class SystemAudioFormat { LPCM, WAV }

/** One negotiated representation is used for the samples, the HTTP response and the DIDL resource. */
internal enum class SystemAudioStreamProfile(
    val mimeType: String,
    val extension: String,
    profileName: String?,
) {
    LPCM("audio/L16;rate=$CAST_SAMPLE_RATE;channels=$CAST_CHANNELS", "l16", "LPCM"),
    WAV("audio/wav", "wav", null),
    X_WAV("audio/x-wav", "wav", "WAV"),
    HLS_AAC("application/vnd.apple.mpegurl", "m3u8", null);

    val contentFeatures = if (extension == "m3u8") "*" else profileName?.let { "DLNA.ORG_PN=$it;" }.orEmpty() +
        "DLNA.ORG_OP=00;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01000000000000000000000000000000"

    val contentLength: Long? get() = if (this == X_WAV) COMPAT_WAV_DATA_BYTES + WAV_HEADER_BYTES else null

    internal fun encode(samples: ShortArray, count: Int): ByteArray {
        check(this != HLS_AAC)
        val bytes = ByteArray(count * Short.SIZE_BYTES)
        ByteBuffer.wrap(bytes).order(if (this == LPCM) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer().put(samples, 0, count)
        return bytes
    }

    internal fun streamHeader(): ByteArray {
        check(this != HLS_AAC)
        if (this == LPCM) return byteArrayOf()
        val length = contentLength
        return ByteBuffer.allocate(WAV_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(length?.let { (it - 8).toInt() } ?: -1)
            put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(CAST_CHANNELS.toShort())
            putInt(CAST_SAMPLE_RATE)
            putInt(CAST_SAMPLE_RATE * PCM_FRAME_BYTES)
            putShort(PCM_FRAME_BYTES.toShort())
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(length?.let { (it - WAV_HEADER_BYTES).toInt() } ?: -1)
        }.array()
    }
}

/** Missing ConnectionManager data is common. An explicit list can select the other lossless format. */
internal fun selectSystemAudioProfile(preference: SystemAudioFormat, sink: String?, lowLatency: Boolean = false): SystemAudioStreamProfile? {
    val candidates = when (preference) {
        SystemAudioFormat.LPCM -> listOf(SystemAudioStreamProfile.LPCM, SystemAudioStreamProfile.WAV, SystemAudioStreamProfile.X_WAV)
        SystemAudioFormat.WAV -> listOf(SystemAudioStreamProfile.WAV, SystemAudioStreamProfile.X_WAV, SystemAudioStreamProfile.LPCM)
    }
    val protocols = sink.orEmpty().split(',').map { it.trim().split(':', limit = 4) }
        .filter { it.size == 4 && it[2].isNotBlank() }
    if (protocols.isEmpty()) return candidates.first()
    val types = protocols.filter { it[0].equals("http-get", true) || it[0] == "*" }
        .map { it[2].lowercase().split(';').map(String::trim) }
    fun supports(mime: String, explicit: Boolean = false) = types.any { parts ->
        val type = parts.first()
        (type == mime || !explicit && (type == "*" || type == "audio/*")) &&
            parts.drop(1).all { parameter ->
                val value = parameter.substringAfter('=').trim().trim('"').toIntOrNull()
                when (parameter.substringBefore('=').trim()) {
                    "rate" -> value == CAST_SAMPLE_RATE
                    "channels" -> value == CAST_CHANNELS
                    else -> true
                }
            }
    }
    val selected = candidates.firstOrNull { supports(it.mimeType.substringBefore(';').lowercase()) }
    // Use the live stream when the player advertises AAC alongside compatible WAV.
    return if (lowLatency && selected == SystemAudioStreamProfile.X_WAV && supports("audio/aac", explicit = true)) {
        SystemAudioStreamProfile.HLS_AAC
    } else selected
}
