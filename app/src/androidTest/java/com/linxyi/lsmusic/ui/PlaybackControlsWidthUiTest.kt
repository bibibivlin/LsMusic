package com.linxyi.lsmusic.ui

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.ui.theme.LsMusicTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlaybackControlsWidthUiTest {
    @get:Rule val compose = createAndroidComposeRule<ThemeTestActivity>()

    @Test
    fun tallNarrowPlayersKeepAllFiveTouchTargetsOnOneLine() {
        var width by mutableStateOf(320.dp)
        val state = LsMusicUiState(
            queue = listOf(QueueItem.create(MediaEntry("id", "album", "Track", isContainer = false))),
            currentQueueIndex = 0,
        )
        compose.setContent {
            LsMusicTheme(dynamicColor = false) {
                NowPlayingScreen(
                    state = state,
                    modifier = Modifier.requiredSize(width, 660.dp),
                    onTogglePlayback = {}, onPrevious = {}, onNext = {}, onCycleRepeat = {},
                    onToggleShuffle = {}, onSeek = {}, onLoadLyrics = {}, onRetryLyrics = {},
                )
            }
        }
        for (size in listOf(320, 360, 390)) {
            compose.runOnIdle { width = size.dp }
            val bounds = listOf(
                R.string.shuffle_off_accessibility, R.string.previous_track, R.string.play,
                R.string.next_track, R.string.repeat_off_accessibility,
            ).map { label ->
                compose.onNodeWithContentDescription(compose.activity.getString(label))
                    .assertHasClickAction()
                    .assertWidthIsAtLeast(48.dp)
                    .assertHeightIsAtLeast(48.dp)
                    .fetchSemanticsNode().boundsInRoot
            }
            assertTrue(bounds.zipWithNext().all { (a, b) -> a.right <= b.left && a.overlapsVertically(b) })
        }
    }

    private fun androidx.compose.ui.geometry.Rect.overlapsVertically(other: androidx.compose.ui.geometry.Rect) =
        top < other.bottom && bottom > other.top
}
