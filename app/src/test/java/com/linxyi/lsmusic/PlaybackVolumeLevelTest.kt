package com.linxyi.lsmusic

import com.linxyi.lsmusic.playback.PlaybackVolumeLevel
import com.linxyi.lsmusic.playback.VolumeDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackVolumeLevelTest {
    @Test
    fun adjusted_usesTheRendererStepAndClampsAtEachEnd() {
        val level = PlaybackVolumeLevel(value = 28, range = 20..60, step = 4)
        assertEquals(24, level.adjusted(VolumeDirection.LOWER).value)
        assertEquals(32, level.adjusted(VolumeDirection.RAISE).value)
        assertEquals(20, level.copy(value = 20).adjusted(VolumeDirection.LOWER).value)
        assertEquals(60, level.copy(value = 60).adjusted(VolumeDirection.RAISE).value)
    }

    @Test
    fun fraction_scalesRelativeToTheReportedMinimumAndMaximum() {
        val level = PlaybackVolumeLevel(value = 40, range = 20..60)
        assertEquals(0.5f, level.fraction, 0f)
        assertEquals(0f, level.copy(value = 20).fraction, 0f)
        assertEquals(1f, level.copy(value = 60).fraction, 0f)
    }
}
