package com.linxyi.lsmusic

import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.ui.LsMusicUiState
import com.linxyi.lsmusic.ui.LsMusicViewModel
import com.linxyi.lsmusic.ui.canSkipLocally
import com.linxyi.lsmusic.ui.QueueItem
import com.linxyi.lsmusic.ui.PlaybackOrder
import com.linxyi.lsmusic.ui.RepeatMode
import com.linxyi.lsmusic.ui.isConfirmedLocalRepeatTransition
import com.linxyi.lsmusic.ui.selectNextTrack
import com.linxyi.lsmusic.ui.toggleShuffle
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackOrderTest {
    private val queue = (1..4).map { index ->
        MediaEntry(
            id = "track-$index",
            parentId = "album",
            title = "Track $index",
            resourceUri = "https://media.example/$index.flac",
            isContainer = false,
        )
    }.map { QueueItem(it.id, it) }

    @Test
    fun systemSkipFollowsCurrentQueueOrderAndRejectsObsoleteCommands() {
        val current = queue.last()
        val state = LsMusicUiState(
            selectedRendererId = LsMusicViewModel.LOCAL_RENDERER_ID,
            queue = listOf(current) + queue.dropLast(1),
            currentQueueIndex = 0,
        )
        assertTrue(state.canSkipLocally(current.queueId, forward = true))
        assertFalse(state.canSkipLocally(current.queueId, forward = false))
        assertFalse(state.canSkipLocally(queue.first().queueId, forward = true))
        assertFalse(state.copy(selectedRendererId = "remote").canSkipLocally(current.queueId, forward = true))
        val exhausted = state.copy(playbackOrder = PlaybackOrder(
            shuffleEnabled = true, shuffledQueueIds = queue.map { it.queueId }.toSet(),
        ))
        assertFalse(exhausted.canSkipLocally(current.queueId, forward = true))
        assertTrue(exhausted.copy(
            playbackOrder = exhausted.playbackOrder.copy(repeatMode = RepeatMode.ALL),
        ).canSkipLocally(current.queueId, forward = true))
    }

    @Test
    fun localSkipAvailabilityTracksBothEdgesAndSingleItemRepeatModes() {
        val last = LsMusicUiState(
            selectedRendererId = LsMusicViewModel.LOCAL_RENDERER_ID,
            queue = queue,
            currentQueueIndex = queue.lastIndex,
        )
        val id = queue.last().queueId
        assertTrue(last.canSkipLocally(id, forward = false))
        assertFalse(last.canSkipLocally(id, forward = true))
        for (repeat in RepeatMode.entries) {
            val single = last.copy(
                queue = listOf(queue.last()), currentQueueIndex = 0,
                playbackOrder = PlaybackOrder(repeatMode = repeat),
            )
            assertFalse(single.canSkipLocally(id, forward = false))
            assertEquals(repeat == RepeatMode.ALL, single.canSkipLocally(id, forward = true))
        }
    }

    @Test
    fun shuffle_doesNotRepeatUntilEveryTrackHasPlayed() {
        var index = 0
        var order = PlaybackOrder().toggleShuffle(queue[index].queueId)
        val played = mutableListOf(queue[index].queueId)

        repeat(queue.size - 1) {
            val selection = requireNotNull(selectNextTrack(queue, index, order, automatic = true, Random(7)))
            index = selection.index
            order = selection.order
            played += queue[index].queueId
        }

        assertEquals(queue.size, played.distinct().size)
        assertNull(selectNextTrack(queue, index, order, automatic = true, Random(7)))
    }

    @Test
    fun shuffle_newQueueTrackRemainsEligible() {
        val playedOrder = PlaybackOrder(
            shuffleEnabled = true,
            shuffledQueueIds = queue.take(3).mapTo(mutableSetOf()) { it.queueId },
        )

        val selection = requireNotNull(
            selectNextTrack(queue, currentIndex = 2, playedOrder, automatic = true, Random(1)),
        )

        assertEquals(3, selection.index)
    }

    @Test
    fun togglingShuffle_resetsPlayedTracks() {
        val enabled = PlaybackOrder().toggleShuffle(queue[0].queueId).copy(
            shuffledQueueIds = queue.mapTo(mutableSetOf()) { it.queueId },
        )

        val enabledAgain = enabled.toggleShuffle(queue[0].queueId).toggleShuffle(queue[1].queueId)

        assertTrue(enabledAgain.shuffleEnabled)
        assertEquals(setOf(queue[1].queueId), enabledAgain.shuffledQueueIds)
    }

    @Test
    fun repeatOne_replaysCurrentTrackOnlyForAutomaticAdvance() {
        val order = PlaybackOrder(repeatMode = RepeatMode.ONE)

        assertEquals(1, selectNextTrack(queue, 1, order, automatic = true)?.index)
        assertEquals(2, selectNextTrack(queue, 1, order, automatic = false)?.index)
    }

    @Test
    fun repeatAll_wrapsSequentialQueueAndStartsNewShuffleCycle() {
        val sequential = PlaybackOrder(repeatMode = RepeatMode.ALL)
        assertEquals(0, selectNextTrack(queue, queue.lastIndex, sequential, automatic = true)?.index)

        val shuffled = PlaybackOrder(
            repeatMode = RepeatMode.ALL,
            shuffleEnabled = true,
            shuffledQueueIds = queue.mapTo(mutableSetOf()) { it.queueId },
        )
        val selection = requireNotNull(
            selectNextTrack(queue, queue.lastIndex, shuffled, automatic = true, Random(3)),
        )
        assertTrue(selection.index != queue.lastIndex)
    }

    @Test
    fun initialPlayerRepeatCallback_doesNotSkipFirstTrackBeforePlaybackIsReady() {
        assertFalse(
            isConfirmedLocalRepeatTransition(
                currentTrackId = queue.first().queueId,
                playbackReadyTrackId = null,
                transitionedTrackId = queue.first().queueId,
            ),
        )
        assertTrue(
            isConfirmedLocalRepeatTransition(
                currentTrackId = queue.first().queueId,
                playbackReadyTrackId = queue.first().queueId,
                transitionedTrackId = queue.first().queueId,
            ),
        )
    }
}
