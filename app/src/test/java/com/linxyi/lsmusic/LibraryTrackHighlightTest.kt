package com.linxyi.lsmusic

import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.dlna.RemotePlaybackState
import com.linxyi.lsmusic.ui.AlbumSort
import com.linxyi.lsmusic.ui.AppPreferences
import com.linxyi.lsmusic.ui.BrowseLoadStatus
import com.linxyi.lsmusic.ui.BrowseViewState
import com.linxyi.lsmusic.ui.LibraryUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTrackHighlightTest {
    private val track = MediaEntry(
        "1", "album", "Track", resourceUri = "http://server-a/track", isContainer = false,
    )
    private val library = LibraryUiState(
        entries = listOf(track), albumSort = AlbumSort.SERVER_DEFAULT, path = emptyList(),
        browsePageKey = null, browseViewState = BrowseViewState(), preferences = AppPreferences(),
        isSearching = false, servers = emptyList(), selectedServerId = "server-a",
        browseLoadStatus = BrowseLoadStatus.LOADED, albumArtwork = null,
        currentTrackId = track.id, currentTrackUri = track.resourceUri, playbackState = RemotePlaybackState.PLAYING,
    )

    @Test
    fun highlightsOnlyThePlayingResourceWithTheSameObjectId() {
        assertTrue(library.isPlaying(track))
        assertFalse(library.isPlaying(track.copy(resourceUri = "http://server-b/track")))
        assertFalse(library.isPlaying(track.copy(id = "2")))
        assertFalse(library.copy(playbackState = RemotePlaybackState.PAUSED).isPlaying(track))
        assertFalse(library.copy(currentTrackUri = null).isPlaying(track.copy(resourceUri = null)))
    }
}
