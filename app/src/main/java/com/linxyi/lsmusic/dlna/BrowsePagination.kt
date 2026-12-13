package com.linxyi.lsmusic.dlna

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val DIRECTORY_PAGE_SIZE = 200L
private const val ARTWORK_LIMIT = 8
private const val MAX_DIRECTORY_PAGES = 4_096

internal data class BrowsePage(
    val entries: List<MediaEntry>,
    val objectIds: List<String>,
    val numberReturned: Long,
    val totalMatches: Long,
    val updateId: Long,
)

/**
 * Return a complete directory, or null if the server did not give us a coherent snapshot.
 * Transport failures propagate to the existing connection recovery path. Never cache a prefix
 * as a complete page or confuse a failed request with an empty directory.
 */
internal suspend fun browseDirectory(
    artworkOnly: Boolean,
    request: suspend (startingIndex: Long, requestedCount: Long) -> BrowsePage,
): List<MediaEntry>? {
    if (artworkOnly) return request(0L, ARTWORK_LIMIT.toLong()).entries.take(ARTWORK_LIMIT)

    // If the library changes during a browse, restart once instead of splicing two versions.
    repeat(2) {
        val entries = mutableListOf<MediaEntry>()
        val seen = mutableSetOf<String>()
        var startingIndex = 0L
        var updateId: Long? = null
        var total: Long? = null
        var pages = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            if (++pages > MAX_DIRECTORY_PAGES) return null
            val page = request(startingIndex, DIRECTORY_PAGE_SIZE)
            if (updateId != null && updateId != page.updateId) break
            updateId = page.updateId
            // Zero can mean unknown, and some servers use the unsigned maximum instead.
            if (page.totalMatches in 1L until 0xffff_ffffL) {
                if (total != null && total != page.totalMatches) break
                total = page.totalMatches
            }

            // Advance by the wire count, including items without a usable resource. Servers
            // can return fewer objects than requested even before reaching the final page.
            if (page.numberReturned != page.objectIds.size.toLong()) return null
            if (page.numberReturned == 0L) return entries.takeIf { total == null || startingIndex == total }
            if (page.objectIds.any { !seen.add(it) }) return null
            startingIndex += page.numberReturned
            if (total != null && startingIndex > total) return null
            entries.addAll(page.entries)
            if (startingIndex == total) return entries
        }
    }
    return null
}
