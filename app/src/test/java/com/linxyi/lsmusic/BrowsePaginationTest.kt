package com.linxyi.lsmusic

import com.linxyi.lsmusic.dlna.BrowsePage
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.dlna.browseDirectory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowsePaginationTest {
    private fun page(total: Long, vararg ids: String, updateId: Long = 1) = BrowsePage(
        entries = ids.map { MediaEntry(id = it, parentId = "0", title = it, isContainer = false) },
        objectIds = ids.toList(),
        numberReturned = ids.size.toLong(),
        totalMatches = total,
        updateId = updateId,
    )

    @Test
    fun traversesServerCappedPagesBeyondTheJupnpDefaultAndKeepsServerOrder() = runTest {
        val ids = List(1_203) { "id-${1_203 - it}" }
        val starts = mutableListOf<Long>()
        val entries = browseDirectory(artworkOnly = false) { start, count ->
            starts += start
            val chunk = ids.drop(start.toInt()).take(minOf(100, count.toInt()))
            page(ids.size.toLong(), *chunk.toTypedArray())
        }

        assertEquals((0L..1_200L step 100L).toList(), starts)
        assertEquals(ids, entries?.map { it.id })
    }

    @Test
    fun advancesByNumberReturnedIncludingEntriesWithNoPlayableResources() = runTest {
        val entries = browseDirectory(artworkOnly = false) { start, _ ->
            when (start) {
                0L -> page(3, "a", "b").copy(entries = emptyList())
                2L -> page(3, "c")
                else -> error("Unexpected offset $start")
            }
        }
        assertEquals(listOf("c"), entries?.map { it.id })
    }

    @Test
    fun probesUnknownTotalsUntilAnEmptyPageEvenAfterShortResponses() = runTest {
        for (unknown in listOf(0L, 0xffff_ffffL)) {
            val entries = browseDirectory(artworkOnly = false) { start, _ ->
                when (start) {
                    0L -> page(unknown, "A")
                    1L -> page(unknown, "a")
                    2L -> page(unknown)
                    else -> error("Unexpected offset $start")
                }
            }
            assertEquals(listOf("A", "a"), entries?.map { it.id })
        }
    }

    @Test
    fun distinguishesEmptyDirectoriesFromPrematureEmptyPagesAndInconsistentCounts() = runTest {
        assertEquals(emptyList<MediaEntry>(), browseDirectory(false) { _, _ -> page(0) })
        assertNull(browseDirectory(false) { start, _ -> if (start == 0L) page(3, "a") else page(3) })
        assertNull(browseDirectory(false) { _, _ -> page(3, "a").copy(numberReturned = 3) })
        assertNull(browseDirectory(false) { _, _ -> page(1, "a", "b") })
    }

    @Test
    fun refusesRepeatedOrOverlappingPagesInsteadOfCachingPartialResults() = runTest {
        var requests = 0
        assertNull(browseDirectory(false) { _, _ ->
            requests++
            page(0, "a", "b")
        })
        assertEquals(2, requests)
        assertNull(browseDirectory(false) { start, _ ->
            if (start == 0L) page(4, "a", "b") else page(4, "b", "c")
        })
    }

    @Test
    fun restartsFromZeroOnceIfTheDirectoryChangesMidBrowse() = runTest {
        val starts = mutableListOf<Long>()
        val entries = browseDirectory(false) { start, _ ->
            starts += start
            when (starts.size) {
                1 -> page(2, "old")
                2 -> page(2, "b", updateId = 2)
                3 -> page(2, "a", updateId = 2)
                else -> page(2, "b", updateId = 2)
            }
        }
        assertEquals(listOf(0L, 1L, 0L, 1L), starts)
        assertEquals(listOf("a", "b"), entries?.map { it.id })

        var requests = 0
        assertNull(browseDirectory(false) { start, _ ->
            requests++
            page(3 + start, "id-$start")
        })
        assertEquals(4, requests)
    }

    @Test
    fun preservesConnectionErrorsForExistingRecoveryAndHonorsCancellation() = runTest {
        val failure = IllegalStateException("connection lost")
        val result = runCatching {
            browseDirectory(false) { start, _ ->
                if (start > 0) throw failure
                page(2, "old")
            }
        }
        assertSame(failure, result.exceptionOrNull())

        var requests = 0
        val job = launch {
            browseDirectory(false) { _, _ ->
                requests++
                cancel(CancellationException("navigated away"))
                page(2, "a")
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, requests)
    }

    @Test
    fun artworkLookupUsesOneRequestAndOnlyTheFirstEightEntries() = runTest {
        var requests = 0
        val ids = Array(10) { "id-$it" }
        val entries = browseDirectory(artworkOnly = true) { start, count ->
            requests++
            assertEquals(0L, start)
            assertEquals(8L, count)
            page(2_000, *ids)
        }
        assertEquals(1, requests)
        assertEquals(ids.take(8), entries?.map { it.id })
    }
}
