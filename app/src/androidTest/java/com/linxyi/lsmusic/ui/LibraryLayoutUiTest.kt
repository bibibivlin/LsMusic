package com.linxyi.lsmusic.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBackUnconditionally
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.DlnaDevice
import com.linxyi.lsmusic.dlna.DlnaDeviceKind
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.dlna.RemotePlaybackState
import com.linxyi.lsmusic.ui.theme.LsMusicTheme
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.math.abs

class LibraryLayoutUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ThemeTestActivity>()

    private val showDirectory = mutableStateOf(true)
    private var savedViewState = BrowseViewState()

    @Test
    fun layoutToggleRightHalfWorksWhileFastScrollerIsVisible() {
        setLibraryContent()

        compose.onNodeWithContentDescription(text(R.string.fast_scroll_library)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.switch_to_grid))
            .assertIsDisplayed()
            .performTouchInput {
                click(Offset(width * 0.85f, centerY))
            }

        compose.onNodeWithContentDescription(text(R.string.switch_to_list))
            .assertIsDisplayed()
            .performTouchInput {
                click(Offset(width * 0.85f, centerY))
            }

        compose.onNodeWithContentDescription(text(R.string.switch_to_grid)).assertIsDisplayed()
    }

    @Test
    fun fastScrollerStillDragsAndKeepsFloatingSearchClickable() {
        setLibraryContent()

        compose.onNodeWithContentDescription(text(R.string.fast_scroll_library))
            .assertIsDisplayed()
            .performTouchInput {
                swipe(
                    start = center,
                    end = Offset(centerX, bottom),
                    durationMillis = 300L,
                )
            }

        compose.onNodeWithContentDescription(text(R.string.search_current_directory))
            .assertIsDisplayed()
            .performTouchInput { click() }

        compose.onNodeWithTag("library-floating-search-input").assertIsDisplayed()
    }

    @Test
    fun gridFastScrollerKeepsFloatingSearchUsableWithHundredsOfAlbums() {
        setLibraryContent()
        compose.onNodeWithContentDescription(text(R.string.switch_to_grid)).performClick()

        compose.onNodeWithContentDescription(text(R.string.fast_scroll_library))
            .assertIsDisplayed()
            .performTouchInput {
                swipe(
                    start = center,
                    end = Offset(centerX, bottom),
                    durationMillis = 300L,
                )
            }

        compose.onNodeWithContentDescription(text(R.string.search_current_directory))
            .assertIsDisplayed()
            .performTouchInput { click() }
        compose.onNodeWithTag("library-floating-search-input").assertIsDisplayed()
    }

    @Test
    fun listFastScrollRailMovesWhileTheThumbFollowsTheFinger() {
        setLibraryContent()
        assertDynamicRailKeepsItsGripThroughBothEnds()
    }

    @Test
    fun gridFastScrollRailMovesWhileTheThumbFollowsTheFinger() {
        setLibraryContent()
        compose.onNodeWithContentDescription(text(R.string.switch_to_grid)).performClick()
        assertDynamicRailKeepsItsGripThroughBothEnds()
    }

    @Test
    fun draggingPastTheOriginalRailStartDoesNotJumpWhenGrabbedNearby() {
        setLibraryContent()
        val directory = compose.onNodeWithTag("library-directory-entries")
        val viewport = directory.fetchSemanticsNode().boundsInRoot
        val scroller = compose.onNodeWithContentDescription(text(R.string.fast_scroll_library))
        val expandedTop = fastScrollTrackBounds().top
        val thumbHeight = fastScrollThumbBounds().height
        directory.performScrollToIndex(50)
        val collapsed = fastScrollTrackBounds()
        val fraction = (expandedTop + thumbHeight * 0.25f - collapsed.top) / (collapsed.height - thumbHeight)
        scroller.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(fraction)) }
        val start = fastScrollThumbBounds()
        val grip = start.height * 0.5f
        val touchX = collapsed.center.x - viewport.left
        val targetThumbTop = expandedTop - thumbHeight * 0.25f

        directory.performTouchInput {
            down(Offset(touchX, start.top + grip - viewport.top))
            moveTo(Offset(touchX, targetThumbTop + grip - viewport.top), delayMillis = 100L)
        }
        assertEquals(targetThumbTop, fastScrollThumbBounds().top, 2f)
        compose.onNodeWithTag("library-inline-search-input").assertDoesNotExist()
        directory.performTouchInput { up() }
    }

    @Test
    fun fastScrollFromARestoredPositionKeepsItsGripUntilTheRailCanSettle() {
        setLibraryContent(initialItemIndex = 203)
        val directory = compose.onNodeWithTag("library-directory-entries")
        val viewport = directory.fetchSemanticsNode().boundsInRoot
        val collapsed = fastScrollTrackBounds()
        val start = fastScrollThumbBounds()
        val grip = start.height * 0.6f
        val touchX = collapsed.center.x - viewport.left
        val targetY = collapsed.top + grip

        directory.performTouchInput {
            down(Offset(touchX, start.top + grip - viewport.top))
            moveTo(Offset(touchX, targetY - viewport.top), delayMillis = 100L)
        }
        compose.onNodeWithTag("library-inline-search-input").assertIsDisplayed()
        assertEquals(targetY, fastScrollThumbBounds().top + grip, 2f)
        assertEquals(collapsed.top, fastScrollTrackBounds().top, 1f)

        compose.mainClock.autoAdvance = false
        directory.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(96L)
        val settlingTop = fastScrollTrackBounds().top
        compose.mainClock.advanceTimeBy(250L)
        val expanded = fastScrollTrackBounds()
        compose.mainClock.autoAdvance = true

        assertTrue("The rail should settle from the held position", settlingTop > collapsed.top && settlingTop < expanded.top)
        val firstAlbum = compose.onNodeWithTag("library-card:album-0").fetchSemanticsNode().boundsInRoot
        assertEquals(firstAlbum.top, expanded.top, 1f)
        assertEquals(expanded.top, fastScrollThumbBounds().top, 1f)
        assertEquals(collapsed.bottom, expanded.bottom, 1f)
    }

    @Test
    fun fastScrollerAccessibilityReachesBothEndsOfAShortDirectory() {
        setLibraryContent(albumCount = 8)
        val scroller = compose.onNodeWithContentDescription(text(R.string.fast_scroll_library))
        val track = scroller.fetchSemanticsNode().boundsInRoot

        scroller.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(1f)) }
        compose.onNodeWithTag("library-card:album-7").assertIsDisplayed()
        assertEquals(track.bottom, fastScrollThumbBounds().bottom, 1f)

        scroller.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0.5f)) }
        val middle = fastScrollThumbBounds()
        assertTrue(middle.top > track.top && middle.bottom < track.bottom)

        scroller.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0f)) }
        compose.onNodeWithTag("library-inline-search-input").assertIsDisplayed()
        assertEquals(track.top, fastScrollThumbBounds().top, 1f)
    }

    @Test
    fun fastScrollerIsHiddenWhenTheDirectoryFits() {
        setLibraryContent(albumCount = 2)
        compose.onNodeWithTag("library-card:album-1").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.fast_scroll_library)).assertDoesNotExist()
    }

    @Test
    fun nearbySearchReturnsToTheOriginalField() {
        setLibraryContent()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(3)
        compose.onNodeWithTag("library-floating-search-button").performClick()

        compose.onNodeWithTag("library-inline-search-input").assertIsDisplayed()
        compose.onNodeWithTag("library-floating-search-input").assertDoesNotExist()
    }

    @Test
    fun nearbyGridSearchAlsoReturnsToTheOriginalField() {
        setLibraryContent()
        compose.onNodeWithContentDescription(text(R.string.switch_to_grid)).performClick()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(5)
        compose.onNodeWithTag("library-floating-search-button").performClick()

        compose.onNodeWithTag("library-inline-search-input").assertIsDisplayed()
        compose.onNodeWithTag("library-floating-search-input").assertDoesNotExist()
    }

    @Test
    fun distantSearchKeepsPositionAndClearRestoresItInListAndGrid() {
        setLibraryContent()
        verifyFilteringAndRestoration("Album 200")
        compose.onNodeWithTag("library-close-floating-search").performClick()

        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(0)
        compose.onNodeWithContentDescription(text(R.string.switch_to_grid)).performClick()
        verifyFilteringAndRestoration("Album 200")
    }

    private fun verifyFilteringAndRestoration(anchorTitle: String) {
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(203)
        val before = compose.onNodeWithText(anchorTitle).fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.onNodeWithTag("library-floating-search-input").assertIsDisplayed()
        val afterOpening = compose.onNodeWithText(anchorTitle).fetchSemanticsNode().boundsInRoot
        assertEquals(before.top, afterOpening.top, 1f)

        compose.onNodeWithTag("library-floating-search-input").performTextInput("Album 39")
        compose.runOnIdle {
            assertEquals("media:albums:album-200", savedViewState.unfilteredPosition?.anchorEntryKey)
        }
        compose.onNodeWithTag("library-card:album-39").assertIsDisplayed()
        val firstResult = compose.onNodeWithTag("library-card:album-39").fetchSemanticsNode().boundsInRoot
        assertTrue("The first result must stay below the floating search field", firstResult.top >= searchBounds().bottom)
        compose.onNodeWithText(anchorTitle).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.clear_search)).performClick()
        val afterClearing = compose.onNodeWithText(anchorTitle).fetchSemanticsNode().boundsInRoot
        assertEquals(before.top, afterClearing.top, 1f)
    }

    @Test
    fun noMatchesCanBeReplacedAndClearedWithoutLosingTheOriginalPosition() {
        setLibraryContent()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(203)
        val before = compose.onNodeWithText("Album 200").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.onNodeWithTag("library-floating-search-input").performTextInput("no such album")
        compose.onNodeWithText(text(R.string.no_matching_music_title)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.clear_search)).performClick()
        assertEquals(before.top, compose.onNodeWithText("Album 200").fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNodeWithTag("library-floating-search-input").performTextInput("Album 39")
        compose.onNodeWithTag("library-card:album-39").assertIsDisplayed()
    }

    @Test
    fun replacingAnEmptyResultUsesTheNewMatchesAndRestoresTheAnchorOnClear() {
        setLibraryContent(initialItemIndex = 203)
        val anchor = compose.onNodeWithText("Album 200")
        val start = anchor.fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithTag("library-floating-search-button").performClick()
        val search = compose.onNodeWithTag("library-floating-search-input")
        search.performTextReplacement("missing")
        compose.onNodeWithText(text(R.string.no_matching_music_title)).assertIsDisplayed()
        search.performTextReplacement("Album 39")
        val first = compose.onNodeWithTag("library-card:album-39").fetchSemanticsNode().boundsInRoot
        assertTrue(first.top >= searchBounds().bottom)
        compose.onNodeWithContentDescription(text(R.string.clear_search)).performClick()
        assertEquals(start, anchor.fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    @Test
    fun backClosesFloatingSearchAndRetainsTheFilter() {
        setLibraryContent()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(203)
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.onNodeWithTag("library-floating-search-input").performTextInput("Album 39")
        compose.onNodeWithTag("library-floating-search-input").performImeAction()
        pressBackUnconditionally()

        compose.onNodeWithTag("library-floating-search-input").assertDoesNotExist()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(0)
        compose.onNodeWithTag("library-inline-search-input").assertTextContains("Album 39")
        compose.onNodeWithTag("library-card:album-39").assertIsDisplayed()
    }

    @Test
    fun openingAnAlbumPreservesThePositionToRestoreAfterClearingSearch() {
        setLibraryContent()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(203)
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.onNodeWithTag("library-floating-search-input").performTextInput("Album 39")
        compose.onNodeWithTag("library-card:album-39").performClick()
        compose.runOnIdle { showDirectory.value = true }

        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(0)
        compose.onNodeWithTag("library-inline-search-input").assertTextContains("Album 39")
        compose.onNodeWithContentDescription(text(R.string.clear_search)).performClick()
        compose.onNodeWithText("Album 201").assertIsDisplayed()
    }

    @Test
    fun scrollingToTopWhileSearchingKeepsOneFieldAndSmoothlyReturnsToInlineSearch() {
        setLibraryContent()
        val originalSearch = inlineSearchBounds()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(203)
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.onNodeWithTag("library-floating-search-input").performTextInput("Album 3")
        val expanded = searchBounds()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(0)
        compose.onNodeWithTag("library-floating-search-input").assertIsDisplayed()
        compose.onNodeWithTag("library-floating-search-input").assertTextContains("Album 3")
        compose.onNodeWithContentDescription(text(R.string.clear_search)).assertIsDisplayed()
        compose.onNodeWithTag("library-inline-search-input").assertDoesNotExist()
        assertEquals(expanded.right, searchBounds().right, 1f)
        assertEquals(originalSearch.top, searchBounds().top, 1f)
        assertEquals(originalSearch.left, searchBounds().left, 1f)
        assertEquals(originalSearch.right, searchBounds().right, 1f)
        val title = compose.onNodeWithText(text(R.string.app_name)).fetchSemanticsNode().boundsInRoot
        assertTrue("The search field must not cover the title", searchBounds().top >= title.bottom)
        saveSearchFrame("top-aligned")

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("library-close-floating-search").performClick()
        compose.mainClock.advanceTimeBy(96)
        assertTrue(searchBounds().width < expanded.width)
        assertEquals(originalSearch.top, searchBounds().top, 1f)
        compose.onNodeWithTag("library-inline-search-input").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(500)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("library-floating-search-input").assertDoesNotExist()
        compose.onNodeWithTag("library-inline-search-input").assertIsDisplayed().assertTextContains("Album 3")
    }

    @Test
    fun floatingSearchFollowsItsOriginalSlotWhileDraggingInBothDirections() {
        setLibraryContent()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(203)
        val pinnedTop = searchBounds().top
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.onNodeWithTag("library-floating-search-input").performTextInput("Album 3")
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(1)

        val list = compose.onNodeWithTag("library-directory-entries")
        val startTop = searchBounds().top
        var furthestTop = startTop
        repeat(4) {
            list.performTouchInput {
                val start = Offset(centerX, height * .65f)
                swipe(start, start + Offset(0f, 60f), durationMillis = 400L)
            }
            assertEquals(maxOf(pinnedTop, inlineSearchBounds().top), searchBounds().top, 1f)
            furthestTop = maxOf(furthestTop, searchBounds().top)
        }
        assertTrue("The floating field should move with the returning search slot", furthestTop > startTop + 5f)
        repeat(4) {
            list.performTouchInput {
                val start = Offset(centerX, height * .65f)
                swipe(start, start + Offset(0f, -60f), durationMillis = 400L)
            }
            assertEquals(maxOf(pinnedTop, inlineSearchBounds().top), searchBounds().top, 1f)
        }
        assertTrue("The floating field should move back toward its pinned position", searchBounds().top < furthestTop - 5f)
    }

    @Test
    fun nearbyReturnUsesAnEasedScrollBeforeFocusing() {
        setLibraryContent()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(3)
        val start = compose.onNodeWithTag("library-card:album-0").fetchSemanticsNode().boundsInRoot.top
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.mainClock.advanceTimeBy(96)
        val early = compose.onNodeWithTag("library-card:album-0").fetchSemanticsNode().boundsInRoot.top
        compose.mainClock.advanceTimeBy(112)
        val middle = compose.onNodeWithTag("library-card:album-0").fetchSemanticsNode().boundsInRoot.top
        compose.mainClock.advanceTimeBy(800)
        val end = compose.onNodeWithTag("library-card:album-0").fetchSemanticsNode().boundsInRoot.top
        assertTrue("The return should start smoothly", early > start && early < middle)
        assertTrue("The return should settle smoothly", middle < end)
        assertTrue("The return should use nonlinear easing", middle - start > (end - start) * .5f)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("library-inline-search-input").assertIsDisplayed()
    }

    @Test
    fun floatingSearchMorphsContinuouslyInBothDirections() {
        setLibraryContent()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(203)
        val collapsed = searchBounds()
        saveSearchFrame("collapsed")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.mainClock.advanceTimeBy(96)
        val early = searchBounds()
        saveSearchFrame("opening")
        compose.mainClock.advanceTimeBy(112)
        val middle = searchBounds()
        compose.mainClock.advanceTimeBy(400)
        val expanded = searchBounds()
        saveSearchFrame("expanded")

        assertTrue(early.width > collapsed.width && early.width < middle.width)
        assertTrue(middle.width < expanded.width)
        assertTrue("The expansion should ease nonlinearly", middle.width - collapsed.width > (expanded.width - collapsed.width) * .5f)
        assertTrue(abs(collapsed.right - expanded.right) <= 1f)

        compose.onNodeWithTag("library-close-floating-search").performClick()
        compose.mainClock.advanceTimeBy(112)
        val returning = searchBounds()
        saveSearchFrame("returning")
        assertTrue(returning.width < expanded.width && returning.width > collapsed.width)
        compose.mainClock.advanceTimeBy(400)
        assertEquals(collapsed.width, searchBounds().width, 1f)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun interruptingTheMorphReversesFromItsCurrentWidth() {
        setLibraryContent()
        compose.onNodeWithTag("library-directory-entries").performScrollToIndex(203)
        val collapsed = searchBounds().width
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("library-floating-search-button").performClick()
        compose.mainClock.advanceTimeBy(160)
        val opening = searchBounds().width
        compose.onNodeWithTag("library-close-floating-search").performClick()
        compose.mainClock.advanceTimeByFrame()
        val reversal = searchBounds().width
        assertTrue("The reversal must start at the current size", abs(reversal - opening) < (opening - collapsed) * .2f)
        compose.mainClock.advanceTimeBy(80)
        assertTrue(searchBounds().width < opening)
        compose.onNodeWithTag("library-floating-search-button").performClick()
        val reopening = searchBounds().width
        compose.mainClock.advanceTimeBy(160)
        assertTrue(searchBounds().width > reopening)
        compose.mainClock.advanceTimeBy(500)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("library-floating-search-input").assertIsDisplayed()
    }

    private fun assertDynamicRailKeepsItsGripThroughBothEnds() {
        val directory = compose.onNodeWithTag("library-directory-entries")
        val viewport = directory.fetchSemanticsNode().boundsInRoot
        val track = fastScrollTrackBounds()
        val start = fastScrollThumbBounds()
        val grabOffset = start.height * 0.3f
        val touchX = track.center.x - viewport.left
        fun touchAt(y: Float) = Offset(touchX, y - viewport.top)

        val firstAlbum = compose.onNodeWithTag("library-card:album-0").fetchSemanticsNode().boundsInRoot
        assertEquals(firstAlbum.top, track.top, 1f)
        assertEquals(track.top, start.top, 1f)

        val downY = track.top + track.height * 0.3f
        directory.performTouchInput {
            down(touchAt(track.top + grabOffset))
            moveTo(touchAt(track.top + track.height * 0.12f), delayMillis = 48L)
            moveTo(touchAt(downY), delayMillis = 48L)
        }
        val afterHeader = fastScrollThumbBounds()
        val extendedTrack = fastScrollTrackBounds()
        assertTrue("The rail should extend while the pointer is still down", extendedTrack.top < track.top)
        assertEquals(track.bottom, extendedTrack.bottom, 1f)
        assertEquals(start.height, afterHeader.height, 1f)
        assertEquals(downY, afterHeader.top + grabOffset, 2f)
        compose.onNodeWithTag("library-inline-search-input").assertDoesNotExist()

        directory.performTouchInput {
            moveTo(touchAt(track.bottom - 1f), delayMillis = 100L)
            up()
        }
        val end = fastScrollThumbBounds()
        assertEquals(track.bottom, end.bottom, 1f)
        compose.onNodeWithTag("library-card:album-399").assertIsDisplayed()

        val returnGrabOffset = end.height * 0.4f
        val returnY = track.top + start.height * 0.65f
        directory.performTouchInput {
            down(touchAt(end.top + returnGrabOffset))
            moveTo(touchAt(track.top + track.height * 0.7f), delayMillis = 64L)
            moveTo(touchAt(returnY), delayMillis = 100L)
        }
        val nearingTop = fastScrollThumbBounds()
        assertEquals(start.height, nearingTop.height, 1f)
        assertEquals(returnY, nearingTop.top + returnGrabOffset, 2f)

        directory.performTouchInput { moveTo(touchAt(track.top + returnGrabOffset)) }
        assertEquals(track, fastScrollTrackBounds())
        assertEquals(track.top, fastScrollThumbBounds().top, 1f)
        compose.onNodeWithTag("library-inline-search-input").assertIsDisplayed()
        directory.performTouchInput { up() }
        assertEquals(track.top, fastScrollThumbBounds().top, 1f)
    }

    private fun fastScrollTrackBounds() = compose.onNodeWithContentDescription(text(R.string.fast_scroll_library))
        .fetchSemanticsNode().boundsInRoot

    private fun fastScrollThumbBounds() = compose.onNodeWithTag("library-fast-scroll-thumb", useUnmergedTree = true)
        .fetchSemanticsNode().boundsInRoot

    private fun searchBounds() = compose.onNodeWithTag("library-floating-search").fetchSemanticsNode().boundsInRoot

    private fun inlineSearchBounds() = compose.onNodeWithTag("library-inline-search-slot").fetchSemanticsNode().boundsInRoot

    private fun saveSearchFrame(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureSearchFrames") != "true") return
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "search-transition-review")
        directory.mkdirs()
        File(directory, "$name.png").outputStream().use {
            compose.onNodeWithTag("library-screenshot-root").captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun setLibraryContent(albumCount: Int = 400, initialItemIndex: Int = 0) {
        val pageKey = BrowsePageKey("server", "albums")
        val viewState = BrowseViewState(useGrid = false, fallbackItemIndex = initialItemIndex)
        savedViewState = viewState
        val server = DlnaDevice(
            id = "server",
            name = "Test library",
            manufacturer = "Test",
            model = "Server",
            kind = DlnaDeviceKind.MEDIA_SERVER,
        )
        val state = LibraryUiState(
            entries = List(albumCount) { index ->
                MediaEntry(
                    id = "album-$index",
                    parentId = "albums",
                    title = "Album $index",
                    creator = "Artist $index",
                    isContainer = true,
                    isAlbum = true,
                )
            },
            albumSort = AlbumSort.SERVER_DEFAULT,
            path = listOf(BrowseLocation("albums", "Albums")),
            browsePageKey = pageKey,
            browseViewState = viewState,
            preferences = AppPreferences(useGridByDefault = false),
            isSearching = false,
            servers = listOf(server),
            selectedServerId = server.id,
            browseLoadStatus = BrowseLoadStatus.LOADED,
            albumArtwork = null,
            currentTrackId = null,
            playbackState = RemotePlaybackState.STOPPED,
        )

        compose.setContent {
            LsMusicTheme(dynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (showDirectory.value) LibraryDirectoryScreen(
                        state = state,
                        modifier = Modifier.requiredSize(width = 412.dp, height = 700.dp).testTag("library-screenshot-root"),
                        pageKey = pageKey,
                        initialViewState = savedViewState,
                        onOpen = { showDirectory.value = false },
                        onNavigateTo = {},
                        onPlay = {},
                        onQueue = {},
                        onPlayAll = {},
                        onShufflePlay = {},
                        onQueueAll = {},
                        onAlbumSort = {},
                        onSaveBrowseViewState = { _, view -> savedViewState = view },
                        bottomContentPadding = 32.dp,
                        onOpenSettings = {},
                    )
                }
            }
        }
    }

    private fun text(id: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
}
