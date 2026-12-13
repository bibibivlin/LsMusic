package com.linxyi.lsmusic.ui

import android.Manifest
import android.content.ComponentName
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.common.util.concurrent.ListenableFuture
import com.linxyi.lsmusic.MainActivity
import com.linxyi.lsmusic.playback.LocalPlaybackService
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.dlna.RemotePlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.After
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** Real Media3 and AlarmManager tests, restricted to a separate app with no user accounts. */
class PlaybackIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val showTestActivityOnLockScreen = ActivityLifecycleCallback { activity, stage ->
        if (activity is MainActivity && stage == Stage.CREATED) {
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
        }
    }

    @Before
    fun requireIsolatedApplication() {
        assumeTrue("Requires the isolated .qa application", context.packageName == "com.linxyi.lsmusic.qa")
        context.awaitStorageStartup()
        shell("pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}")
        shell("pm grant ${context.packageName} android.permission.ACCESS_LOCAL_NETWORK")
        shell("appops set ${context.packageName} SCHEDULE_EXACT_ALARM allow")
        instrumentation.runOnMainSync {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(showTestActivityOnLockScreen)
        }
    }

    @After
    fun removeTestWindowFlags() {
        instrumentation.runOnMainSync {
            ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(showTestActivityOnLockScreen)
        }
    }

    @Test
    fun systemAudioSourceStopsLocalPlaybackPreservesQueueAndRequiresRemoteRenderer() = withPlayback { scenario, vm, track ->
        scenario.onActivity {
            vm.selectRenderer(LsMusicViewModel.LOCAL_RENDERER_ID)
            vm.playNow(track)
        }
        waitFor { vm.uiState.value.playbackState == RemotePlaybackState.PLAYING && vm.uiState.value.positionMs > 0 }
        val original = vm.uiState.value
        scenario.onActivity {
            vm.setSystemAudioEnabled(true)
            assertEquals(track, vm.uiState.value.currentTrack)
            vm.selectSystemAudioSource()
            val live = vm.uiState.value
            assertTrue(live.usesSystemAudio)
            assertNull(vm.requestSystemAudioConsent())
            assertNull(live.currentTrack)
            assertNull(live.systemAudioCast)
            assertEquals(RemotePlaybackState.STOPPED, live.playbackState)
            assertEquals(original.queue, live.queue)
            assertEquals(original.currentQueueIndex, live.currentQueueIndex)
            vm.playQueueItem(requireNotNull(original.currentQueueItem).queueId)
            assertFalse(vm.uiState.value.usesSystemAudio)
            vm.setSystemAudioEnabled(false)
        }
        waitFor { vm.uiState.value.playbackState == RemotePlaybackState.PLAYING && vm.uiState.value.positionMs > 0 }
        assertEquals(original.queue, vm.uiState.value.queue)
    }

    @Test
    fun localSeekKeepsItsPositionThroughPauseAndResume() = withPlayback { scenario, vm, track ->
        scenario.onActivity {
            vm.setClearQueueOnPlay(true)
            vm.setEnqueueWhilePlaying(false)
            vm.playNow(track)
        }
        waitFor { vm.uiState.value.positionMs > 150L && vm.uiState.value.playbackState == RemotePlaybackState.PLAYING }
        val playbackGeneration = vm.uiState.value.playbackGeneration
        val seekGeneration = vm.uiState.value.seekGeneration

        scenario.onActivity { vm.seekTo(15_000L) }
        waitFor { vm.uiState.value.positionMs in 15_000L..18_000L && vm.uiState.value.seekGeneration > seekGeneration }
        SystemClock.sleep(1_000L)
        assertTrue(vm.uiState.value.positionMs in 15_000L..19_000L)
        assertEquals(playbackGeneration, vm.uiState.value.playbackGeneration)

        scenario.onActivity { vm.togglePlayback() }
        waitFor { vm.uiState.value.playbackState == RemotePlaybackState.PAUSED }
        val pausedPosition = vm.uiState.value.positionMs
        SystemClock.sleep(700L)
        assertTrue(kotlin.math.abs(vm.uiState.value.positionMs - pausedPosition) < 1_000L)
        scenario.onActivity { vm.togglePlayback() }
        waitFor { vm.uiState.value.playbackState == RemotePlaybackState.PLAYING && vm.uiState.value.positionMs > pausedPosition + 150L }
    }

    @Test
    fun duplicateQueueActionsPreservePlaybackAndSelectTheRequestedOccurrence() = withPlayback { scenario, vm, track ->
        scenario.onActivity {
            vm.setClearQueueOnPlay(true)
            vm.setEnqueueWhilePlaying(false)
            vm.playAll(listOf(track, track.copy(id = "other")))
        }
        waitFor { vm.uiState.value.positionMs > 150L }
        val firstGeneration = vm.uiState.value.playbackGeneration
        val firstId = vm.uiState.value.currentQueueItem?.queueId
        scenario.onActivity {
            vm.setEnqueueWhilePlaying(true)
            vm.playNow(track)
            assertEquals(3, vm.uiState.value.queue.size)
            assertEquals(firstId, vm.uiState.value.currentQueueItem?.queueId)
            assertEquals(firstGeneration, vm.uiState.value.playbackGeneration)
            vm.playQueueItem(vm.uiState.value.queue.last().queueId)
        }
        waitFor { vm.uiState.value.positionMs > 150L }
        assertEquals(2, vm.uiState.value.currentQueueIndex)
        val duplicateId = vm.uiState.value.currentQueueItem?.queueId
        scenario.onActivity {
            vm.moveQueueItem(2, 0)
            vm.removeFromQueue(1)
            assertEquals(duplicateId, vm.uiState.value.currentQueueItem?.queueId)
            assertEquals(2, vm.uiState.value.queue.size)
            vm.setEnqueueWhilePlaying(false)
            vm.setClearQueueOnPlay(false)
            vm.playNow(track)
        }
        waitFor { vm.uiState.value.positionMs > 150L }
        assertEquals(2, vm.uiState.value.currentQueueIndex)
        assertNotEquals(duplicateId, vm.uiState.value.currentQueueItem?.queueId)
        scenario.onActivity {
            vm.togglePlayback()
            vm.setEnqueueWhilePlaying(true)
            vm.setClearQueueOnPlay(true)
            vm.playNow(track.copy(id = "replacement"))
        }
        waitFor { vm.uiState.value.positionMs > 150L }
        assertEquals(1, vm.uiState.value.queue.size)
        assertEquals("replacement", vm.uiState.value.currentTrack?.id)
    }

    @Test
    fun mediaSessionSkipsFollowDraggedOrderAndSecondaryDisconnectDoesNotStopPlayback() = withPlayback { scenario, vm, track ->
        lateinit var controls: ListenableFuture<MediaController>
        scenario.onActivity {
            vm.selectRenderer(LsMusicViewModel.LOCAL_RENDERER_ID)
            vm.setClearQueueOnPlay(true)
            vm.setEnqueueWhilePlaying(false)
            if (vm.uiState.value.playbackOrder.shuffleEnabled) vm.toggleShuffle()
            if (vm.uiState.value.playbackOrder.repeatMode == RepeatMode.ONE) vm.cycleRepeatMode()
            if (vm.uiState.value.playbackOrder.repeatMode == RepeatMode.ALL) vm.cycleRepeatMode()
            vm.playAll(listOf(track, track.copy(id = "second"), track.copy(id = "third")))
            controls = MediaController.Builder(context, SessionToken(
                context, ComponentName(context, LocalPlaybackService::class.java),
            )).buildAsync()
        }
        try {
            val controller = controls.get(10, TimeUnit.SECONDS)
            fun expectSkips(previous: Boolean, next: Boolean) = waitFor {
                var matches = false
                scenario.onActivity {
                    matches = controller.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS) == previous &&
                        controller.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM) == previous &&
                        controller.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT) == next &&
                        controller.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM) == next
                }
                matches
            }
            waitFor { vm.uiState.value.positionMs > 150L }
            expectSkips(previous = false, next = true)
            scenario.onActivity { vm.moveQueueItem(0, 2) }
            expectSkips(previous = true, next = false)
            scenario.onActivity { vm.moveQueueItem(2, 0) }
            expectSkips(previous = false, next = true)
            scenario.onActivity {
                vm.moveQueueItem(2, 1)
                assertEquals(track.id, vm.uiState.value.currentTrack?.id)
                controller.seekToNext()
            }
            waitFor { vm.uiState.value.currentTrack?.id == "third" && vm.uiState.value.positionMs > 150L }
            expectSkips(previous = true, next = true)
            scenario.onActivity { controller.seekToPreviousMediaItem() }
            waitFor { vm.uiState.value.currentTrack?.id == track.id && vm.uiState.value.positionMs > 150L }
            scenario.onActivity {
                vm.removeFromQueue(2)
                vm.removeFromQueue(1)
            }
            expectSkips(previous = false, next = false)
            scenario.onActivity {
                vm.cycleRepeatMode()
                vm.cycleRepeatMode()
            }
            expectSkips(previous = false, next = true)
            scenario.onActivity { vm.cycleRepeatMode() }
            expectSkips(previous = false, next = false)
        } finally {
            scenario.onActivity { MediaController.releaseFuture(controls) }
        }
        val position = vm.uiState.value.positionMs
        waitFor { vm.uiState.value.positionMs > position + 500L }
    }

    @Test
    fun queueFeedback_countsPlayableAdditionsAndExcludesImmediatePlayback() = withPlayback { scenario, vm, track ->
        val counts = CopyOnWriteArrayList<Int>()
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        try {
            scenario.onActivity {
                scope.launch(start = CoroutineStart.UNDISPATCHED) { vm.queueAddedEvents.collect { counts.add(it) } }
                vm.setEnqueueWhilePlaying(false)
                vm.setClearQueueOnPlay(true)
                vm.clearQueue()
                vm.addToQueue(track)
            }
            waitFor { counts.size == 1 }
            assertEquals(listOf(1), counts.toList())
            assertEquals(1, vm.uiState.value.queue.size)
            captureQueueFeedback("single")

            scenario.onActivity {
                vm.addAllToQueue(listOf(track, track.copy(id = "second"), track.copy(resourceUri = null), track.copy(isContainer = true)))
            }
            waitFor { counts.size == 2 }
            assertEquals(listOf(1, 2), counts.toList())
            assertEquals(3, vm.uiState.value.queue.size)
            captureQueueFeedback("multiple")

            scenario.onActivity {
                vm.addAllToQueue(listOf(track.copy(resourceUri = ""), track.copy(isContainer = true)))
                vm.playNow(track)
            }
            waitFor { vm.uiState.value.positionMs > 150L }
            assertEquals(listOf(1, 2), counts.toList())
            val playingId = vm.uiState.value.currentQueueItem?.queueId
            val generation = vm.uiState.value.playbackGeneration

            scenario.onActivity {
                vm.setEnqueueWhilePlaying(true)
                vm.playNow(track)
            }
            waitFor { counts.size == 3 }
            assertEquals(listOf(1, 2, 1), counts.toList())
            assertEquals(playingId, vm.uiState.value.currentQueueItem?.queueId)
            assertEquals(generation, vm.uiState.value.playbackGeneration)

            scenario.onActivity {
                vm.playAll(listOf(track, track.copy(id = "third"), track.copy(resourceUri = null)))
            }
            waitFor { counts.size == 4 }
            assertEquals(listOf(1, 2, 1, 2), counts.toList())

            scenario.onActivity { vm.shufflePlay(listOf(track, track.copy(id = "fourth"))) }
            waitFor { counts.size == 5 }
            assertEquals(listOf(1, 2, 1, 2, 2), counts.toList())

            scenario.onActivity {
                vm.setEnqueueWhilePlaying(false)
                vm.setClearQueueOnPlay(false)
                vm.playNow(track)
            }
            waitFor { vm.uiState.value.playbackGeneration > generation }
            instrumentation.waitForIdleSync()
            assertEquals(listOf(1, 2, 1, 2, 2), counts.toList())

            scenario.onActivity {
                vm.setClearQueueOnPlay(true)
                vm.playNow(track)
            }
            instrumentation.waitForIdleSync()
            assertEquals(listOf(1, 2, 1, 2, 2), counts.toList())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun exactTimerPausesBackgroundPlaybackAndPreservesPositionAndGeneration() = withPlayback { scenario, vm, track ->
        scenario.onActivity {
            vm.setClearQueueOnPlay(true)
            vm.setEnqueueWhilePlaying(false)
            vm.playNow(track)
        }
        waitFor { vm.uiState.value.positionMs > 150L }
        val generation = vm.uiState.value.playbackGeneration
        scenario.onActivity { vm.requestSleepTimer(1, false) }
        assertEquals(SleepTimerPhase.COUNTING_DOWN, vm.uiState.value.sleepTimer.phase)
        scenario.moveToState(Lifecycle.State.CREATED)
        shell("input keyevent 223")
        try {
            waitFor(75_000L) { vm.uiState.value.sleepTimer.phase == SleepTimerPhase.OFF }
            assertEquals(RemotePlaybackState.PAUSED, vm.uiState.value.playbackState)
            assertTrue(vm.uiState.value.positionMs > 45_000L)
            assertEquals(generation, vm.uiState.value.playbackGeneration)
            assertEquals(1, vm.uiState.value.queue.size)
        } finally {
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
            scenario.moveToState(Lifecycle.State.RESUMED)
        }
    }

    @Test
    fun finishTrackTimerOverridesRepeatOneAndRestartsFromBeginning() = withPlayback { scenario, vm, track ->
        scenario.onActivity {
            vm.setClearQueueOnPlay(true)
            vm.setEnqueueWhilePlaying(false)
            vm.playNow(track)
            vm.cycleRepeatMode()
        }
        waitFor { vm.uiState.value.positionMs > 150L }
        val generation = vm.uiState.value.playbackGeneration
        scenario.onActivity { vm.requestSleepTimer(1, true) }
        waitFor(75_000L) { vm.uiState.value.sleepTimer.phase == SleepTimerPhase.FINISHING_TRACK }
        scenario.onActivity { vm.seekTo(88_000L) }
        waitFor { vm.uiState.value.playbackState == RemotePlaybackState.STOPPED }
        assertEquals(SleepTimerPhase.OFF, vm.uiState.value.sleepTimer.phase)
        assertEquals(0L, vm.uiState.value.positionMs)
        assertEquals(generation, vm.uiState.value.playbackGeneration)
        scenario.onActivity { vm.togglePlayback() }
        waitFor { vm.uiState.value.positionMs in 100L..5_000L }
        assertEquals(1, vm.uiState.value.queue.size)
    }

    @Test
    fun timerCanBeChangedCancelledAndRemainsCancelledAfterItsOldAlarm() = withPlayback { scenario, vm, _ ->
        scenario.onActivity { vm.requestSleepTimer(1, false) }
        val oldToken = vm.uiState.value.sleepTimer.token
        scenario.onActivity { vm.requestSleepTimer(2, true) }
        assertNotEquals(oldToken, vm.uiState.value.sleepTimer.token)
        assertTrue(vm.uiState.value.sleepTimer.finishCurrentTrack)
        scenario.recreate()
        scenario.onActivity {
            assertEquals(SleepTimerPhase.COUNTING_DOWN, vm.uiState.value.sleepTimer.phase)
            vm.cancelSleepTimer()
        }
        assertEquals(SleepTimerPhase.OFF, vm.uiState.value.sleepTimer.phase)
        // A broadcast from a consumed/previous session has no callback and cannot affect playback.
        context.sendBroadcast(android.content.Intent(context, com.linxyi.lsmusic.playback.SleepTimerAlarmReceiver::class.java).apply {
            data = android.net.Uri.parse("lsmusic://sleep-timer/$oldToken")
        })
        instrumentation.waitForIdleSync()
        assertEquals(SleepTimerPhase.OFF, vm.uiState.value.sleepTimer.phase)
        assertNull(vm.uiState.value.currentTrack)
    }

    private fun withPlayback(block: (ActivityScenario<MainActivity>, LsMusicViewModel, MediaEntry) -> Unit) {
        val audio = createSilentWave()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var vm: LsMusicViewModel
            scenario.onActivity {
                vm = ViewModelProvider(it)[LsMusicViewModel::class.java]
                assertFalse(vm.uiState.value.preferences.listenBrainzEnabled)
                assertTrue(vm.uiState.value.preferences.listenBrainzToken.isEmpty())
            }
            try {
                block(scenario, vm, MediaEntry(
                    id = "playback-fixture", parentId = "0", title = "Silent playback fixture", isContainer = false,
                    resourceUri = audio.toURI().toString(), duration = "00:01:30",
                ))
            } finally {
                scenario.onActivity { vm.cancelSleepTimer(); vm.exitApp() }
                waitFor { vm.uiState.value.exitStatus == ExitStatus.COMPLETE }
                audio.delete()
            }
        }
    }

    private fun waitFor(timeoutMs: Long = 12_000L, predicate: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (!predicate()) {
            check(SystemClock.elapsedRealtime() < deadline) { "Playback/timer did not reach the expected state" }
            SystemClock.sleep(50L)
        }
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun captureQueueFeedback(name: String) {
        if (InstrumentationRegistry.getArguments().getString("queueFeedbackScreenshots") != "true") return
        SystemClock.sleep(900L)
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(context.getExternalFilesDir(null), "queue-feedback-$name.png").outputStream().use {
                screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            screenshot.recycle()
        }
    }

    private fun createSilentWave(): File {
        val sampleRate = 8_000
        val dataSize = sampleRate * 90 * 2
        val bytes = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataSize); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(sampleRate); putInt(sampleRate * 2)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(dataSize)
        }.array()
        return File(context.cacheDir, "playback-fixture.wav").apply { writeBytes(bytes) }
    }
}
