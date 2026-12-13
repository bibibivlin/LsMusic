package com.linxyi.lsmusic.backup

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A single process-wide attempt shared by the activity and the persisted upload job. */
internal class StorageStartup(
    private val ioScope: CoroutineScope,
    private val initialize: () -> Unit,
) {
    enum class Phase { LOADING, FAILED, READY }

    private val phase = MutableStateFlow(Phase.LOADING)
    val state = phase.asStateFlow()

    init {
        launchAttempt()
    }

    fun retry() {
        if (phase.compareAndSet(Phase.FAILED, Phase.LOADING)) launchAttempt()
    }

    suspend fun awaitReady(): Boolean = state.first { it != Phase.LOADING } == Phase.READY

    private fun launchAttempt() {
        ioScope.launch {
            phase.value = try {
                initialize()
                Phase.READY
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The data may contain credentials. Keep the files intact and do not log their contents.
                Phase.FAILED
            }
        }
    }
}
