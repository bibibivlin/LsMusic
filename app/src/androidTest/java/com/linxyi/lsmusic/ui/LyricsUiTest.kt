package com.linxyi.lsmusic.ui

import android.view.WindowManager
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.lyrics.LyricsDocument
import com.linxyi.lsmusic.lyrics.LyricsLine
import com.linxyi.lsmusic.lyrics.LyricsLoadState
import com.linxyi.lsmusic.lyrics.LyricsProviderId
import com.linxyi.lsmusic.ui.theme.LsMusicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class LyricsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ThemeTestActivity>()

    @Before
    fun showTestActivity() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        compose.waitUntil(5_000) { compose.activity.hasWindowFocus() }
    }

    @Test
    fun artworkAndLyricsRemainVisibleUntilTheirTransitionFinishes() {
        compose.setContent {
            NowPlayingTestLayout(DpSize(412.dp, 700.dp)) {
                NowPlayingScreen(
                    state = playingState(lyricsEnabled = true, lyricsLoadState = LyricsLoadState.NotFound),
                    onTogglePlayback = {},
                    onPrevious = {},
                    onNext = {},
                    onCycleRepeat = {},
                    onToggleShuffle = {},
                    onSeek = {},
                    onLoadLyrics = {},
                    onRetryLyrics = {},
                )
            }
        }

        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track")).performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(80L)
        compose.onNodeWithContentDescription(text(R.string.album_cover_close_lyrics, "Track")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(400L)
        compose.onNodeWithContentDescription(text(R.string.album_cover_close_lyrics, "Track")).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(80L)
        compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(400L)
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun squareFoldableLayoutReplacesArtworkWithLyrics() {
        compose.setContent {
            NowPlayingTestLayout(DpSize(800.dp, 800.dp)) {
                NowPlayingScreen(
                    state = playingState(lyricsEnabled = true, lyricsLoadState = LyricsLoadState.NotFound),
                    onTogglePlayback = {},
                    onPrevious = {},
                    onNext = {},
                    onCycleRepeat = {},
                    onToggleShuffle = {},
                    onSeek = {},
                    onLoadLyrics = {},
                    onRetryLyrics = {},
                )
            }
        }

        compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track")).performClick()
        compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track")).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.album_cover_close_lyrics, "Track")).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertIsDisplayed()
        compose.onNodeWithText("Artist").assertIsDisplayed()
        compose.onNodeWithText("Album").assertIsDisplayed()
    }

    @Test
    fun shortLandscapePlacesTrackInfoBesideControlsEvenWithLargeText() {
        compose.setContent {
            NowPlayingTestLayout(DpSize(500.dp, 320.dp)) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(1.5f)) {
                    NowPlayingScreen(
                        state = playingState(lyricsEnabled = true, lyricsLoadState = LyricsLoadState.NotFound),
                        onTogglePlayback = {},
                        onPrevious = {},
                        onNext = {},
                        onCycleRepeat = {},
                        onToggleShuffle = {},
                        onSeek = {},
                        onLoadLyrics = {},
                        onRetryLyrics = {},
                    )
                }
            }
        }

        val title = compose.onNodeWithText("Track").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val details = compose.onNodeWithText("Artist · Album").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val progress = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val shuffle = compose.onNodeWithContentDescription(text(R.string.shuffle_off_accessibility))
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val play = compose.onNodeWithContentDescription(text(R.string.play))
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription(text(R.string.repeat_off_accessibility))
            .assertIsDisplayed().assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        assertTrue(progress.bottom <= title.top)
        assertTrue(details.right < shuffle.left)
        assertTrue(play.center.y in title.top..details.bottom)

        compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track")).performClick()
        compose.onNodeWithContentDescription(text(R.string.album_cover_close_lyrics, "Track")).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertIsDisplayed()
        assertEquals(title, compose.onNodeWithText("Track").fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun artworkShrinksWhileHeldAndSpringsBackWhenReleasedToOpenLyrics() {
        compose.setContent {
            NowPlayingTestLayout(DpSize(1100.dp, 700.dp)) {
                NowPlayingScreen(
                    state = playingState(lyricsEnabled = true, lyricsLoadState = LyricsLoadState.NotFound),
                    onTogglePlayback = {},
                    onPrevious = {},
                    onNext = {},
                    onCycleRepeat = {},
                    onToggleShuffle = {},
                    onSeek = {},
                    onLoadLyrics = {},
                    onRetryLyrics = {},
                )
            }
        }

        val artwork = compose.onNodeWithTag("now-playing-artwork", useUnmergedTree = true)
        val openLyrics = compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track"))
        val restingWidth = artwork.fetchSemanticsNode().boundsInRoot.width
        val restingCorner = openLyrics.captureToImage().toPixelMap()[2, 2]
        compose.mainClock.autoAdvance = false
        openLyrics.performTouchInput { down(Offset(2f, center.y)) }
        compose.mainClock.advanceTimeBy(96L)
        val initialPressWidth = artwork.fetchSemanticsNode().boundsInRoot.width
        compose.mainClock.advanceTimeBy(480L)
        val heldWidth = artwork.fetchSemanticsNode().boundsInRoot.width
        assertTrue(initialPressWidth < restingWidth)
        assertTrue(heldWidth < initialPressWidth)
        assertEquals(restingCorner, openLyrics.captureToImage().toPixelMap()[2, 2])
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertDoesNotExist()

        openLyrics.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(96L)
        assertTrue(artwork.fetchSemanticsNode().boundsInRoot.width > heldWidth)
        compose.mainClock.advanceTimeBy(500L)
        assertEquals(restingWidth, artwork.fetchSemanticsNode().boundsInRoot.width, .5f)
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertIsDisplayed()
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun wideLandscapeArtworkMovesSmoothlyAndCanReverseBeforeSettling() {
        compose.setContent {
            NowPlayingTestLayout(DpSize(1000.dp, 700.dp)) {
                NowPlayingScreen(
                    state = playingState(lyricsEnabled = true, lyricsLoadState = LyricsLoadState.NotFound),
                    onTogglePlayback = {},
                    onPrevious = {},
                    onNext = {},
                    onCycleRepeat = {},
                    onToggleShuffle = {},
                    onSeek = {},
                    onLoadLyrics = {},
                    onRetryLyrics = {},
                )
            }
        }

        val centered = compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track"))
            .fetchSemanticsNode().boundsInRoot
        val titleBounds = compose.onNodeWithText("Track").fetchSemanticsNode().boundsInRoot
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track")).performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(80L)
        val opening = compose.onNodeWithContentDescription(text(R.string.album_cover_close_lyrics, "Track"))
            .fetchSemanticsNode().boundsInRoot
        compose.mainClock.advanceTimeBy(400L)
        val beside = compose.onNodeWithContentDescription(text(R.string.album_cover_close_lyrics, "Track"))
            .fetchSemanticsNode().boundsInRoot
        assertTrue(opening.center.x < centered.center.x)
        assertTrue(opening.center.x > beside.center.x)
        assertEquals(titleBounds, compose.onNodeWithText("Track").fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.album_cover_close_lyrics, "Track")).performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(80L)
        val closing = compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track"))
            .fetchSemanticsNode().boundsInRoot
        assertTrue(closing.center.x > beside.center.x)
        assertTrue(closing.center.x < centered.center.x)
        // Reverse the closing animation while the artwork is still moving.
        compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track")).performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(600L)
        assertEquals(
            beside,
            compose.onNodeWithContentDescription(text(R.string.album_cover_close_lyrics, "Track"))
                .fetchSemanticsNode().boundsInRoot,
        )
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(400L)
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertDoesNotExist()
        assertEquals(
            centered,
            compose.onNodeWithContentDescription(text(R.string.album_cover_open_lyrics, "Track"))
                .fetchSemanticsNode().boundsInRoot,
        )
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun disabledOnlineLyricsRemovesArtworkEntryAction() {
        compose.setContent {
            LsMusicTheme(dynamicColor = false) {
                NowPlayingScreen(
                    state = playingState(lyricsEnabled = false),
                    onTogglePlayback = {},
                    onPrevious = {},
                    onNext = {},
                    onCycleRepeat = {},
                    onToggleShuffle = {},
                    onSeek = {},
                    onLoadLyrics = {},
                    onRetryLyrics = {},
                )
            }
        }

        compose.onNodeWithContentDescription(text(R.string.album_cover, "Track")).assertHasNoClickAction()
        compose.onNodeWithText(text(R.string.lyrics_not_found)).assertDoesNotExist()
    }

    @Test
    fun retryButtonDoesNotCloseErrorPanel() = assertRetryKeepsPanelOpen(LyricsLoadState.Error("offline"))

    @Test
    fun retryButtonDoesNotCloseNotFoundPanel() = assertRetryKeepsPanelOpen(LyricsLoadState.NotFound)

    private fun assertRetryKeepsPanelOpen(state: LyricsLoadState) {
        var retried = false
        var closed = false
        compose.setContent {
            LsMusicTheme(dynamicColor = false) {
                LyricsPanel(
                    loadState = state,
                    positionMs = 0L,
                    durationMs = 0L,
                    isPlaying = false,
                    translationMode = com.linxyi.lsmusic.lyrics.LyricsTranslationMode.ORIGINAL,
                    sourceVisible = true,
                    effectsEnabled = true,
                    fontSizeSp = 28,
                    onRetry = { retried = true },
                    onClose = { closed = true },
                )
            }
        }

        compose.onNodeWithText(text(R.string.retry)).performClick()
        compose.runOnIdle {
            assertTrue(retried)
            assertFalse(closed)
        }
    }

    @Test
    fun wordSweepStaysOnTheFirstVisualRowUntilItsLastCharacterIsSung() {
        val text = "W".repeat(16)
        lateinit var layout: TextLayoutResult
        compose.setContent {
            Text(text, modifier = Modifier.requiredWidth(96.dp), fontSize = 28.sp, onTextLayout = { layout = it })
        }

        compose.runOnIdle {
            assertTrue(layout.lineCount > 1)
            val wrap = layout.getLineStart(1)
            val firstRow = lyricsSweepPath(layout, (wrap - .5f) / text.length).getBounds()
            val secondRow = lyricsSweepPath(layout, (wrap + .5f) / text.length).getBounds()
            assertTrue(firstRow.width > 0f)
            assertTrue(firstRow.bottom <= layout.getLineTop(1))
            assertTrue(secondRow.bottom > layout.getLineTop(1))
        }
    }

    @Test
    fun lyricsSourceCanBeHidden() {
        compose.setContent {
            LsMusicTheme(dynamicColor = false) {
                LyricsPanel(
                    loadState = LyricsLoadState.Loaded(
                        LyricsDocument(
                            provider = LyricsProviderId.QQ,
                            lines = listOf(
                                LyricsLine(
                                    stableId = "line",
                                    startMs = 0L,
                                    original = "Test lyrics",
                                ),
                            ),
                        ),
                    ),
                    positionMs = 0L,
                    durationMs = 180_000L,
                    isPlaying = false,
                    translationMode = com.linxyi.lsmusic.lyrics.LyricsTranslationMode.ORIGINAL,
                    sourceVisible = false,
                    effectsEnabled = true,
                    fontSizeSp = 28,
                    onRetry = {},
                    onClose = {},
                )
            }
        }

        compose.onNodeWithText("Test lyrics").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.lyrics_source_label, text(R.string.lyrics_provider_qq))).assertDoesNotExist()
    }

    @Test
    fun lyricsSourceUsesSeparateFooterAndReturnsItsSpaceWhenHidden() {
        var sourceVisible by mutableStateOf(true)
        compose.setContent {
            LsMusicTheme(dynamicColor = false) {
                LyricsPanel(
                    loadState = LyricsLoadState.Loaded(
                        LyricsDocument(
                            provider = LyricsProviderId.QQ,
                            lines = listOf(
                                LyricsLine(
                                    stableId = "line",
                                    startMs = 0L,
                                    original = "Test lyrics",
                                ),
                            ),
                        ),
                    ),
                    positionMs = 0L,
                    durationMs = 180_000L,
                    isPlaying = false,
                    translationMode = com.linxyi.lsmusic.lyrics.LyricsTranslationMode.ORIGINAL,
                    sourceVisible = sourceVisible,
                    effectsEnabled = false,
                    fontSizeSp = 28,
                    onRetry = {},
                    onClose = {},
                    modifier = Modifier.requiredSize(width = 320.dp, height = 420.dp),
                )
            }
        }

        val viewportWithSource = compose.onNodeWithTag(
            testTag = LYRICS_VIEWPORT_TEST_TAG,
            useUnmergedTree = true,
        )
            .fetchSemanticsNode().boundsInRoot
        val sourceBounds = compose.onNodeWithTag(
            testTag = LYRICS_SOURCE_TEST_TAG,
            useUnmergedTree = true,
        )
            .fetchSemanticsNode().boundsInRoot

        assertTrue(viewportWithSource.bottom <= sourceBounds.top)

        compose.runOnIdle { sourceVisible = false }
        compose.onNodeWithTag(
            testTag = LYRICS_SOURCE_TEST_TAG,
            useUnmergedTree = true,
        ).assertDoesNotExist()

        val viewportWithoutSource = compose.onNodeWithTag(
            testTag = LYRICS_VIEWPORT_TEST_TAG,
            useUnmergedTree = true,
        )
            .fetchSemanticsNode().boundsInRoot
        assertTrue(viewportWithoutSource.height > viewportWithSource.height)
    }

    @Composable
    private fun NowPlayingTestLayout(size: DpSize, content: @Composable () -> Unit) {
        DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) {
            LsMusicTheme(dynamicColor = false, content = content)
        }
    }

    private fun playingState(
        lyricsEnabled: Boolean,
        lyricsLoadState: LyricsLoadState = LyricsLoadState.Idle,
    ): LsMusicUiState = LsMusicUiState(
        queue = listOf(
            MediaEntry(
                id = "track",
                parentId = "album",
                title = "Track",
                creator = "Artist",
                album = "Album",
                duration = "03:00",
                resourceUri = "https://example.test/track.flac",
                isContainer = false,
            ),
        ).map(QueueItem::create),
        currentQueueIndex = 0,
        durationMs = 180_000L,
        lyricsLoadState = lyricsLoadState,
        preferences = AppPreferences(lyricsEnabled = lyricsEnabled),
    )

    private fun text(id: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)
}
