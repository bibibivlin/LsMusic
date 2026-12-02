package com.linxyi.lsmusic.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/** One burst of volume changes, confined to the caller's main coroutine dispatcher. */
internal class RemoteVolumeAdjustment(
    private val scope: CoroutineScope,
    private val readVolume: suspend () -> PlaybackVolumeLevel,
    private val writeVolume: suspend (Int) -> Unit,
    private val onTargetChanged: (PlaybackVolumeLevel) -> Unit,
    private val onFinished: (Result<PlaybackVolumeLevel>) -> Unit,
) {
    private val initialDirections = ArrayDeque<VolumeDirection>()
    private var target: PlaybackVolumeLevel? = null
    private var lastSentValue: Int? = null
    private var wroteVolume = false
    private var inputGeneration = 0L
    private var writeJob: Job? = null
    private var readbackJob: Job? = null

    fun adjust(direction: VolumeDirection) {
        inputGeneration++
        readbackJob?.cancel()
        val level = target
        if (level == null) {
            if (initialDirections.size == MAX_INITIAL_DIRECTIONS) initialDirections.removeFirst()
            initialDirections.addLast(direction)
        } else {
            updateTarget(level.adjusted(direction))
        }
        if (writeJob?.isActive != true) writeJob = launchVolumeTask { sendLatestTarget() }
    }

    fun cancel() {
        writeJob?.cancel()
        readbackJob?.cancel()
    }

    private suspend fun sendLatestTarget() {
        if (target == null) {
            val initial = readVolume()
            coroutineContext.ensureActive()
            lastSentValue = initial.value
            val requested = initialDirections.fold(initial) { level, key -> level.adjusted(key) }
            initialDirections.clear()
            updateTarget(requested)
        }
        while (true) {
            val requested = checkNotNull(target)
            if (requested.value == lastSentValue) {
                scheduleReadback(requested)
                return
            }
            writeVolume(requested.value)
            coroutineContext.ensureActive()
            lastSentValue = requested.value
            wroteVolume = true
            // Combine input during the write and this interval into the next absolute value.
            delay(WRITE_INTERVAL_MS)
        }
    }

    private fun scheduleReadback(expected: PlaybackVolumeLevel) {
        val generation = inputGeneration
        readbackJob = launchVolumeTask {
            delay(READBACK_QUIET_MS)
            val reported = if (wroteVolume) readSettledVolume(expected) else expected
            ensureActive()
            if (inputGeneration == generation) onFinished(Result.success(reported))
        }
    }

    private suspend fun readSettledVolume(expected: PlaybackVolumeLevel): PlaybackVolumeLevel {
        var reported = readVolume()
        repeat(READBACK_RETRIES) {
            if (reported.value == expected.value) return reported
            delay(READBACK_RETRY_MS)
            reported = readVolume()
        }
        return reported
    }

    private fun updateTarget(level: PlaybackVolumeLevel) {
        if (target == level) return
        target = level
        onTargetChanged(level)
    }

    private fun launchVolumeTask(task: suspend CoroutineScope.() -> Unit): Job = scope.launch {
        try {
            task()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            ensureActive()
            onFinished(Result.failure(failure))
        }
    }

    private companion object {
        const val MAX_INITIAL_DIRECTIONS = 128
        const val WRITE_INTERVAL_MS = 120L
        const val READBACK_QUIET_MS = 350L
        const val READBACK_RETRIES = 2
        const val READBACK_RETRY_MS = 300L
    }
}
