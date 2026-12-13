package com.linxyi.lsmusic.ui

import android.content.Context
import com.linxyi.lsmusic.LsMusicApplication
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

// ActivityScenario only waits for RESUMED. Direct ViewModelProvider access also needs storage.
internal fun Context.awaitStorageStartup() = runBlocking {
    val startup = (applicationContext as LsMusicApplication).storageStartup
    check(withTimeout(10_000) { startup.awaitReady() }) { "Application storage recovery failed" }
}
