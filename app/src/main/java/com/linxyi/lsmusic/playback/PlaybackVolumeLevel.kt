package com.linxyi.lsmusic.playback

internal enum class VolumeDirection(val delta: Int) {
    LOWER(-1), RAISE(1),
}

internal data class PlaybackVolumeLevel(
    val value: Int,
    val range: IntRange,
    val step: Int = 1,
) {
    val fraction: Float
        get() = (value - range.first).toFloat() / (range.last - range.first)

    fun adjusted(direction: VolumeDirection): PlaybackVolumeLevel =
        copy(value = (value + direction.delta * step).coerceIn(range))
}
