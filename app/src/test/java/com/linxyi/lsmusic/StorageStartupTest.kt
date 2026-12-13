package com.linxyi.lsmusic

import com.linxyi.lsmusic.backup.StorageStartup
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class StorageStartupTest {
    @Test fun backgroundJobAndActivityWaitForTheSameRecoveryAttempt() = runTest {
        var attempts = 0
        val startup = StorageStartup(this) { attempts++ }
        val job = async(start = CoroutineStart.UNDISPATCHED) { startup.awaitReady() }
        assertFalse(job.isCompleted)
        assertEquals(StorageStartup.Phase.LOADING, startup.state.value)
        assertTrue(job.await())
        assertEquals(StorageStartup.Phase.READY, startup.state.value)
        startup.retry()
        assertEquals(1, attempts)
    }

    @Test fun failedRecoveryBlocksUploadsUntilAnExplicitSuccessfulRetry() = runTest {
        var attempts = 0
        val startup = StorageStartup(this) {
            if (++attempts == 1) throw IOException("Storage unavailable")
        }
        assertFalse(startup.awaitReady())
        assertEquals(StorageStartup.Phase.FAILED, startup.state.value)
        startup.retry()
        startup.retry()
        assertEquals(StorageStartup.Phase.LOADING, startup.state.value)
        assertTrue(startup.awaitReady())
        assertEquals(2, attempts)
    }
}
