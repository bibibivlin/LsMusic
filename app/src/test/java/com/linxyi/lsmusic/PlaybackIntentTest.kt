package com.linxyi.lsmusic

import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.dlna.RemotePlaybackState
import com.linxyi.lsmusic.listenbrainz.ListenBrainzPlaybackObservation
import com.linxyi.lsmusic.listenbrainz.ListenBrainzPlaybackReport
import com.linxyi.lsmusic.listenbrainz.ListenBrainzPlaybackTracker
import com.linxyi.lsmusic.ui.LsMusicUiState
import com.linxyi.lsmusic.ui.SleepTimerDeadlineAction
import com.linxyi.lsmusic.ui.SleepTimerPhase
import com.linxyi.lsmusic.ui.SleepTimerState
import com.linxyi.lsmusic.ui.sleepTimerDeadlineAction
import com.linxyi.lsmusic.ui.withLocalPlayback
import com.linxyi.lsmusic.ui.withoutPlaybackConfirmation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackIntentTest {
    private val waiting = LsMusicUiState().withLocalPlayback(stopped = false, playWhenReady = true, isPlaying = false)
    private val playing = waiting.withLocalPlayback(stopped = false, playWhenReady = true, isPlaying = true)

    @Test
    fun sleepTimerStillActsOnBufferingButNotOnPausedOrStoppedPlayer() {
        val paused = waiting.withLocalPlayback(stopped = false, playWhenReady = false, isPlaying = false)
        val stopped = waiting.withLocalPlayback(stopped = true, playWhenReady = true, isPlaying = false)
        for (finish in listOf(false, true)) {
            val timer = SleepTimerState(SleepTimerPhase.COUNTING_DOWN, "timer", 100L, finish)
            fun deadline(state: LsMusicUiState) =
                sleepTimerDeadlineAction(timer, "timer", 100L, "current", state.playbackState)
            assertEquals(if (finish) SleepTimerDeadlineAction.FINISH_TRACK else SleepTimerDeadlineAction.PAUSE, deadline(waiting))
            assertEquals(SleepTimerDeadlineAction.COMPLETE, deadline(paused))
            assertEquals(SleepTimerDeadlineAction.COMPLETE, deadline(stopped))
        }
    }

    @Test
    fun listenExcludesStartupAndRebufferingAndDoesNotRestartOnResume() {
        val tracker = ListenBrainzPlaybackTracker()
        val track = MediaEntry("id", "0", "Track", isContainer = false)
        fun sample(state: LsMusicUiState, now: Long) = tracker.observe(
            ListenBrainzPlaybackObservation(track, 1L, state.observedPlaybackState, 0L, 100_000L, true),
            now, now / 1_000L,
        )
        assertTrue(sample(waiting, 0L).isEmpty())
        assertTrue(sample(playing, 5_000L).single() is ListenBrainzPlaybackReport.NowPlaying)
        assertTrue(sample(waiting, 15_000L).isEmpty())
        assertTrue(sample(playing, 30_000L).isEmpty())
        assertEquals(15_000L, requireNotNull(tracker.finish(35_000L, reportingEnabled = true)).listenedMs)
    }

    @Test
    fun remoteLossSuspendsReportingButKeepsControlsAndAcceptsPositionOnlyProgress() {
        val disconnected = playing.withoutPlaybackConfirmation()
        assertFalse(disconnected.isOutputPlaying)
        assertEquals(RemotePlaybackState.PLAYING, disconnected.playbackState)
        assertFalse(disconnected.withoutPlaybackConfirmation(0L).isOutputPlaying)
        assertTrue(disconnected.withoutPlaybackConfirmation(1_000L).isOutputPlaying)
        assertFalse(disconnected.copy(playbackState = RemotePlaybackState.PAUSED).withoutPlaybackConfirmation(1_000L).isOutputPlaying)
    }
}
