package com.linxyi.lsmusic.ui

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import android.graphics.Bitmap
import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.DlnaDevice
import com.linxyi.lsmusic.dlna.DlnaDeviceKind
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.dlna.RemotePlaybackState
import com.linxyi.lsmusic.listenbrainz.PendingListen
import com.linxyi.lsmusic.ui.theme.LsMusicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.Locale

/** Renders production routes with in-memory state. Never starts discovery or contacts an account. */
class SettingsUiTest {
    @get:Rule val compose = createComposeRule()
    private val outerScreen = galleryScreenKey(1080, 2376)
    private val innerScreen = galleryScreenKey(2076, 2152)
    private var state by mutableStateOf(LsMusicUiState(
        destination = AppDestination.SETTINGS, isSearching = false, galleryScreenKey = outerScreen,
    ))
    private var exits = 0
    private var libraryPlayClicks = 0
    private var exports = 0
    private var imports = 0
    private var timerRequest: SleepTimerRequest? = null
    private var resourceContext = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun albumDoubleTapOpensImmersiveArtworkAndTapClosesIt() {
        val fixture = File(resourceContext.cacheDir, "fullscreen-artwork-test.png")
        val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.BLUE)
        fixture.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val pageKey = BrowsePageKey("offline", "album")
        state = state.copy(
            destination = AppDestination.LIBRARY,
            path = listOf(BrowseLocation("0"), BrowseLocation(
                "album", "Offline album", artworkUri = fixture.toURI().toString(),
                pageKind = LibraryPageKind.ALBUM,
            )),
            browsePageKey = pageKey,
            browseLoadStatus = BrowseLoadStatus.LOADED,
            entries = listOf(track()),
        )
        render()
        val opener = hasClickLabel(text(R.string.open_full_screen_artwork))
        compose.onNode(opener).performTouchInput { doubleClick() }
        val closer = hasClickLabel(text(R.string.close_full_screen_artwork))
        compose.onNode(closer).assertIsDisplayed()
        compose.runOnIdle {
            val windows = android.view.inspector.WindowInspector.getGlobalWindowViews()
            val dialog = windows.last()
            val insets = requireNotNull(dialog.rootWindowInsets)
            assertFalse(insets.isVisible(android.view.WindowInsets.Type.statusBars()))
            assertFalse(insets.isVisible(android.view.WindowInsets.Type.navigationBars()))
        }
        val dispatcher = compose.runOnIdle {
            requireNotNull(android.view.inspector.WindowInspector.getGlobalWindowViews().last()
                .findViewTreeOnBackPressedDispatcherOwner()).onBackPressedDispatcher
        }
        compose.runOnIdle {
            dispatcher.dispatchOnBackStarted(androidx.activity.BackEventCompat(0f, 200f, 0f, 0))
            dispatcher.dispatchOnBackProgressed(androidx.activity.BackEventCompat(100f, 200f, .6f, 0))
        }
        compose.waitForIdle()
        compose.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        compose.onNode(closer).assertIsDisplayed()
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.onNode(closer).assertDoesNotExist()
        compose.onNode(opener).performTouchInput { doubleClick() }
        compose.onNode(closer).performClick()
        compose.onNode(closer).assertDoesNotExist()
        compose.onNode(opener).assertIsDisplayed()
        fixture.delete()
    }

    private fun hasClickLabel(label: String) = SemanticsMatcher("click label $label") {
        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == label
    }

    @Test
    fun emptyCardsKeepTheSameBoundsAcrossMainDestinations() {
        state = state.copy(destination = AppDestination.LIBRARY)
        render(locale = Locale.SIMPLIFIED_CHINESE, viewport = DpSize(412.dp, 892.dp))
        val expected = compose.onNodeWithTag("empty-status-card").fetchSemanticsNode().boundsInRoot
        val icon = compose.onNodeWithTag("empty-status-icon").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText(text(R.string.library_not_found_title)).fetchSemanticsNode().boundsInRoot
        assertTrue(icon.bottom < title.top)
        screenshot("empty-library")
        listOf(AppDestination.QUEUE, AppDestination.NOW_PLAYING).forEach { destination ->
            compose.runOnIdle { state = state.copy(destination = destination) }
            val actual = compose.onNodeWithTag("empty-status-card").fetchSemanticsNode().boundsInRoot
            assertEquals(expected.top, actual.top, 1f)
            assertEquals(expected.bottom, actual.bottom, 1f)
            assertEquals(expected.left, actual.left, 1f)
            screenshot("empty-${destination.name.lowercase()}")
        }
    }

    @Test
    fun shortWideEmptyCardsStayBelowHeadersAndLayOutHorizontally() {
        state = state.copy(destination = AppDestination.LIBRARY, selectedServerId = "offline")
        val viewportSize = DpSize(920.dp, 400.dp)
        val bottomInset = 24.dp
        render(
            locale = Locale.SIMPLIFIED_CHINESE,
            viewport = viewportSize,
            contentInsets = WindowInsets(top = 24.dp, bottom = bottomInset),
        )
        val viewport = compose.onNodeWithTag("library-directory-entries").fetchSemanticsNode().boundsInRoot
        val search = compose.onNodeWithTag("library-inline-search-input").fetchSemanticsNode().boundsInRoot
        val breadcrumbs = compose.onNodeWithTag("library-breadcrumbs").fetchSemanticsNode().boundsInRoot
        val safeBottom = viewport.bottom - viewport.height * (bottomInset / viewportSize.height)
        screenshot("empty-library-landscape")
        val libraryCard = assertHorizontalStatusCard(
            R.string.library_unavailable_title, maxOf(search.bottom, breadcrumbs.bottom), safeBottom,
        )
        val settingsButton = compose.onNode(hasText(text(R.string.open_device_settings)) and hasClickAction())
            .assertIsDisplayed()
        val sidePadding = libraryCard.right - settingsButton.fetchSemanticsNode().boundsInRoot.right
        settingsButton.performClick()

        compose.runOnIdle {
            assertEquals(AppDestination.SETTINGS, state.destination)
            state = state.copy(destination = AppDestination.QUEUE)
        }
        val summary = compose.onNodeWithText(resourceContext.resources.getQuantityString(R.plurals.queue_summary, 0, 0))
            .fetchSemanticsNode().boundsInRoot
        screenshot("empty-queue-landscape")
        val queueCard = assertHorizontalStatusCard(R.string.queue_empty, summary.bottom, safeBottom)
        val queueIcon = compose.onNodeWithTag("empty-status-icon").fetchSemanticsNode().boundsInRoot
        val queueMessage = compose.onNodeWithText(text(R.string.queue_empty)).fetchSemanticsNode().boundsInRoot
        assertEquals("Padding before the queue icon", sidePadding, queueIcon.left - queueCard.left, 1f)
        assertEquals("Padding after the queue message", sidePadding, queueCard.right - queueMessage.right, 1f)
    }

    @Test
    fun shortNarrowLibraryCanScrollToTheEmptyCardActionAtLargeFontSize() {
        state = state.copy(destination = AppDestination.LIBRARY, selectedServerId = "offline")
        render(fontScale = 1.7f, viewport = DpSize(360.dp, 430.dp))

        val action = text(R.string.open_device_settings)
        compose.onNodeWithTag("library-directory-entries").performScrollToNode(hasText(action))
        compose.onNodeWithText(action).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(AppDestination.SETTINGS, state.destination) }
    }

    private fun assertHorizontalStatusCard(title: Int, headerBottom: Float, safeBottom: Float): Rect {
        val card = compose.onNodeWithTag("empty-status-card").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val icon = compose.onNodeWithTag("empty-status-icon").fetchSemanticsNode().boundsInRoot
        val message = compose.onNodeWithText(text(title)).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("The card should start below the header", card.top >= headerBottom)
        assertTrue("The card ends at ${card.bottom}, below the safe bottom at $safeBottom", card.bottom <= safeBottom + 1f)
        assertTrue("The icon should sit beside the message", icon.right < message.left && icon.bottom > message.top)
        return card
    }

    @Test
    fun homeKeepsDevicesAndOrdersCategoriesBeforeIndependentExit() {
        render()
        compose.onNodeWithText(text(R.string.settings_online_lyrics)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.settings_devices_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.scan_local_network)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_gallery_size)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.settings_online_lyrics)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.listenbrainz_api)).assertDoesNotExist()
        listOf("appearance", "playback", "lyrics", "network", "about").forEachIndexed { index, key ->
            compose.onNodeWithTag("settings-list").performScrollToIndex(index + 2)
            compose.waitUntil(5_000L) { compose.onNodeWithTag("settings-link-$key").isDisplayed() }
        }
        compose.onNodeWithText(text(R.string.exit)).performScrollTo().assertIsDisplayed()
        screenshot("settings-home")
    }

    @Test
    fun appearanceAndNetworkRestorePreferencesDraftAndPagePosition() {
        render()
        open("appearance")
        compose.onNodeWithText(text(R.string.gallery_large)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
        compose.runOnIdle { assertEquals(GallerySize.LARGE, state.gallerySize) }
        screenshot("settings-appearance")
        back()
        open("appearance")
        compose.onNodeWithText(text(R.string.gallery_large)).assertIsSelected()
        back()
        open("network")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput("offline draft")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(text(R.string.upload_rules)))
        val offset = compose.onNodeWithText(text(R.string.upload_rules)).fetchSemanticsNode().boundsInRoot.top
        // Bottom navigation deliberately returns to the root, and the saved network page restores.
        compose.onNode(hasText(text(R.string.nav_settings)) and hasClickAction()).performClick()
        open("network")
        assertEquals(offset, compose.onNodeWithText(text(R.string.upload_rules)).fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNodeWithTag("settings-list").performScrollToNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).assertTextContains("offline draft")
    }

    @Test
    fun pendingRecordsReturnToNetworkAndEntryIsConditional() {
        render()
        open("network")
        compose.onNodeWithText(text(R.string.pending_listens_title)).assertDoesNotExist()
        compose.runOnIdle {
            state = state.copy(pendingListens = listOf(PendingListen(
                id = "fixture", track = track(), startedAtEpochSeconds = 1_700_000_000L,
                durationMs = 300_000L, listenedMs = 180_000L, queuedAtEpochSeconds = 1_700_000_180L,
            )))
        }
        compose.onNodeWithText(text(R.string.view_and_manage)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(text(R.string.back_to_network_settings)).performClick()
        compose.runOnIdle { assertEquals(AppDestination.SETTINGS_NETWORK, state.destination) }
        back()
        compose.runOnIdle { assertEquals(AppDestination.SETTINGS, state.destination) }
    }

    @Test
    fun lyricsAndAboutHaveSeparateContentAndProjectInformation() {
        render()
        open("lyrics")
        compose.onNodeWithText(text(R.string.settings_online_lyrics)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.listenbrainz_api)).assertDoesNotExist()
        screenshot("settings-lyrics")
        back()
        open("about")
        compose.onNodeWithText(text(R.string.app_name)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.mit_license)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_devices_title)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.open_in_browser)).assertDoesNotExist()
        compose.onNodeWithTag("export-data").assertIsDisplayed().performClick()
        compose.onNodeWithTag("import-data").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, exports); assertEquals(1, imports) }
        screenshot("settings-about")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("settings-link-third-party-notices"))
        compose.onNodeWithTag("settings-link-third-party-notices").assertIsDisplayed()
    }

    @Test
    fun aboutDataActionsShareARowBetweenIntroductionAndHomepageWithLargeChineseText() {
        render(fontScale = 1.5f, locale = Locale.SIMPLIFIED_CHINESE)
        open("about")
        assertEquals("关于与数据", text(R.string.settings_about))
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("export-data"))
        val export = compose.onNodeWithTag("export-data").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val import = compose.onNodeWithTag("import-data").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(export.top, import.top, 1f)
        assertTrue(export.right <= import.left)
        screenshot("settings-about-data-chinese-large-font")
        compose.onNodeWithTag("settings-link-project-homepage").performScrollTo().assertIsDisplayed()
        val homepage = compose.onNodeWithTag("settings-link-project-homepage").fetchSemanticsNode().boundsInRoot
        assertEquals(homepage.height, export.height, 1f)
        assertEquals(homepage.height, import.height, 1f)
    }

    @Test
    fun aboutDataActionsMatchHomepageHeightInChinese() {
        render(locale = Locale.SIMPLIFIED_CHINESE)
        open("about")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("export-data"))
        val export = compose.onNodeWithTag("export-data").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val import = compose.onNodeWithTag("import-data").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val homepage = compose.onNodeWithTag("settings-link-project-homepage").performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(homepage.height, export.height, 1f)
        assertEquals(homepage.height, import.height, 1f)
        screenshot("settings-about-data-chinese")
    }

    @Test
    fun exitScrollsAboveMiniPlayerAndImmediatelyShowsProgress() {
        state = state.copy(queue = listOf(QueueItem.create(track())), currentQueueIndex = 0, playbackState = RemotePlaybackState.PAUSED)
        render()
        compose.onNodeWithTag("settings-list").performScrollToIndex(7)
        compose.onNodeWithText(text(R.string.exit)).assertIsDisplayed()
        val exitBottom = compose.onNodeWithText(text(R.string.exit)).fetchSemanticsNode().boundsInRoot.bottom
        val playerTop = compose.onNodeWithText("Offline track").fetchSemanticsNode().boundsInRoot.top
        assertTrue(exitBottom < playerTop)
        screenshot("settings-mini-player")
        compose.onNodeWithText(text(R.string.exit)).performClick()
        compose.onNodeWithText(text(R.string.exiting)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, exits) }
    }

    @Test
    fun secondaryPageSlidesInWhilePreviousPageFadesOut() {
        render()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("settings-link-appearance").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(64L)
        val enteringLeft = compose.onNodeWithText(text(R.string.settings_gallery_size)).fetchSemanticsNode().boundsInRoot.left
        compose.onNodeWithText(text(R.string.scan_local_network)).assertExists()
        compose.mainClock.advanceTimeBy(240L)
        val settledLeft = compose.onNodeWithText(text(R.string.settings_gallery_size)).fetchSemanticsNode().boundsInRoot.left
        assertTrue("Entering left: $enteringLeft, settled left: $settledLeft", enteringLeft > settledLeft)
        compose.onNodeWithText(text(R.string.scan_local_network)).assertDoesNotExist()
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun largeFontKeepsExitAndAboutLinksReachable() {
        render(fontScale = 1.5f)
        compose.onNodeWithTag("settings-list").performScrollToIndex(7)
        compose.onNodeWithText(text(R.string.exit)).assertIsDisplayed()
        screenshot("settings-large-font")
        open("about")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("settings-link-third-party-notices"))
        compose.onNodeWithTag("settings-link-third-party-notices").assertIsDisplayed()
    }

    @Test
    fun playbackSwitchesHaveDefaultsAndMiniPlayerCanBeHiddenImmediately() {
        state = state.copy(queue = listOf(QueueItem("current", track())), currentQueueIndex = 0)
        render()
        open("playback")
        switch("enqueue-while-playing").assertIsOff().performClick()
        switch("mini-player").assertIsOn().performClick()
        compose.onNodeWithText("Offline track").assertDoesNotExist()
        switch("clear-queue-on-play").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("setting-volume-control"))
        switch("volume-control").assertIsOff().performClick()
        compose.runOnIdle {
            assertTrue(state.preferences.enqueueWhilePlaying)
            assertFalse(state.preferences.miniPlayerEnabled)
            assertFalse(state.preferences.clearQueueOnPlay)
            assertTrue(state.preferences.volumeControlEnabled)
        }
        screenshot("settings-playback")
        back()
        open("playback")
        switch("enqueue-while-playing").assertIsOn()
        switch("mini-player").assertIsOff()
        switch("clear-queue-on-play").performScrollTo().assertIsOff()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("setting-volume-control"))
        switch("volume-control").assertIsOn()
    }

    @Test
    fun systemAudioSwitchAddsSourceWithoutAServerAndRequiresRemoteOutput() {
        val speaker = DlnaDevice("fixture-speaker", "测试音箱", "", "", DlnaDeviceKind.MEDIA_RENDERER)
        state = state.copy(renderers = listOf(speaker))
        render(locale = Locale.SIMPLIFIED_CHINESE)
        compose.onNodeWithText(text(R.string.music_from)).assertIsNotEnabled()
        open("playback")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("setting-system-audio"))
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences(AppPreferencesStore.PREFERENCES_NAME, android.content.Context.MODE_PRIVATE)
            .edit().remove("system_audio_experimental_acknowledged").commit()
        switch("system-audio").assertIsOff().performClick()
        compose.onNodeWithText(text(R.string.system_audio_experimental_message)).assertExists()
        compose.onNodeWithText(text(android.R.string.ok)).performClick()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("setting-system-audio-mute-phone"))
        switch("system-audio-mute-phone").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("setting-system-audio-low-latency"))
        switch("system-audio-low-latency").assertIsOn().performClick().assertIsOff()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText("WAV"))
        compose.onNodeWithText("LPCM").assertIsSelected()
        compose.onNodeWithText("WAV").performClick().assertIsSelected()
        screenshot("system-audio-formats")
        back()
        compose.onNodeWithText(text(R.string.music_from)).performClick()
        compose.onNodeWithText(text(R.string.system_audio)).performClick()
        compose.onNodeWithText(text(R.string.system_audio_start)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.play_to)).performClick()
        compose.onNodeWithText(speaker.name).performClick()
        compose.onNodeWithText(text(R.string.system_audio_start)).assertIsEnabled()
        screenshot("system-audio-source")
        open("playback")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("setting-system-audio"))
        switch("system-audio").assertIsOn().performClick()
        switch("system-audio-low-latency").assertDoesNotExist()
        switch("system-audio-mute-phone").assertDoesNotExist()
        compose.onNodeWithText("WAV").assertDoesNotExist()
        switch("system-audio").assertIsOff().performClick()
        switch("system-audio-low-latency").performScrollTo().assertIsOff()
        switch("system-audio-mute-phone").performScrollTo().assertIsOn()
        compose.onNodeWithText("WAV").performScrollTo().assertIsSelected()
        switch("system-audio").performScrollTo().performClick()
        back()
        compose.onNodeWithText(text(R.string.music_from)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.system_audio_start)).assertDoesNotExist()
    }

    @Test
    fun systemAudioGroupKeepsItsParentAnchoredAndMovesFollowingSettingsThroughReversals() {
        state = state.copy(destination = AppDestination.SETTINGS_PLAYBACK)
        render(fontScale = 1f, locale = Locale.SIMPLIFIED_CHINESE, darkTheme = false, dynamicColor = true)
        val list = compose.onNodeWithTag("settings-list")
        list.performScrollToIndex(5)
        val parent = compose.onNodeWithTag("setting-system-audio")
        val timer = compose.onNodeWithTag("sleep-timer-status")
        val navigation = compose.onNodeWithTag("navigation-SETTINGS")
        val parentBounds = parent.fetchSemanticsNode().boundsInRoot
        val closedTimerTop = timer.fetchSemanticsNode().positionInRoot.y
        val navigationBounds = navigation.fetchSemanticsNode().boundsInRoot
        screenshot("system-audio-collapsed")

        compose.mainClock.autoAdvance = false
        fun setExpanded(expanded: Boolean) {
            compose.runOnIdle {
                state = state.copy(preferences = state.preferences.copy(systemAudioEnabled = expanded))
            }
            compose.mainClock.advanceTimeByFrame()
        }
        fun advanceAndMeasureTimer(): Float {
            compose.mainClock.advanceTimeBy(64L)
            assertEquals(parentBounds, parent.fetchSemanticsNode().boundsInRoot)
            assertEquals(navigationBounds, navigation.fetchSemanticsNode().boundsInRoot)
            return timer.fetchSemanticsNode().positionInRoot.y
        }

        setExpanded(true)
        val openingTimerTop = advanceAndMeasureTimer()
        assertTrue(openingTimerTop > closedTimerTop)
        setExpanded(false)
        val closingTimerTop = advanceAndMeasureTimer()
        assertTrue(closingTimerTop > closedTimerTop && closingTimerTop < openingTimerTop)
        switch("system-audio-low-latency").assertDoesNotExist()
        setExpanded(true)
        assertTrue(advanceAndMeasureTimer() > closingTimerTop)
        compose.mainClock.advanceTimeBy(500L)
        compose.mainClock.autoAdvance = true

        val cards = listOf("system-audio", "system-audio-low-latency", "system-audio-mute-phone", "system-audio-format")
            .map { compose.onNodeWithTag("setting-$it").getUnclippedBoundsInRoot() }
        val switches = listOf("system-audio", "system-audio-low-latency", "system-audio-mute-phone")
            .map { switch(it).getUnclippedBoundsInRoot() }
        cards.zipWithNext().forEach { (above, below) ->
            assertEquals(above.left, below.left)
            assertEquals(above.right, below.right)
            assertEquals(2f, (below.top - above.bottom).value, 0.5f)
        }
        switches.zipWithNext().forEach { (above, below) -> assertEquals(above.right, below.right) }
        screenshot("system-audio-expanded")
        switch("system-audio").performClick()
        assertEquals(closedTimerTop, timer.fetchSemanticsNode().positionInRoot.y, 1f)
    }

    @Test
    fun sleepTimerValidatesCustomDurationAndOffersFinishTrackAndCancellation() {
        render()
        open("playback")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText(text(R.string.sleep_timer_custom)))
        compose.onNodeWithText(text(R.string.sleep_timer_custom)).performScrollTo().performClick()
        compose.onNodeWithTag("sleep-timer-minutes").performScrollTo().performTextReplacement("0")
        compose.onNodeWithTag("sleep-timer-start").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("sleep-timer-minutes").performScrollTo().performTextReplacement("181")
        compose.onNodeWithTag("sleep-timer-start").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("sleep-timer-minutes").performScrollTo().performTextReplacement("12")
        compose.onNodeWithTag("sleep-timer-finish-track").performScrollTo().performClick()
        compose.onNodeWithTag("sleep-timer-start").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SleepTimerRequest(12, true), timerRequest) }
        compose.onNodeWithTag("sleep-timer-cancel").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SleepTimerPhase.OFF, state.sleepTimer.phase) }
        compose.onNodeWithTag("sleep-timer-status").performScrollTo()
        screenshot("settings-sleep-timer")
    }

    @Test
    fun queueSelectionUsesOccurrenceIdentityAndBypassesLibraryAction() {
        state = state.copy(
            destination = AppDestination.QUEUE,
            queue = List(3) { QueueItem("copy-$it", track()) },
            currentQueueIndex = 0,
            preferences = AppPreferences(enqueueWhilePlaying = true, clearQueueOnPlay = true, miniPlayerEnabled = false),
        )
        render()
        compose.onNode(hasClickAction() and hasText("Offline track") and hasAnyAncestor(hasTestTag("queue-item-copy-2"))).performClick()
        compose.runOnIdle {
            assertEquals("copy-2", state.currentQueueItem?.queueId)
            assertEquals(3, state.queue.size)
            assertEquals(0, libraryPlayClicks)
        }
        compose.onAllNodesWithContentDescription(text(R.string.playing)).assertCountEquals(1)
    }

    @Test
    fun playbackSettingsRemainReachableInChineseWithLargeFont() {
        state = state.copy(preferences = state.preferences.copy(systemAudioEnabled = true))
        render(fontScale = 1.5f, locale = Locale.SIMPLIFIED_CHINESE, darkTheme = true)
        open("playback")
        assertEquals("迷你播放器", text(R.string.mini_player))
        switch("enqueue-while-playing").performScrollTo().assertIsOff()
        screenshot("settings-playback-chinese-large-font")
        switch("mini-player").performScrollTo().assertIsOn()
        switch("clear-queue-on-play").performScrollTo().assertIsOn()
        compose.onNodeWithTag("settings-list").performScrollToNode(hasText("WAV"))
        compose.onNodeWithText("WAV").performScrollTo().assertIsEnabled()
        screenshot("system-audio-chinese-large-font-dark")
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("sleep-timer-start"))
        compose.onNodeWithTag("sleep-timer-finish-track").performScrollTo().assertIsOff()
        compose.onNodeWithTag("sleep-timer-start").performScrollTo().assertIsDisplayed().assertIsEnabled()
        screenshot("settings-sleep-timer-chinese-large-font")
        back()
        compose.runOnIdle { assertEquals(AppDestination.SETTINGS, state.destination) }
    }

    @Test
    fun coverSize_followsCurrentScreenAndOnlyChangesThatScreen() {
        state = state.copy(
            hasMultipleGalleryScreens = true,
            preferences = AppPreferences()
                .withGallerySizeForScreen(outerScreen, GallerySize.COMPACT)
                .withGallerySizeForScreen(innerScreen, GallerySize.LARGE),
        )
        render(fontScale = 1.5f, locale = Locale.SIMPLIFIED_CHINESE)
        open("appearance")
        compose.onNodeWithText("不同屏幕可以独立设置该选项", substring = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.gallery_compact)).assertIsSelected()
        compose.onNodeWithText(text(R.string.gallery_standard)).performClick()
        compose.runOnIdle { state = state.copy(galleryScreenKey = innerScreen) }
        compose.onNodeWithText(text(R.string.gallery_large)).assertIsSelected()
        compose.onNodeWithText(text(R.string.gallery_compact)).performClick()
        compose.runOnIdle { state = state.copy(galleryScreenKey = outerScreen) }
        compose.onNodeWithText(text(R.string.gallery_standard)).assertIsSelected()
        compose.runOnIdle {
            assertEquals(GallerySize.COMPACT, state.preferences.gallerySizeForScreen(innerScreen))
            assertEquals(GallerySize.STANDARD, state.preferences.gallerySize)
        }
        screenshot("settings-cover-size-per-screen-chinese-large-font")
    }

    @Test
    fun coverSize_hidesScreenHintOnSingleScreenEvenWithImportedScreenPreferences() {
        state = state.copy(
            hasMultipleGalleryScreens = false,
            preferences = AppPreferences()
                .withGallerySizeForScreen(outerScreen, GallerySize.COMPACT)
                .withGallerySizeForScreen(innerScreen, GallerySize.LARGE),
        )
        render(locale = Locale.SIMPLIFIED_CHINESE)
        open("appearance")
        compose.onNodeWithText(text(R.string.settings_gallery_description)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_gallery_per_screen_description), substring = true).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.gallery_compact)).assertIsSelected()
        screenshot("settings-cover-size-single-screen")

        compose.runOnIdle { state = state.copy(hasMultipleGalleryScreens = true) }
        compose.onNodeWithText(text(R.string.settings_gallery_per_screen_description), substring = true).assertIsDisplayed()
        compose.runOnIdle { state = state.copy(hasMultipleGalleryScreens = false) }
        compose.onNodeWithText(text(R.string.settings_gallery_per_screen_description), substring = true).assertDoesNotExist()
    }

    @Test
    fun libraryCoverSize_updatesWhenTheCurrentScreenChanges() {
        val server = DlnaDevice("offline", "Offline library", "Test", "Server", DlnaDeviceKind.MEDIA_SERVER)
        state = state.copy(
            destination = AppDestination.LIBRARY,
            servers = listOf(server),
            selectedServerId = server.id,
            browsePageKey = BrowsePageKey(server.id, "0"),
            browseLoadStatus = BrowseLoadStatus.LOADED,
            browseViewState = BrowseViewState(useGrid = true),
            entries = List(12) { MediaEntry("album-$it", "0", "Album $it", isContainer = true, isAlbum = true) },
            preferences = AppPreferences()
                .withGallerySizeForScreen(outerScreen, GallerySize.COMPACT)
                .withGallerySizeForScreen(innerScreen, GallerySize.LARGE),
        )
        render()
        val cover = compose.onNodeWithTag("library-cover:album-0", useUnmergedTree = true)
        val outerWidth = cover.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.width
        compose.runOnIdle { state = state.copy(galleryScreenKey = innerScreen) }
        val innerWidth = cover.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.width
        assertTrue("The inner screen must use its larger cover preference", innerWidth > outerWidth)
        compose.runOnIdle { state = state.copy(galleryScreenKey = outerScreen) }
        assertEquals(outerWidth, cover.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.width, 1f)
    }

    private fun switch(key: String) = compose.onNode(isToggleable() and hasAnyAncestor(hasTestTag("setting-$key")))

    private fun open(key: String) {
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag("settings-link-$key"))
        compose.onNodeWithTag("settings-link-$key").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(300L)
        compose.waitForIdle()
    }

    private fun back() {
        compose.onNodeWithTag("settings-list").performScrollToNode(hasContentDescription(text(R.string.back_to_settings)))
        compose.onNodeWithContentDescription(text(R.string.back_to_settings)).performClick()
        compose.waitForIdle()
    }

    private fun text(id: Int): String = resourceContext.getString(id)

    private fun render(
        fontScale: Float? = null,
        locale: Locale? = null,
        darkTheme: Boolean? = null,
        dynamicColor: Boolean = false,
        viewport: DpSize? = null,
        contentInsets: WindowInsets? = null,
    ) {
        if (locale != null) {
            resourceContext = resourceContext.createConfigurationContext(
                Configuration(resourceContext.resources.configuration).apply { setLocale(locale) },
            )
        }
        val content: @Composable () -> Unit = {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalContext provides resourceContext,
                LocalConfiguration provides resourceContext.resources.configuration,
                LocalDensity provides Density(density.density, fontScale ?: density.fontScale),
            ) {
            LsMusicTheme(darkTheme = darkTheme ?: isSystemInDarkTheme(), dynamicColor = dynamicColor) {
                ExitProgressDialog(state.exitStatus, state.exitError) {}
                LsMusicContent(
                    state = state,
                    snackbar = remember { SnackbarHostState() },
                    contentWindowInsets = contentInsets ?: ScaffoldDefaults.contentWindowInsets,
                    onDestination = { state = state.copy(destination = it) },
                    onOpenNowPlayingFromMiniPlayer = { state = state.copy(destination = AppDestination.NOW_PLAYING) },
                    onRefresh = {}, onSelectServer = {}, onSelectRenderer = { state = state.copy(selectedRendererId = it) },
                    onSelectSystemAudio = { state = state.copy(preferences = state.preferences.copy(systemAudioSourceSelected = true)) },
                    onSystemAudioEnabled = { state = state.copy(preferences = state.preferences.copy(
                        systemAudioEnabled = it, systemAudioSourceSelected = it && state.preferences.systemAudioSourceSelected,
                    )) },
                    onSystemAudioFormat = { state = state.copy(preferences = state.preferences.copy(systemAudioFormat = it)) },
                    onSystemAudioMutePhone = { state = state.copy(preferences = state.preferences.copy(systemAudioMutePhone = it)) },
                    onSystemAudioLowLatency = { state = state.copy(preferences = state.preferences.copy(systemAudioLowLatency = it)) },
                    onOpen = {}, onNavigateTo = {}, onPlay = { libraryPlayClicks++ }, onQueue = {}, onPlayAll = {},
                    onShufflePlay = {}, onQueueAll = {}, onAlbumSort = {},
                    onSaveBrowseViewState = { _, _ -> }, onResolveAlbumArtwork = { _, _ -> },
                    onTogglePlayback = {}, onPrevious = {}, onNext = {}, onCycleRepeat = {},
                    onToggleShuffle = {}, onSeek = {}, onRemoveQueue = {}, onMoveQueue = { _, _ -> }, onClearQueue = {},
                    onGallerySize = { state = state.copy(preferences = state.preferences.withGallerySizeForScreen(
                        requireNotNull(state.galleryScreenKey), it,
                    )) },
                    onDefaultGridLayout = {}, onThemeMode = {}, onDynamicColor = {}, onPresetPalette = {},
                    onLoadLyrics = {}, onRetryLyrics = {}, onLyricsEnabled = {}, onLyricsProviderOrder = {},
                    onLyricsTranslationMode = {}, onLyricsSourceVisible = {}, onLyricsEffectsEnabled = {},
                    onLyricsFontSizeSp = {}, onClearLyricsCache = {}, onListenBrainzEnabled = {},
                    onListenBrainzToken = {}, onListenBrainzMinimumSeconds = {}, onListenBrainzMinimumPercent = {},
                    onRetryPendingListens = {}, onRemovePendingListen = {}, onClearPendingListens = {},
                    onExit = { exits++; state = state.copy(exitStatus = ExitStatus.STOPPING, queue = emptyList()) },
                    onExportData = { exports++ }, onImportData = { imports++ },
                    onPlayQueueItem = { queueId -> state = state.copy(currentQueueIndex = state.queue.indexOfFirst { it.queueId == queueId }) },
                    onEnqueueWhilePlaying = { state = state.copy(preferences = state.preferences.copy(enqueueWhilePlaying = it)) },
                    onMiniPlayerEnabled = { state = state.copy(preferences = state.preferences.copy(miniPlayerEnabled = it)) },
                    onClearQueueOnPlay = { state = state.copy(preferences = state.preferences.copy(clearQueueOnPlay = it)) },
                    onVolumeControlEnabled = { state = state.copy(preferences = state.preferences.copy(volumeControlEnabled = it)) },
                    onStartSleepTimer = { minutes, finish ->
                        timerRequest = SleepTimerRequest(minutes, finish)
                        state = state.copy(sleepTimer = SleepTimerState(
                            phase = SleepTimerPhase.COUNTING_DOWN, token = "fixture",
                            deadlineElapsedMs = android.os.SystemClock.elapsedRealtime() + minutes * 60_000L,
                        ))
                    },
                    onCancelSleepTimer = { state = state.copy(sleepTimer = SleepTimerState()) },
                )
            }
            }
        }
        compose.setContent {
            if (viewport == null) {
                content()
            } else {
                DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(viewport), content)
            }
        }
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.getExternalFilesDir(null), "$name.png")
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun track() = MediaEntry(id = "offline", parentId = "0", title = "Offline track", isContainer = false)
}
