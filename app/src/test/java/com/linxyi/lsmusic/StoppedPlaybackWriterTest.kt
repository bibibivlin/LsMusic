package com.linxyi.lsmusic

import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.listenbrainz.PendingListen
import com.linxyi.lsmusic.listenbrainz.StoppedPlaybackWriter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class StoppedPlaybackWriterTest {
    private val record = PendingListen(
        id = "1",
        track = MediaEntry("id", "parent", "Title", isContainer = false),
        startedAtEpochSeconds = 1_700_000_000L,
        durationMs = 180_000L,
        listenedMs = 100_000L,
        queuedAtEpochSeconds = 1_700_000_100L,
    )

    @Test fun holdsAccountGuardUntilEachRecordIsDurableAndSchedulesAfterCommit() = runTest {
        val firstCommit = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        val writer = StoppedPlaybackWriter({ listen ->
            if (listen.id == record.id) firstCommit.await()
            events += "saved ${listen.id}"
        }, this)
        writer.save(record, { events += "scheduled 1" }, { error("write failed") })
        writer.save(record.copy(id = "2"), { events += "scheduled 2" }, { error("write failed") })
        assertTrue(writer.isWriting)
        testScheduler.runCurrent()
        assertTrue(writer.isWriting)
        assertEquals(listOf("saved 2", "scheduled 2"), events)
        firstCommit.complete(Unit)
        testScheduler.runCurrent()
        assertEquals(listOf("saved 2", "scheduled 2", "saved 1", "scheduled 1"), events)
        assertFalse(writer.isWriting)
    }

    @Test fun failedSaveDoesNotStartAnUpload() = runTest {
        val writer = StoppedPlaybackWriter({ throw IOException() }, this)
        var failures = 0
        var scheduled = 0
        writer.save(record, { scheduled++ }, { failures++ })
        testScheduler.runCurrent()
        assertFalse(writer.isWriting)
        assertEquals(0, scheduled)
        assertEquals(1, failures)
    }
}
