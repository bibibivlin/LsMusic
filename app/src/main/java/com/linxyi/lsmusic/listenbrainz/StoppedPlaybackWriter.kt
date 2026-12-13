package com.linxyi.lsmusic.listenbrainz

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/** The repository outlives the player owner. Keep token changes gated until disk commit. */
internal class StoppedPlaybackWriter(
    private val enqueue: suspend (PendingListen) -> Unit,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val writes = AtomicInteger()
    val isWriting: Boolean get() = writes.get() > 0

    fun save(record: PendingListen, onSaved: () -> Unit, onFailure: () -> Unit) {
        writes.incrementAndGet()
        scope.launch {
            try {
                enqueue(record)
                onSaved()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onFailure()
            }
        }.invokeOnCompletion { writes.decrementAndGet() }
    }
}
