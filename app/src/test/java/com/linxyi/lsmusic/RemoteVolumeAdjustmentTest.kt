package com.linxyi.lsmusic

import com.linxyi.lsmusic.playback.PlaybackVolumeLevel
import com.linxyi.lsmusic.playback.RemoteVolumeAdjustment
import com.linxyi.lsmusic.playback.VolumeDirection.LOWER
import com.linxyi.lsmusic.playback.VolumeDirection.RAISE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteVolumeAdjustmentTest {
    @Test
    fun heldKeysAccumulateWhileInitialReadAndWritesAreSlow() = runTest {
        val initialRead = CompletableDeferred<Unit>()
        val renderer = Renderer(
            scope = this,
            initial = 20,
            read = { call, volume ->
                if (call == 1) initialRead.await()
                volume
            },
            write = { delay(500) },
        )

        renderer.adjustment.adjust(RAISE)
        runCurrent()
        repeat(60) { renderer.adjustment.adjust(RAISE) }
        initialRead.complete(Unit)
        runCurrent()
        assertEquals(listOf(81), renderer.writes)

        repeat(9) { renderer.adjustment.adjust(LOWER) }
        repeat(3) { renderer.adjustment.adjust(RAISE) }
        assertEquals(75, renderer.targets.last())
        assertEquals(1, renderer.reads)
        assertEquals(listOf(81), renderer.writes)

        advanceUntilIdle()
        assertEquals(listOf(81, 75), renderer.writes)
        assertEquals(1, renderer.maxSimultaneousWrites)
        assertEquals(2, renderer.reads)
        assertEquals(75, renderer.results.single().getOrThrow().value)
    }

    @Test
    fun rapidDirectionChangesPreserveOrderAtVolumeLimits() = runTest {
        val renderer = Renderer(this, initial = 99, write = { delay(500) })
        renderer.adjustment.adjust(RAISE)
        runCurrent()
        listOf(RAISE, LOWER, RAISE, LOWER).forEach(renderer.adjustment::adjust)

        assertEquals(listOf(100, 99, 100, 99), renderer.targets)
        advanceUntilIdle()
        assertEquals(listOf(100, 99), renderer.writes)
        assertEquals(99, renderer.results.single().getOrThrow().value)
    }

    @Test
    fun staleReadbacksDoNotReplaceTheTargetOrTriggerAnotherWrite() = runTest {
        val applied = CompletableDeferred<Unit>()
        val renderer = Renderer(
            scope = this,
            initial = 40,
            read = { call, volume ->
                when (call) {
                    2, 3 -> 40
                    4 -> { applied.await(); volume }
                    else -> volume
                }
            },
        )
        renderer.adjustment.adjust(RAISE)
        advanceUntilIdle()
        assertEquals(4, renderer.reads)
        assertEquals(listOf(41), renderer.targets)
        assertTrue(renderer.results.isEmpty())

        applied.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(41), renderer.writes)
        assertEquals(41, renderer.results.single().getOrThrow().value)
    }

    @Test
    fun aDifferentReportedLevelReconcilesOnceAfterReadbackRetries() = runTest {
        val renderer = Renderer(this, initial = 50, read = { call, volume -> if (call == 1) volume else 52 })
        renderer.adjustment.adjust(RAISE)
        advanceUntilIdle()

        assertEquals(4, renderer.reads)
        assertEquals(listOf(51), renderer.targets)
        assertEquals(listOf(51), renderer.writes)
        assertEquals(52, renderer.results.single().getOrThrow().value)
    }

    @Test
    fun newInputCanWriteAndSettleWhileAnObsoleteReadbackIsStillOutstanding() = runTest {
        val oldRead = CompletableDeferred<Unit>()
        val renderer = Renderer(
            scope = this,
            initial = 40,
            read = { call, volume ->
                if (call == 2) withContext(NonCancellable) { oldRead.await(); 41 } else volume
            },
        )
        try {
            renderer.adjustment.adjust(RAISE)
            advanceUntilIdle()
            assertEquals(2, renderer.reads)
            assertTrue(renderer.results.isEmpty())

            renderer.adjustment.adjust(LOWER)
            advanceUntilIdle()
            assertEquals(listOf(41, 40), renderer.writes)
            assertEquals(40, renderer.results.single().getOrThrow().value)
        } finally {
            oldRead.complete(Unit)
        }
        advanceUntilIdle()
        assertEquals(listOf(41, 40), renderer.targets)
        assertEquals(40, renderer.results.single().getOrThrow().value)
    }

    @Test
    fun cancellationDropsQueuedDirectionsAndLateWriteCompletion() = runTest {
        val renderer = Renderer(this, initial = 40, write = { withContext(NonCancellable) { delay(500) } })
        renderer.adjustment.adjust(RAISE)
        runCurrent()
        renderer.adjustment.adjust(RAISE)
        renderer.adjustment.cancel()
        advanceUntilIdle()

        assertEquals(listOf(41), renderer.writes)
        assertEquals(1, renderer.reads)
        assertTrue(renderer.results.isEmpty())
    }

    private class Renderer(
        scope: CoroutineScope,
        initial: Int,
        read: suspend (Int, Int) -> Int = { _, value -> value },
        write: suspend () -> Unit = {},
    ) {
        private var volume = initial
        private var simultaneousWrites = 0
        var maxSimultaneousWrites = 0
            private set
        var reads = 0
            private set
        val targets = mutableListOf<Int>()
        val writes = mutableListOf<Int>()
        val results = mutableListOf<Result<PlaybackVolumeLevel>>()

        val adjustment = RemoteVolumeAdjustment(
            scope = scope,
            readVolume = { PlaybackVolumeLevel(read(++reads, volume), 0..100) },
            writeVolume = { value ->
                writes += value
                simultaneousWrites++
                maxSimultaneousWrites = maxOf(maxSimultaneousWrites, simultaneousWrites)
                try {
                    write()
                    volume = value
                } finally {
                    simultaneousWrites--
                }
            },
            onTargetChanged = { targets += it.value },
            onFinished = { results += it },
        )
    }
}
