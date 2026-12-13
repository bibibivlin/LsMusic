package com.linxyi.lsmusic

import com.linxyi.lsmusic.playback.ownsLocalPlayback
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPlaybackOwnerTest {
    @Test
    fun onlyOwningControllerCanStopTheCurrentQueueOnDisconnect() {
        assertFalse(ownsLocalPlayback(null, null))
        assertFalse(ownsLocalPlayback(null, "active"))
        assertFalse(ownsLocalPlayback("previous", "active"))
        assertTrue(ownsLocalPlayback("active", "active"))
    }
}
