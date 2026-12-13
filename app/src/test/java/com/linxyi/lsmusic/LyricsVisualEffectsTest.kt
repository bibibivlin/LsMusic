package com.linxyi.lsmusic

import com.linxyi.lsmusic.lyrics.LyricsLine
import com.linxyi.lsmusic.lyrics.TimedWord
import com.linxyi.lsmusic.ui.lyricsFrameDelayMs
import com.linxyi.lsmusic.ui.lyricsStaggerOffsetDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsVisualEffectsTest {
    @Test
    fun clockSkipsFramesUntilNextLineUnlessAnActiveWordIsAnimating() {
        val lines = listOf(
            LyricsLine("a", 1_000L, original = "a", words = listOf(TimedWord("a", 1_000L, 500L))),
            LyricsLine("b", 2_000L, original = "b"),
        )

        assertEquals(900L, lyricsFrameDelayMs(lines, 100L, sweepEnabled = true))
        assertEquals(0L, lyricsFrameDelayMs(lines, 1_200L, sweepEnabled = true))
        assertEquals(800L, lyricsFrameDelayMs(lines, 1_200L, sweepEnabled = false))
        assertEquals(500L, lyricsFrameDelayMs(lines, 1_500L, sweepEnabled = true))
        assertNull(lyricsFrameDelayMs(lines, 2_000L, sweepEnabled = true))
        assertNull(lyricsFrameDelayMs(listOf(LyricsLine("x", null, original = "x")), 0L, sweepEnabled = true))
    }

    @Test
    fun staggerAlwaysMovesInOneDirectionAndStopsGrowingAtTheLimit() {
        val offsets = (0..6).map(::lyricsStaggerOffsetDp)

        assertEquals(listOf(0f, 4f, 8f, 12f, 12f, 12f, 12f), offsets)
        assertTrue(offsets.zipWithNext().all { (first, second) -> second >= first })
    }
}
