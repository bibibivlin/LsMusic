package com.linxyi.lsmusic.ui

import com.linxyi.lsmusic.dlna.MediaEntry

data class BrowsePageKey(
    val serverId: String,
    val objectId: String,
)

enum class LibraryPageKind {
    DIRECTORY,
    ALBUM,
    RESOLVING,
}

enum class BrowseLoadStatus {
    WAITING_FOR_DEVICE,
    LOADING,
    LOADED,
    FAILED,
}

// A loaded empty directory is refreshable too. Navigation itself still uses the cache.
internal val LsMusicUiState.canRefreshDirectory: Boolean
    get() = !usesSystemAudio && browseLoadStatus == BrowseLoadStatus.LOADED &&
        browsePageKey != null && browsePageKey.serverId == selectedServerId

internal enum class LibraryContentStatus {
    LOADING,
    NO_SERVER,
    SERVER_UNAVAILABLE,
    LOAD_FAILED,
    EMPTY,
    CONTENT,
}

internal fun resolveLibraryContentStatus(
    browseLoadStatus: BrowseLoadStatus,
    isSearching: Boolean,
    hasSelectedServer: Boolean,
    selectedServerAvailable: Boolean,
    visibleEntriesEmpty: Boolean,
): LibraryContentStatus {
    if (browseLoadStatus == BrowseLoadStatus.LOADED) {
        return if (visibleEntriesEmpty) LibraryContentStatus.EMPTY else LibraryContentStatus.CONTENT
    }
    if (browseLoadStatus == BrowseLoadStatus.LOADING) return LibraryContentStatus.LOADING
    if (!hasSelectedServer) {
        return if (isSearching) LibraryContentStatus.LOADING else LibraryContentStatus.NO_SERVER
    }
    if (!selectedServerAvailable) {
        return if (isSearching) LibraryContentStatus.LOADING else LibraryContentStatus.SERVER_UNAVAILABLE
    }
    return if (browseLoadStatus == BrowseLoadStatus.FAILED) LibraryContentStatus.LOAD_FAILED else LibraryContentStatus.LOADING
}

internal fun resolveLibraryPageKind(
    hint: LibraryPageKind,
    entries: List<MediaEntry>?,
): LibraryPageKind {
    if (entries == null) return hint
    if (entries.isEmpty()) {
        return if (hint == LibraryPageKind.ALBUM) LibraryPageKind.ALBUM else LibraryPageKind.DIRECTORY
    }
    if (entries.any { it.isContainer }) return LibraryPageKind.DIRECTORY
    return LibraryPageKind.ALBUM
}

data class BrowseViewState(
    val query: String = "",
    val useGrid: Boolean? = null,
    val anchorEntryKey: String? = null,
    val fallbackItemIndex: Int = 0,
    val scrollOffset: Int = 0,
    val unfilteredPosition: BrowseScrollPosition? = null,
)

data class BrowseScrollPosition(
    val anchorEntryKey: String? = null,
    val fallbackItemIndex: Int = 0,
    val scrollOffset: Int = 0,
)

internal const val MEDIA_ENTRY_KEY_PREFIX = "media:"
internal const val LIBRARY_GRID_HEADER_COUNT = 3

internal fun mediaEntryKey(entry: MediaEntry): String =
    "$MEDIA_ENTRY_KEY_PREFIX${entry.parentId}:${entry.id}"

internal fun browseItemIndex(
    entries: List<MediaEntry>,
    position: BrowseScrollPosition,
    headerCount: Int,
): Int {
    val anchorIndex = position.anchorEntryKey?.let { anchorKey ->
        entries.indexOfFirst { mediaEntryKey(it) == anchorKey }
            .takeIf { it >= 0 }
            ?.plus(headerCount)
    }
    val maximumIndex = (headerCount + entries.lastIndex).coerceAtLeast(0)
    return (anchorIndex ?: position.fallbackItemIndex).coerceIn(0, maximumIndex)
}

internal fun initialBrowseItemIndex(
    entries: List<MediaEntry>,
    viewState: BrowseViewState,
    headerCount: Int,
): Int = browseItemIndex(
    entries = entries,
    position = BrowseScrollPosition(viewState.anchorEntryKey, viewState.fallbackItemIndex, viewState.scrollOffset),
    headerCount = headerCount,
)

/** A short trip is no farther than approximately one currently visible viewport. */
internal fun isLibrarySearchNearTop(firstVisibleIndex: Int, lastVisibleIndex: Int): Boolean {
    val visibleItemCount = (lastVisibleIndex - firstVisibleIndex + 1).coerceAtLeast(1)
    return firstVisibleIndex <= visibleItemCount
}

internal fun MediaEntry.matchesLibraryQuery(query: String): Boolean =
    title.contains(query, ignoreCase = true) ||
        creator.contains(query, ignoreCase = true) ||
        albumArtist.contains(query, ignoreCase = true)

internal fun directionalPrefetchRange(
    firstVisibleIndex: Int,
    lastVisibleIndex: Int,
    lastEntryIndex: Int,
    prefetchCount: Int,
    forward: Boolean,
): IntRange {
    if (lastEntryIndex < 0 || firstVisibleIndex > lastVisibleIndex || prefetchCount <= 0) return IntRange.EMPTY
    return if (forward) {
        val first = lastVisibleIndex + 1
        val last = (lastVisibleIndex + prefetchCount).coerceAtMost(lastEntryIndex)
        if (first <= last) first..last else IntRange.EMPTY
    } else {
        val first = (firstVisibleIndex - prefetchCount).coerceAtLeast(0)
        val last = firstVisibleIndex - 1
        if (first <= last) first..last else IntRange.EMPTY
    }
}

internal fun directionalPrefetchIndices(
    firstVisibleIndex: Int,
    lastVisibleIndex: Int,
    lastEntryIndex: Int,
    prefetchCount: Int,
    forward: Boolean,
): List<Int> {
    val range = directionalPrefetchRange(
        firstVisibleIndex = firstVisibleIndex,
        lastVisibleIndex = lastVisibleIndex,
        lastEntryIndex = lastEntryIndex,
        prefetchCount = prefetchCount,
        forward = forward,
    )
    return if (forward) range.toList() else range.reversed().toList()
}

internal fun albumArtworkRetryDelayMillis(failureCount: Int): Long? = when (failureCount) {
    1 -> 350L
    2 -> 1_000L
    3 -> 3_000L
    else -> null
}

internal class LibraryFastScrollRange(
    val itemCount: Int,
    val columns: Int,
    scrolledRows: Float,
    remainingRows: Float,
) {
    val lastRow = lastRow(itemCount, columns)
    private val scrollableRows = scrolledRows + remainingRows
    val positionFraction = if (scrollableRows > 0f) scrolledRows / scrollableRows else 0f

    fun targetRow(positionFraction: Float): Float =
        (positionFraction.coerceIn(0f, 1f) * scrollableRows).coerceAtMost(lastRow + 1f)

    fun firstItemInRow(row: Int): Int {
        val clampedRow = row.coerceIn(0, lastRow)
        if (clampedRow < LIBRARY_GRID_HEADER_COUNT) return clampedRow
        return LIBRARY_GRID_HEADER_COUNT + (clampedRow - LIBRARY_GRID_HEADER_COUNT) * columns
    }

    companion object {
        fun lastRow(itemCount: Int, columns: Int): Int {
            val lastItem = (itemCount - 1).coerceAtLeast(0)
            if (lastItem < LIBRARY_GRID_HEADER_COUNT) return lastItem
            return LIBRARY_GRID_HEADER_COUNT + (lastItem - LIBRARY_GRID_HEADER_COUNT) / columns
        }
    }
}

internal data class CachedBrowsePage(
    val entries: List<MediaEntry>? = null,
    val viewState: BrowseViewState = BrowseViewState(),
)

/**
 * Keeps ancestors available for instant back navigation and retains a bounded set of other
 * recently visited directories. A null entries value means that the directory has never loaded;
 * an empty list is a successfully loaded empty directory.
 */
internal class LibraryBrowseStore(
    private val maxUnpinnedPages: Int = DEFAULT_MAX_UNPINNED_PAGES,
) {
    private val pages = LinkedHashMap<BrowsePageKey, CachedBrowsePage>(16, 0.75f, true)
    private val latestRequests = mutableMapOf<BrowsePageKey, Long>()
    private var nextRequestGeneration = 0L

    fun page(key: BrowsePageKey): CachedBrowsePage? = pages[key]

    fun storeEntries(key: BrowsePageKey, entries: List<MediaEntry>) {
        val old = pages[key]
        pages[key] = CachedBrowsePage(entries = entries, viewState = old?.viewState ?: BrowseViewState())
    }

    fun storeViewState(key: BrowsePageKey, viewState: BrowseViewState) {
        val old = pages[key]
        pages[key] = CachedBrowsePage(entries = old?.entries, viewState = viewState)
    }

    fun beginRequest(key: BrowsePageKey): Long {
        val generation = ++nextRequestGeneration
        latestRequests[key] = generation
        return generation
    }

    fun isLatestRequest(key: BrowsePageKey, generation: Long): Boolean =
        latestRequests[key] == generation

    /** Addresses embedded in entries can expire independently of a directory's view state. */
    fun invalidateEntries() {
        pages.replaceAll { _, page -> page.copy(entries = null) }
        latestRequests.clear()
    }

    fun trim(pinnedKeys: Set<BrowsePageKey>) {
        var unpinnedCount = pages.keys.count { it !in pinnedKeys }
        if (unpinnedCount <= maxUnpinnedPages) return

        val iterator = pages.entries.iterator()
        while (iterator.hasNext() && unpinnedCount > maxUnpinnedPages) {
            val entry = iterator.next()
            if (entry.key !in pinnedKeys) {
                iterator.remove()
                latestRequests.remove(entry.key)
                unpinnedCount--
            }
        }
    }

    fun clear() {
        pages.clear()
        latestRequests.clear()
    }

    internal fun cachedKeys(): Set<BrowsePageKey> = pages.keys.toSet()

    private companion object {
        const val DEFAULT_MAX_UNPINNED_PAGES = 24
    }
}
