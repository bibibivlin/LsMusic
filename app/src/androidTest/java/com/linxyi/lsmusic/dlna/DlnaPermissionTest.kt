package com.linxyi.lsmusic.dlna

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaPermissionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    @SdkSuppress(minSdkVersion = 37)
    fun delayedGrantAndRepeatedResumesBindOnceUntilRevocation() {
        instrumentation.runOnMainSync {
            val context = PermissionContext(instrumentation.targetContext)
            DlnaController(context).use { dlna ->
                assertTrue(dlna.snapshot.value.isSearching)
                assertFalse(dlna.syncLocalNetworkAccess())
                assertEquals(0, context.binds)
                assertEquals(0, context.serviceLookups)

                context.granted = true
                repeat(3) { assertTrue(dlna.syncLocalNetworkAccess()) }
                assertEquals(1, context.binds)

                context.granted = false
                repeat(2) { assertFalse(dlna.syncLocalNetworkAccess()) }
                assertEquals(1, context.unbinds)

                context.granted = true
                assertTrue(dlna.syncLocalNetworkAccess())
                assertEquals(2, context.binds)
            }
            assertEquals(2, context.unbinds)
        }
    }

    @Test
    @SdkSuppress(maxSdkVersion = 36)
    fun olderDevicesStartImmediatelyAndDoNotRebindOnResume() {
        instrumentation.runOnMainSync {
            val context = PermissionContext(instrumentation.targetContext)
            DlnaController(context).use { dlna ->
                assertEquals(1, context.binds)
                assertTrue(dlna.syncLocalNetworkAccess())
                assertEquals(1, context.binds)
            }
            assertEquals(1, context.unbinds)
        }
    }

    // No real service binding, network callbacks or runtime permission changes.
    private class PermissionContext(base: Context) : ContextWrapper(base) {
        var granted = false
        var binds = 0
        var unbinds = 0
        var serviceLookups = 0

        override fun getApplicationContext(): Context = this

        override fun checkSelfPermission(permission: String): Int {
            assertEquals(Manifest.permission.ACCESS_LOCAL_NETWORK, permission)
            return if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        }

        override fun getSystemService(name: String): Any? {
            serviceLookups++
            return null
        }

        override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
            binds++
            return true
        }

        override fun unbindService(conn: ServiceConnection) {
            unbinds++
        }
    }
}
