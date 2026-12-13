package com.linxyi.lsmusic

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ApplicationIdentityTest {
    @Test
    fun instrumentationTargetsItsOwnBuildVariant() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Both the standard build and the isolated .qa build use AGP's default test suffix.
        assertEquals("${instrumentation.targetContext.packageName}.test", instrumentation.context.packageName)
    }
}
