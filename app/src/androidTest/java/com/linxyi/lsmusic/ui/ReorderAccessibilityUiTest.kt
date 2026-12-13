package com.linxyi.lsmusic.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.lyrics.LyricsProviderId
import com.linxyi.lsmusic.ui.theme.LsMusicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReorderAccessibilityUiTest {
    @get:Rule val compose = createAndroidComposeRule<ThemeTestActivity>()

    @Test
    fun queueHandleMovesByAccessibilityAndKeyboardWithoutStartingPlayback() {
        val items = listOf("A", "B").map { QueueItem.create(MediaEntry(it, "album", it, isContainer = false)) }
        var queue by mutableStateOf(items)
        compose.setContent {
            LsMusicTheme(dynamicColor = false) {
                QueueScreen(
                    state = LsMusicUiState(queue = queue),
                    onPlay = { error("Unexpected play") },
                    onRemove = { error("Unexpected removal") },
                    onMove = { from, to -> queue = moveListItem(queue, from, to) },
                    onClear = {},
                    bottomContentPadding = 0.dp,
                )
            }
        }
        val handle = compose.onNodeWithContentDescription(compose.activity.getString(R.string.reorder_queue, "A"))
        val action = handle.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        assertEquals(compose.activity.getString(R.string.reorder_move_down), action.label)
        compose.runOnIdle { assertTrue(action.action()) }
        compose.runOnIdle { assertEquals(items.reversed(), queue) }
        handle.performSemanticsAction(SemanticsActions.RequestFocus)
        handle.performKeyInput {
            keyDown(Key.AltLeft)
            keyDown(Key.DirectionUp)
            keyUp(Key.DirectionUp)
            keyUp(Key.AltLeft)
        }
        compose.runOnIdle { assertEquals(items, queue) }
    }

    @Test
    fun providerHandleOnlyExposesLegalMovesWhenEnabled() {
        val initial = listOf(LyricsProviderId.NETEASE, LyricsProviderId.QQ)
        var order by mutableStateOf(initial)
        var enabled by mutableStateOf(false)
        compose.setContent {
            LsMusicTheme(dynamicColor = false) {
                LyricsProviderOrderSetting(order, enabled) { order = it }
            }
        }
        val provider = compose.activity.getString(R.string.lyrics_provider_qq)
        val handle = compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.reorder_lyrics_provider, provider),
        )
        handle.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
        compose.runOnIdle { enabled = true }
        val action = handle.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        assertEquals(compose.activity.getString(R.string.reorder_move_up), action.label)
        compose.runOnIdle { assertTrue(action.action()) }
        compose.runOnIdle { assertEquals(initial.reversed(), order) }
    }
}
