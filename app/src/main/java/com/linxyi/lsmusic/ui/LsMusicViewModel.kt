package com.linxyi.lsmusic.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.SystemClock
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityManager
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.linxyi.lsmusic.artwork.AlbumArtworkRepository
import com.linxyi.lsmusic.backup.AppBackupCodec
import com.linxyi.lsmusic.backup.AppBackupData
import com.linxyi.lsmusic.backup.AppBackupStorage
import com.linxyi.lsmusic.LsMusicApplication
import com.linxyi.lsmusic.backup.BackupSession
import com.linxyi.lsmusic.backup.BackupTokenValidation
import com.linxyi.lsmusic.backup.validateBackupToken
import com.linxyi.lsmusic.backup.nonEmptyBackupSecrets
import com.linxyi.lsmusic.backup.finishEligibleListen
import com.linxyi.lsmusic.backup.TokenChangeDecision
import com.linxyi.lsmusic.backup.decideTokenChange
import com.linxyi.lsmusic.backup.persistAndIncludeCurrentListens
import com.linxyi.lsmusic.backup.UnsupportedBackupVersion
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.DlnaController
import com.linxyi.lsmusic.dlna.DlnaDevice
import com.linxyi.lsmusic.dlna.DlnaDeviceKind
import com.linxyi.lsmusic.dlna.DlnaRequestException
import com.linxyi.lsmusic.dlna.ArtworkCandidate
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.dlna.RemotePlaybackState
import com.linxyi.lsmusic.dlna.artworkCandidatesWithFallback
import com.linxyi.lsmusic.dlna.isPauseRejected
import com.linxyi.lsmusic.dlna.selectThumbnailArtworkUri
import com.linxyi.lsmusic.playback.LocalPlaybackService
import com.linxyi.lsmusic.playback.RemotePlaybackService
import com.linxyi.lsmusic.playback.RemoteVolumeAdjustment
import com.linxyi.lsmusic.playback.SleepTimerScheduler
import com.linxyi.lsmusic.playback.VolumeDirection
import com.linxyi.lsmusic.playback.cast.SystemAudioFormat
import com.linxyi.lsmusic.listenbrainz.ListenBrainzClient
import com.linxyi.lsmusic.listenbrainz.ListenBrainzPlaybackObservation
import com.linxyi.lsmusic.listenbrainz.ListenBrainzPlaybackReport
import com.linxyi.lsmusic.listenbrainz.ListenBrainzPlaybackTracker
import com.linxyi.lsmusic.listenbrainz.EmbeddedAudioMetadataReader
import com.linxyi.lsmusic.listenbrainz.ListenBrainzUploadScheduler
import com.linxyi.lsmusic.listenbrainz.PendingListen
import com.linxyi.lsmusic.listenbrainz.PendingListenRepository
import com.linxyi.lsmusic.listenbrainz.describeListenBrainzValidationFailure
import com.linxyi.lsmusic.listenbrainz.ListenBrainzValidationFailure
import com.linxyi.lsmusic.listenbrainz.ListenBrainzValidationFailureKind
import com.linxyi.lsmusic.listenbrainz.shouldSubmitListen
import com.linxyi.lsmusic.lyrics.LyricsDiskCache
import com.linxyi.lsmusic.lyrics.LyricsLoadState
import com.linxyi.lsmusic.lyrics.LyricsProviderId
import com.linxyi.lsmusic.lyrics.LyricsQuery
import com.linxyi.lsmusic.lyrics.LyricsRepository
import com.linxyi.lsmusic.lyrics.LyricsRepositoryResult
import com.linxyi.lsmusic.lyrics.LyricsTranslationMode
import com.linxyi.lsmusic.lyrics.NetEaseLyricsProvider
import com.linxyi.lsmusic.lyrics.QqLyricsProvider
import com.linxyi.lsmusic.lyrics.normalizedProviderOrder
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.UUID

enum class ListenBrainzTokenValidationStatus { IDLE, CHECKING, VALID, INVALID, ERROR }

data class ListenBrainzTokenValidationUiState(
    val status: ListenBrainzTokenValidationStatus = ListenBrainzTokenValidationStatus.IDLE,
    val message: UiText? = null,
    val checkedToken: String? = null,
    val confirmPendingListens: Boolean = false,
)

private fun ListenBrainzValidationFailure.toUiText(previousTokenKept: Boolean): UiText {
    val base = when (kind) {
        ListenBrainzValidationFailureKind.UNKNOWN_HOST -> UiText.Resource(R.string.listenbrainz_unknown_host)
        ListenBrainzValidationFailureKind.TIMEOUT -> UiText.Resource(R.string.listenbrainz_timeout)
        ListenBrainzValidationFailureKind.CONNECTION -> UiText.Resource(R.string.listenbrainz_connection_failed)
        ListenBrainzValidationFailureKind.SSL -> UiText.Resource(R.string.listenbrainz_ssl_failed)
        ListenBrainzValidationFailureKind.UNRECOGNIZED_RESPONSE -> UiText.Resource(R.string.listenbrainz_unrecognized_response)
        ListenBrainzValidationFailureKind.HTTP_STATUS -> UiText.Resource(
            R.string.listenbrainz_http_status,
            listOf(statusCode ?: 0),
        )
        ListenBrainzValidationFailureKind.REQUEST -> UiText.Resource(
            R.string.listenbrainz_validation_request_failed,
            listOf(detail ?: UiText.Resource(R.string.unknown_network_or_service_error)),
        )
    }
    return UiText.Resource(
        if (previousTokenKept) R.string.listenbrainz_validation_failure_saved
        else R.string.listenbrainz_validation_failure_unsaved,
        listOf(base),
    )
}

data class BrowseLocation(
    val id: String,
    val title: String? = null,
    val artworkUri: String? = null,
    val artworkCandidates: List<ArtworkCandidate> = artworkUri?.let {
        listOf(ArtworkCandidate(it))
    }.orEmpty(),
    val albumArtist: String? = null,
    val year: Int? = null,
    val pageKind: LibraryPageKind = LibraryPageKind.DIRECTORY,
)

data class AlbumArtworkUiState(
    val pageKey: BrowsePageKey,
    val targetSizePx: Int,
    val displayUri: String?,
)

internal fun shouldApplyAlbumArtworkResult(
    currentPageKey: BrowsePageKey?,
    resultPageKey: BrowsePageKey,
    currentGeneration: Long,
    resultGeneration: Long,
): Boolean = currentPageKey == resultPageKey && currentGeneration == resultGeneration

private data class RemoteMediaSessionSnapshot(
    val rendererId: String?,
    val mediaId: String?,
    val mediaUri: String?,
    val title: String?,
    val artist: String?,
    val album: String?,
    val genre: String?,
    val trackNumber: Int?,
    val artworkUri: String?,
    val isPlaying: Boolean,
    val isActive: Boolean,
    val positionMs: Long,
    val durationMs: Long,
)

private data class ListenBrainzStateSnapshot(
    val track: MediaEntry?,
    val playbackGeneration: Long,
    val playbackState: RemotePlaybackState,
    val positionMs: Long,
    val durationMs: Long,
    val preferences: AppPreferences,
)

private sealed interface ListenBrainzSubmission {
    val token: String

    data class NowPlaying(
        override val token: String,
        val track: MediaEntry,
        val durationMs: Long,
        val playbackGeneration: Long,
    ) : ListenBrainzSubmission
}

data class LsMusicUiState(
    val servers: List<DlnaDevice> = emptyList(),
    val renderers: List<DlnaDevice> = emptyList(),
    val selectedServerId: String? = null,
    val selectedRendererId: String? = null,
    val rememberedServer: DlnaDevice? = null,
    val rememberedRenderer: DlnaDevice? = null,
    val entries: List<MediaEntry> = emptyList(),
    val albumSort: AlbumSort = AlbumSort.SERVER_DEFAULT,
    val path: List<BrowseLocation> = listOf(BrowseLocation("0")),
    val browsePageKey: BrowsePageKey? = null,
    val browseViewState: BrowseViewState = BrowseViewState(),
    val queue: List<QueueItem> = emptyList(),
    val currentQueueIndex: Int = -1,
    val playbackOrder: PlaybackOrder = PlaybackOrder(),
    val playbackGeneration: Long = 0L,
    // Controls reflect the requested state even while waiting for the renderer or buffering.
    val playbackState: RemotePlaybackState = RemotePlaybackState.STOPPED,
    val awaitingPlayback: Boolean = false,
    val positionMs: Long = 0L,
    val seekGeneration: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val lyricsLoadState: LyricsLoadState = LyricsLoadState.Idle,
    val lyricsPlaybackGeneration: Long? = null,
    val lyricsTrackId: String? = null,
    val lyricsCacheBytes: Long = 0L,
    val isClearingLyricsCache: Boolean = false,
    val preferences: AppPreferences = AppPreferences(),
    val systemAudioCast: SystemAudioCastSession? = null,
    val galleryScreenKey: String? = null,
    val hasMultipleGalleryScreens: Boolean = false,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val sleepTimerPermissionRequest: SleepTimerRequest? = null,
    val listenBrainzTokenValidation: ListenBrainzTokenValidationUiState = ListenBrainzTokenValidationUiState(),
    val pendingListens: List<PendingListen> = emptyList(),
    val isPendingListensUploading: Boolean = false,
    val destination: AppDestination = AppDestination.LIBRARY,
    val miniPlayerReturnDestination: AppDestination? = null,
    val isSearching: Boolean = true,
    val browseLoadStatus: BrowseLoadStatus = BrowseLoadStatus.WAITING_FOR_DEVICE,
    val artworkRecoveryGeneration: Long = 0L,
    val albumArtwork: AlbumArtworkUiState? = null,
    val error: UiText? = null,
    val exitStatus: ExitStatus = ExitStatus.IDLE,
    val exitError: UiText? = null,
    val exitWarning: UiText? = null,
    val dataBackup: DataBackupUiState = DataBackupUiState(),
    val dataImportGeneration: Long = 0L,
) {
    internal val observedPlaybackState: RemotePlaybackState
        get() = if (playbackState == RemotePlaybackState.PLAYING && awaitingPlayback) {
            RemotePlaybackState.PAUSED
        } else playbackState

    internal val isOutputPlaying: Boolean
        get() = observedPlaybackState == RemotePlaybackState.PLAYING

    val gallerySize: GallerySize
        get() = preferences.gallerySizeForScreen(galleryScreenKey)

    val currentTrack: MediaEntry?
        get() = currentQueueItem?.track

    val usesSystemAudio: Boolean
        get() = preferences.systemAudioEnabled && preferences.systemAudioSourceSelected

    val castRenderer: DlnaDevice?
        get() = renderers.firstOrNull { it.id == selectedRendererId && it.id != LsMusicViewModel.LOCAL_RENDERER_ID }

    val currentQueueItem: QueueItem?
        get() = if (usesSystemAudio) null else queue.getOrNull(currentQueueIndex)

    val isBrowsing: Boolean
        get() = browseLoadStatus == BrowseLoadStatus.LOADING
}

internal fun LsMusicUiState.withDestination(destination: AppDestination): LsMusicUiState =
    if (destination == this.destination) this else copy(
        destination = destination,
        miniPlayerReturnDestination = null,
    )

internal fun LsMusicUiState.openNowPlayingFromMiniPlayer(): LsMusicUiState =
    if (destination == AppDestination.NOW_PLAYING) this else copy(
        destination = AppDestination.NOW_PLAYING,
        miniPlayerReturnDestination = destination,
    )

class LsMusicViewModel(application: Application) : AndroidViewModel(application) {
    private val dlna = DlnaController(application)
    private val preferenceStore = AppPreferencesStore(application)
    private val accessibilityManager = application.getSystemService(AccessibilityManager::class.java)
    private val listenBrainzClient = ListenBrainzClient()
    private val embeddedAudioMetadataReader = EmbeddedAudioMetadataReader()
    private val albumArtworkRepository = AlbumArtworkRepository.create(application)
    private val albumThumbnailRequests = Semaphore(2)
    private val listenBrainzPlaybackTracker = ListenBrainzPlaybackTracker()
    private val pendingListenRepository = PendingListenRepository.get(application)
    private val sessionStore = (application as LsMusicApplication).sessions
    private val savedSession = sessionStore.current
    private val backupStorage = AppBackupStorage(application, preferenceStore, pendingListenRepository, sessionStore)
    private var importCandidate: AppBackupData? = null
    private var restoringData = false
    private var sessionSaveJob: Job? = null
    private val lyricsRepository = LyricsRepository(
        providers = listOf(NetEaseLyricsProvider(), QqLyricsProvider()),
        cache = LyricsDiskCache(File(application.cacheDir, "online-lyrics-v1")),
    )
    private val listenBrainzSubmissions = Channel<ListenBrainzSubmission>(Channel.BUFFERED)
    private val libraryBrowseStore = LibraryBrowseStore()
    private var browseJob: Job? = null
    private var browseNeedsConnection = false
    private var selectedServerLocation: String? = null
    private var lastDlnaRecoveryGeneration = 0L
    private var rememberedServer = preferenceStore.lastServer()
    private var rememberedRenderer = preferenceStore.lastRenderer()?.let {
        if (it.id == LOCAL_RENDERER_ID) LOCAL_RENDERER else it
    }
    private val _uiState = MutableStateFlow(
        LsMusicUiState(
            selectedServerId = rememberedServer?.id,
            selectedRendererId = rememberedRenderer?.id ?: LOCAL_RENDERER_ID,
            rememberedServer = rememberedServer,
            rememberedRenderer = rememberedRenderer ?: LOCAL_RENDERER,
            browsePageKey = rememberedServer?.id?.let { BrowsePageKey(it, ROOT_OBJECT_ID) },
            albumSort = preferenceStore.albumSort(rememberedServer?.id),
            preferences = preferenceStore.load(),
            pendingListens = pendingListenRepository.records.value,
            isPendingListensUploading = pendingListenRepository.isUploading.value,
            queue = savedSession.queue,
            currentQueueIndex = savedSession.currentQueueIndex,
            playbackOrder = savedSession.playbackOrder,
            durationMs = parseTimeMs(savedSession.queue.getOrNull(savedSession.currentQueueIndex)?.track?.duration),
        ),
    )
    val uiState: StateFlow<LsMusicUiState> = _uiState.asStateFlow()
    private val systemAudio = SystemAudioCastController(application, dlna, viewModelScope,
        onChanged = { cast -> _uiState.update { it.copy(systemAudioCast = cast) } },
        onError = ::showError,
    )
    private val _playbackVolumeFeedback = MutableStateFlow<PlaybackVolumeFeedback?>(null)
    internal val playbackVolumeFeedback = _playbackVolumeFeedback.asStateFlow()
    private var remoteVolumeAdjustment: RemoteVolumeAdjustment? = null
    private var volumeFeedbackTimeoutJob: Job? = null
    private val _queueAddedEvents = MutableSharedFlow<Int>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val queueAddedEvents = _queueAddedEvents.asSharedFlow()
    private val localOwnerId = UUID.randomUUID().toString()
    private val controllerFuture = MediaController.Builder(
        application,
        SessionToken(application, ComponentName(application, LocalPlaybackService::class.java)),
    ).setConnectionHints(Bundle().apply {
        putString(LocalPlaybackService.EXTRA_OWNER, localOwnerId)
    }).buildAsync()
    private var localController: MediaController? = null
    private var pendingLocalPlayback: String? = null
    private var localPlaybackReadyQueueId: String? = null
    @Volatile private var playbackCommandGeneration = 0L
    private val sleepTimerScheduler = SleepTimerScheduler(application)
    private var sleepTimerDeadlineJob: Job? = null
    private var sleepTimerActionJob: Job? = null
    private var sleepTimerAlarmCompletion: (() -> Unit)? = null
    private var initialServerSelectionResolved = false
    private var initialRendererSelectionResolved = false
    private var userSelectedServer = false
    private var userSelectedRenderer = false
    private var remoteSessionServiceStarted = false
    private var remotePlaybackMonitor = RemotePlaybackMonitor()
    private var remotePollJob: Job? = null
    private var pendingRemoteCommand: (() -> Boolean)? = null
    private var remoteTrackRequestedAtMs = 0L
    private var listenBrainzTokenValidationJob: Job? = null
    private var pendingListenUploadJob: Job? = null
    private var lyricsJob: Job? = null
    private var albumArtworkJob: Job? = null
    private var discoveryJob: Job? = null
    private var playbackProgressJob: Job? = null
    private var remoteSessionJob: Job? = null
    private var nowPlayingJob: Job? = null
    private var nowPlayingRequestJob: Job? = null
    private var listenTrackingJob: Job? = null
    private var localControllerReleased = false
    private val unpersistedListens = linkedMapOf<String, PendingListen>()
    private val pendingImportListenIds = linkedSetOf<String>()
    private var lastFinishedListen: PendingListen? = null
    private val exitRecordIds = linkedSetOf<String>()
    private var exitRendererId: String? = null
    private var exitPreferences = AppPreferences()
    private val exiting: Boolean get() = _uiState.value.exitStatus != ExitStatus.IDLE
    private val exitCoordinator = AppExitCoordinator(
        scope = viewModelScope,
        begin = ::beginExit,
        stopPlayback = ::stopPlaybackForExit,
        persist = ::persistExitRecords,
        finishReporting = ::finishExitReporting,
        onProgress = { progress ->
            _uiState.update { it.copy(
                exitStatus = progress.status,
                exitError = progress.error,
                exitWarning = progress.warning,
            ) }
        },
    )
    private var albumArtworkGeneration = 0L
    private var albumArtworkRequestIdentity: String? = null
    private var albumArtworkRequestRecoveryGeneration = 0L
    private var albumArtworkResolved = false

    private val remoteMediaCommandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == LocalPlaybackService.ACTION_QUEUE_SKIP) {
                if (exiting || restoringData || intent.getStringExtra(LocalPlaybackService.EXTRA_OWNER) != localOwnerId) return
                val forward = intent.getBooleanExtra(LocalPlaybackService.EXTRA_NEXT, false)
                if (_uiState.value.canSkipLocally(intent.getStringExtra(LocalPlaybackService.EXTRA_QUEUE_ID), forward)) {
                    if (forward) next() else previous()
                }
                return
            }
            if (intent.action == LocalPlaybackService.ACTION_SLEEP_BOUNDARY) {
                val timer = _uiState.value.sleepTimer
                if (timer.token != intent.getStringExtra(LocalPlaybackService.EXTRA_TIMER_TOKEN)) return
                if (timer.phase != SleepTimerPhase.FINISHING_TRACK) return
                if (intent.getBooleanExtra(LocalPlaybackService.EXTRA_COMPLETED, false)) {
                    finishSleepTrack()
                } else {
                    cancelSleepTimer()
                }
                return
            }
            if (intent.action != RemotePlaybackService.ACTION_REMOTE_CONTROL) return
            handleRemoteMediaCommand(
                intent.getStringExtra(RemotePlaybackService.EXTRA_COMMAND),
                intent.getLongExtra(RemotePlaybackService.EXTRA_POSITION_MS, 0L),
            )
        }
    }

    private val localPlayerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = updateLocalPlaybackState()

        override fun onPlaybackStateChanged(playbackState: Int) = updateLocalPlaybackState()

        // Pausing during buffering changes neither isPlaying nor playbackState.
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updateLocalPlaybackState()

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK && reason != Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) return
            val currentQueueId = _uiState.value.currentQueueItem?.queueId ?: return
            if (exiting || restoringData || _uiState.value.selectedRendererId != LOCAL_RENDERER_ID ||
                localController?.currentMediaItem?.mediaId != currentQueueId
            ) return
            _uiState.update {
                it.copy(positionMs = newPosition.positionMs.coerceAtLeast(0L), seekGeneration = it.seekGeneration + 1L)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (exiting || restoringData || _uiState.value.usesSystemAudio || _uiState.value.selectedRendererId != LOCAL_RENDERER_ID) return
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                val currentTrackId = _uiState.value.currentQueueItem?.queueId
                if (
                    isConfirmedLocalRepeatTransition(
                        currentTrackId = currentTrackId,
                        playbackReadyTrackId = localPlaybackReadyQueueId,
                        transitionedTrackId = mediaItem?.mediaId,
                    )
                ) {
                    localPlaybackReadyQueueId = null
                    handleAutomaticTrackEnd()
                }
                updateLocalPlaybackState()
                return
            }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                mediaItem?.mediaId != _uiState.value.currentQueueItem?.queueId) return
            val index = _uiState.value.queue.indexOfFirst { it.queueId == mediaItem?.mediaId }
            if (index >= 0) {
                if (index != _uiState.value.currentQueueIndex) cancelFinishingSleepTimer()
                _uiState.update {
                    it.copy(
                        currentQueueIndex = index,
                        playbackGeneration = if (index != it.currentQueueIndex) {
                            it.playbackGeneration + 1L
                        } else {
                            it.playbackGeneration
                        },
                        positionMs = 0L,
                    )
                }
            }
            updateLocalPlaybackState()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!exiting && !restoringData && !_uiState.value.usesSystemAudio && _uiState.value.selectedRendererId == LOCAL_RENDERER_ID) {
                cancelFinishingSleepTimer()
                _uiState.update { it.copy(playbackState = RemotePlaybackState.STOPPED) }
                showError(UiText.Resource(R.string.local_playback_failed, listOf(error.localizedMessage ?: getApplication<Application>().getString(R.string.unknown_playback_error))))
            }
        }
    }

    init {
        ContextCompat.registerReceiver(
            application,
            remoteMediaCommandReceiver,
            IntentFilter(RemotePlaybackService.ACTION_REMOTE_CONTROL).apply {
                addAction(LocalPlaybackService.ACTION_SLEEP_BOUNDARY)
                addAction(LocalPlaybackService.ACTION_QUEUE_SKIP)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        controllerFuture.addListener(
            {
                runCatching { controllerFuture.get() }
                    .onSuccess { controller ->
                        if (exiting || localControllerReleased) return@onSuccess
                        localController = controller
                        controller.addListener(localPlayerListener)
                        pendingLocalPlayback?.let { queueId ->
                            val latest = _uiState.value
                            if (latest.currentQueueItem?.queueId == queueId && latest.playbackState == RemotePlaybackState.PLAYING) {
                                playLocally(controller, latest.queue, latest.currentQueueIndex)
                            }
                        }
                        updateLocalPlaybackState()
                    }
                    .onFailure {
                        if (!exiting) {
                            pendingLocalPlayback = null
                            if (_uiState.value.selectedRendererId == LOCAL_RENDERER_ID) cancelFinishingSleepTimer()
                            _uiState.update { state ->
                                if (state.selectedRendererId == LOCAL_RENDERER_ID) state.copy(playbackState = RemotePlaybackState.STOPPED)
                                else state
                            }
                            showError(UiText.Resource(
                                R.string.local_player_connection_failed,
                                listOf(it.localizedMessage ?: getApplication<Application>().getString(R.string.unknown_network_or_service_error)),
                            ))
                        }
                    }
            },
            ContextCompat.getMainExecutor(application),
        )

        discoveryJob = viewModelScope.launch {
            dlna.snapshot.collect { snapshot ->
                if (restoringData) return@collect
                val old = _uiState.value
                val renderers = listOf(LOCAL_RENDERER) + snapshot.renderers
                val serverId = restoreDeviceSelection(
                    currentId = old.selectedServerId,
                    rememberedId = rememberedServer?.id,
                    fallbackId = snapshot.servers.firstOrNull()?.id,
                    isSearching = snapshot.isSearching,
                    initialSelectionResolved = initialServerSelectionResolved,
                    userSelectedDevice = userSelectedServer,
                )
                val rendererId = restoreDeviceSelection(
                    currentId = old.selectedRendererId,
                    rememberedId = rememberedRenderer?.id,
                    fallbackId = LOCAL_RENDERER_ID,
                    isSearching = snapshot.isSearching,
                    initialSelectionResolved = initialRendererSelectionResolved,
                    userSelectedDevice = userSelectedRenderer,
                )
                val liveServer = snapshot.servers.firstOrNull { it.id == serverId }
                val liveRenderer = renderers.firstOrNull { it.id == rendererId }
                val serverWasAvailable = old.servers.any { it.id == serverId }
                val serverChanged = serverId != old.selectedServerId
                val location = snapshot.serverLocations[serverId]
                val locationChanged = !serverChanged && location != null &&
                    selectedServerLocation?.let { it != location } == true
                if (serverChanged || location != null) selectedServerLocation = location
                val recovered = snapshot.recoveryGeneration != lastDlnaRecoveryGeneration
                lastDlnaRecoveryGeneration = snapshot.recoveryGeneration
                val serverReturned = liveServer != null && !serverWasAvailable
                val keepVisible = !serverChanged && old.browseLoadStatus == BrowseLoadStatus.LOADED
                val pageKey = serverId?.let {
                    old.browsePageKey?.takeUnless { serverChanged } ?: BrowsePageKey(it, ROOT_OBJECT_ID)
                }
                val shouldBrowse = !old.usesSystemAudio && liveServer != null && pageKey != null && (
                    serverChanged || locationChanged || old.browseLoadStatus == BrowseLoadStatus.WAITING_FOR_DEVICE ||
                        (browseNeedsConnection && browseJob?.isActive != true && (serverReturned || recovered))
                    )
                if (serverChanged) {
                    browseJob?.cancel()
                    libraryBrowseStore.clear()
                    cancelAlbumArtworkResolution()
                } else if (locationChanged) {
                    browseJob?.cancel()
                    libraryBrowseStore.invalidateEntries()
                    cancelAlbumArtworkResolution()
                }
                if (rendererId != LOCAL_RENDERER_ID && liveRenderer == null && old.renderers.any { it.id == rendererId }) {
                    remotePollJob?.cancel()
                    remotePlaybackMonitor.connectionInterrupted()
                    if (old.systemAudioCast != null) {
                        systemAudio.stop(sendRendererStop = false)
                        showError(UiText.Resource(R.string.error_renderer_unavailable))
                    }
                }
                if (rendererId != old.selectedRendererId) dismissPlaybackVolume()
                if (liveServer != null && liveServer != old.rememberedServer) {
                    preferenceStore.saveLastServer(liveServer)
                }
                if (liveRenderer != null && liveRenderer != old.rememberedRenderer) {
                    preferenceStore.saveLastRenderer(liveRenderer)
                }
                _uiState.update {
                    it.copy(
                        servers = snapshot.servers,
                        renderers = renderers,
                        selectedServerId = serverId,
                        selectedRendererId = rendererId,
                        rememberedServer = liveServer ?: it.rememberedServer,
                        rememberedRenderer = liveRenderer ?: it.rememberedRenderer,
                        entries = if (serverChanged) emptyList() else it.entries,
                        albumSort = if (serverChanged) {
                            preferenceStore.albumSort(serverId)
                        } else {
                            it.albumSort
                        },
                        path = if (serverChanged) {
                            listOf(BrowseLocation(ROOT_OBJECT_ID))
                        } else {
                            it.path
                        },
                        browsePageKey = pageKey,
                        browseViewState = if (serverChanged) BrowseViewState() else it.browseViewState,
                        browseLoadStatus = when {
                            shouldBrowse && !keepVisible -> BrowseLoadStatus.LOADING
                            serverChanged || (locationChanged && old.usesSystemAudio) -> BrowseLoadStatus.WAITING_FOR_DEVICE
                            else -> it.browseLoadStatus
                        },
                        artworkRecoveryGeneration = it.artworkRecoveryGeneration +
                            if (serverReturned || recovered) 1 else 0,
                        isSearching = snapshot.isSearching,
                        error = snapshot.error ?: it.error,
                    )
                }
                if (!snapshot.isSearching) {
                    initialServerSelectionResolved = true
                    initialRendererSelectionResolved = true
                }
                if (shouldBrowse) {
                    browse(pageKey, keepVisible = keepVisible)
                }
            }
        }

        playbackProgressJob = viewModelScope.launch {
            while (isActive) {
                refreshPlaybackProgress()
                delay(if (_uiState.value.selectedRendererId == LOCAL_RENDERER_ID) 500L else 1_000L)
            }
        }

        if (_uiState.value.preferences.lyricsEnabled) refreshLyricsCacheSize()

        if (pendingListenRepository.records.value.isNotEmpty()) {
            ListenBrainzUploadScheduler.schedule(application)
        }

        viewModelScope.launch {
            pendingListenRepository.records.collect { records ->
                _uiState.update { it.copy(pendingListens = records) }
            }
        }

        viewModelScope.launch {
            pendingListenRepository.isUploading.collect { isUploading ->
                _uiState.update { it.copy(isPendingListensUploading = isUploading) }
            }
        }

        viewModelScope.launch {
            uiState.map { it.playbackGeneration to it.currentTrack?.id }
                .distinctUntilChanged()
                .collect { (generation, trackId) ->
                    val current = _uiState.value
                    if (
                        current.lyricsPlaybackGeneration != null &&
                        (current.lyricsPlaybackGeneration != generation || current.lyricsTrackId != trackId)
                    ) {
                        cancelLyricsLoadAndReset()
                    }
                }
        }

        // Drag, shuffle and repeat changes need not change Media3's timeline.
        viewModelScope.launch {
            uiState.map { state ->
                state.backupSession().takeIf { state.selectedRendererId == LOCAL_RENDERER_ID && state.currentQueueItem != null }
            }.distinctUntilChanged().collect { queue ->
                if (queue != null) localController?.let(::publishLocalQueueControls)
            }
        }

        remoteSessionJob = viewModelScope.launch {
            uiState.map { state ->
                val track = state.currentTrack
                RemoteMediaSessionSnapshot(
                    rendererId = state.selectedRendererId,
                    mediaId = track?.id,
                    mediaUri = track?.resourceUri,
                    title = track?.title,
                    artist = track?.creator,
                    album = track?.album,
                    genre = track?.genre,
                    trackNumber = track?.trackNumber,
                    artworkUri = track?.artworkUri,
                    isPlaying = state.playbackState == RemotePlaybackState.PLAYING,
                    isActive = state.selectedRendererId != null &&
                        state.selectedRendererId != LOCAL_RENDERER_ID &&
                        track != null &&
                        state.playbackState != RemotePlaybackState.STOPPED,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                )
            }.distinctUntilChanged().collect(::publishRemoteMediaSession)
        }

        nowPlayingJob = viewModelScope.launch {
            for (submission in listenBrainzSubmissions) {
                nowPlayingRequestJob = launch {
                    try {
                        when (submission) {
                            is ListenBrainzSubmission.NowPlaying -> {
                                if (!canSubmitNowPlaying(submission)) return@launch
                                val track = embeddedAudioMetadataReader.enrich(submission.track)
                                if (!canSubmitNowPlaying(submission)) return@launch
                                listenBrainzClient.submitNowPlaying(submission.token, track, submission.durationMs)
                            }
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // Transient now-playing failures are silent; eligible listens are durable.
                    }
                }.also { it.join() }
            }
        }

        startListenTracking()
        startSessionSaving()
    }

    private fun startListenTracking() {
        listenTrackingJob = viewModelScope.launch {
            uiState.map { state ->
                ListenBrainzStateSnapshot(
                    track = state.currentTrack,
                    playbackGeneration = state.playbackGeneration,
                    playbackState = state.observedPlaybackState,
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    preferences = state.preferences,
                )
            }.distinctUntilChanged().collect(::trackListenBrainzPlayback)
        }
    }

    private fun LsMusicUiState.backupSession() = BackupSession(queue, currentQueueIndex, playbackOrder)

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun startSessionSaving() {
        sessionSaveJob = viewModelScope.launch {
            uiState.map { it.backupSession() }.distinctUntilChanged().debounce(300L).collect { session ->
                if (!restoringData) withContext(Dispatchers.IO) {
                    try { sessionStore.save(session) } catch (_: Exception) {
                        showError(UiText.Resource(R.string.backup_session_save_failed))
                    }
                }
            }
        }
    }

    fun exportData(uri: Uri, includeSecrets: Boolean) {
        if (exiting || restoringData || _uiState.value.dataBackup.isBusy) return
        _uiState.update { it.copy(dataBackup = DataBackupUiState(phase = DataBackupPhase.EXPORTING)) }
        val session = _uiState.value.backupSession()
        viewModelScope.launch {
            try {
                val snapshot = backupStorage.snapshot(session, includeSecrets)
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    requireNotNull(resolver.openOutputStream(uri, "wt")).use { AppBackupCodec.write(snapshot, it) }
                }
                _uiState.update { it.copy(dataBackup = DataBackupUiState(message = UiText.Resource(R.string.backup_export_success))) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(dataBackup = DataBackupUiState(message = UiText.Resource(R.string.backup_export_failed))) }
            }
        }
    }

    fun inspectDataImport(uri: Uri) {
        if (exiting || restoringData || _uiState.value.dataBackup.isBusy) return
        importCandidate = null
        // Keep the destination credential fixed while the user reviews the import.
        listenBrainzTokenValidationJob?.cancel()
        _uiState.update {
            it.copy(
                listenBrainzTokenValidation = ListenBrainzTokenValidationUiState(),
                dataBackup = DataBackupUiState(phase = DataBackupPhase.READING),
            )
        }
        viewModelScope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    requireNotNull(getApplication<Application>().contentResolver.openInputStream(uri)).use(AppBackupCodec::read)
                        .also { preferenceStore.validateBackup(it.preferences, it.secrets) }
                }
                importCandidate = data
                _uiState.update { it.copy(dataBackup = DataBackupUiState(
                    phase = DataBackupPhase.PREVIEW,
                    preferenceCount = data.preferences.size,
                    queueCount = data.session.queue.size,
                    pendingListenCount = data.pendingListens.size,
                    containsSecrets = nonEmptyBackupSecrets(data.secrets).isNotEmpty(),
                    containsListenBrainzToken = preferenceStore.tokenFromBackup(data.secrets).isNotBlank(),
                    hasLocalListenBrainzToken = it.preferences.listenBrainzToken.isNotBlank(),
                )) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(dataBackup = DataBackupUiState(message = UiText.Resource(
                    if (error is UnsupportedBackupVersion) R.string.backup_version_unsupported else R.string.backup_import_invalid,
                ))) }
            }
        }
    }

    fun dismissDataBackup() {
        if (restoringData || _uiState.value.dataBackup.isBusy) return
        importCandidate = null
        _uiState.update { it.copy(dataBackup = DataBackupUiState()) }
    }

    fun importData(includeSecrets: Boolean) {
        val data = importCandidate ?: return
        if (exiting || _uiState.value.dataBackup.phase != DataBackupPhase.PREVIEW) return
        _uiState.update { it.copy(dataBackup = it.dataBackup.copy(phase = DataBackupPhase.IMPORTING, message = null)) }
        viewModelScope.launch {
            val token = preferenceStore.tokenFromBackup(data.secrets).takeIf { includeSecrets }
            if (tokenChangeDecision(token, manual = false) != TokenChangeDecision.ALLOW) {
                showImportTokenPlaybackWarning()
                return@launch
            }
            val validation = validateBackupToken(token) { listenBrainzClient.validateToken(it).valid }
            if (validation != BackupTokenValidation.VALID) {
                val message = when (validation) {
                    BackupTokenValidation.INVALID -> R.string.backup_import_token_invalid
                    else -> R.string.backup_import_token_connection
                }
                _uiState.update { it.copy(dataBackup = it.dataBackup.copy(
                    phase = DataBackupPhase.PREVIEW, message = UiText.Resource(message),
                )) }
                return@launch
            }
            if (tokenChangeDecision(token, manual = false) != TokenChangeDecision.ALLOW) {
                showImportTokenPlaybackWarning()
                return@launch
            }
            val previousSession = _uiState.value.backupSession()
            restoringData = true
            dismissPlaybackVolume()
            pendingListenRepository.suspendUploadsForImport()
            try {
                // Stop producers before replacing their stores; never report an old playback with imported credentials.
                sessionSaveJob?.cancelAndJoin()
                listenBrainzTokenValidationJob?.cancelAndJoin()
                pendingListenUploadJob?.cancelAndJoin()
                listenTrackingJob?.cancelAndJoin()
                // An interrupted persistence attempt can finish while the jobs are being cancelled.
                if (tokenChangeDecision(token, manual = false) != TokenChangeDecision.ALLOW) {
                    showImportTokenPlaybackWarning()
                    return@launch
                }
                cancelNowPlayingRequest()
                nowPlayingRequestJob?.join()
                playbackCommandGeneration++
                remotePollJob?.cancel()
                pendingLocalPlayback = null
                localPlaybackReadyQueueId = null
                val before = _uiState.value
                val stoppedAtElapsedMs = SystemClock.elapsedRealtime()
                val rendererToStop = systemAudio.stop(sendRendererStop = false) ?: remoteRendererToStopOnExit(before)
                if (rendererToStop != null) {
                    val stopped = withTimeoutOrNull(5_000L) {
                        suspendCancellableCoroutine { continuation ->
                            dlna.stop(rendererToStop,
                                onComplete = { if (continuation.isActive) continuation.resume(true) },
                                onError = { if (continuation.isActive) continuation.resume(false) },
                            )
                        }
                    } == true
                    check(stopped) { "Renderer could not be stopped" }
                }
                cancelSleepTimer()
                localController?.stop()
                localController?.clearMediaItems()
                cancelLyricsLoadAndReset()
                cancelAlbumArtworkResolution()
                browseJob?.cancel()
                libraryBrowseStore.clear()
                finishEligibleListen(
                    tracker = listenBrainzPlaybackTracker,
                    preferences = before.preferences,
                    stoppedAtElapsedMs = stoppedAtElapsedMs,
                    queuedAtEpochSeconds = System.currentTimeMillis() / 1_000L,
                )?.let { record ->
                    lastFinishedListen = record
                    unpersistedListens[record.id] = record
                }
                _uiState.update { it.copy(playbackState = RemotePlaybackState.STOPPED) }
                // Once disk commit begins, complete both persistence and the UI refresh across cancellation.
                withContext(NonCancellable) {
                    val completeBackup = data.persistAndIncludeCurrentListens(
                        pendingListenRepository, unpersistedListens, pendingImportListenIds,
                    )
                    backupStorage.restore(completeBackup, includeSecrets, previousSession)
                    applyBackupSession(data.session, R.string.backup_import_success)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(dataBackup = it.dataBackup.copy(
                    phase = DataBackupPhase.PREVIEW, message = UiText.Resource(R.string.backup_import_failed),
                )) }
            } finally {
                finishDataImport()
            }
        }
    }

    private fun tokenChangeDecision(candidate: String?, manual: Boolean): TokenChangeDecision {
        val state = _uiState.value
        val savingStoppedPlayback = pendingListenRepository.stoppedPlaybackWriter.isWriting
        if (!manual && savingStoppedPlayback) return TokenChangeDecision.RESOLVE_LISTENS
        return decideTokenChange(
            currentToken = state.preferences.listenBrainzToken,
            candidate = candidate,
            reportingEnabled = state.preferences.listenBrainzEnabled,
            playbackOrSessionActive = state.playbackState != RemotePlaybackState.STOPPED ||
                listenBrainzPlaybackTracker.hasActiveSession,
            hasUnpersistedListens = savingStoppedPlayback || unpersistedListens.isNotEmpty(),
            hasPendingListens = pendingListenRepository.records.value.isNotEmpty(),
            manual = manual,
        )
    }

    private fun showImportTokenPlaybackWarning() {
        _uiState.update { it.copy(dataBackup = it.dataBackup.copy(
            phase = DataBackupPhase.PREVIEW,
            message = UiText.Resource(R.string.backup_import_stop_for_token),
        )) }
    }

    private fun applyBackupSession(session: BackupSession, message: Int) {
        dismissPlaybackVolume()
        unpersistedListens.clear()
        pendingImportListenIds.clear()
        lastFinishedListen = null
        rememberedServer = preferenceStore.lastServer()
        rememberedRenderer = preferenceStore.lastRenderer()?.let { if (it.id == LOCAL_RENDERER_ID) LOCAL_RENDERER else it }
        initialServerSelectionResolved = false
        initialRendererSelectionResolved = false
        userSelectedServer = false
        userSelectedRenderer = false
        resetRemotePlayback()
        browseNeedsConnection = false
        selectedServerLocation = null
        val preferences = preferenceStore.load()
        _uiState.update { old -> LsMusicUiState(
            selectedServerId = rememberedServer?.id,
            selectedRendererId = rememberedRenderer?.id ?: LOCAL_RENDERER_ID,
            rememberedServer = rememberedServer,
            rememberedRenderer = rememberedRenderer ?: LOCAL_RENDERER,
            browsePageKey = rememberedServer?.id?.let { BrowsePageKey(it, ROOT_OBJECT_ID) },
            albumSort = preferenceStore.albumSort(rememberedServer?.id),
            preferences = preferences,
            galleryScreenKey = old.galleryScreenKey,
            hasMultipleGalleryScreens = old.hasMultipleGalleryScreens,
            queue = session.queue,
            currentQueueIndex = session.currentQueueIndex,
            playbackOrder = session.playbackOrder,
            playbackGeneration = old.playbackGeneration + 1L,
            dataImportGeneration = old.dataImportGeneration + 1L,
            durationMs = parseTimeMs(session.queue.getOrNull(session.currentQueueIndex)?.track?.duration),
            pendingListens = pendingListenRepository.records.value,
            destination = AppDestination.SETTINGS_ABOUT,
            dataBackup = DataBackupUiState(message = UiText.Resource(message)),
        ) }
        importCandidate = null
    }

    private fun finishDataImport() {
        if (backupStorage.needsRecovery()) {
            _uiState.update { it.copy(dataBackup = it.dataBackup.copy(phase = DataBackupPhase.RECOVERY_REQUIRED)) }
            return
        }
        restoringData = false
        pendingListenRepository.resumeUploadsAfterImport()
        startListenTracking()
        startSessionSaving()
        dlna.refresh()
        val preferences = _uiState.value.preferences
        if (preferences.lyricsEnabled) refreshLyricsCacheSize()
        if (preferences.listenBrainzEnabled && preferences.listenBrainzToken.isNotBlank() &&
            pendingListenRepository.records.value.isNotEmpty()
        ) {
            ListenBrainzUploadScheduler.schedule(getApplication())
        } else {
            ListenBrainzUploadScheduler.cancel(getApplication())
        }
    }

    fun retryDataRecovery() {
        if (_uiState.value.dataBackup.phase != DataBackupPhase.RECOVERY_REQUIRED) return
        _uiState.update { it.copy(dataBackup = it.dataBackup.copy(phase = DataBackupPhase.IMPORTING)) }
        viewModelScope.launch {
            try {
                withContext(NonCancellable) {
                    val previous = backupStorage.recoverInProcess()
                    applyBackupSession(previous.session, R.string.backup_recovery_success)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(dataBackup = it.dataBackup.copy(phase = DataBackupPhase.RECOVERY_REQUIRED)) }
            } finally {
                finishDataImport()
            }
        }
    }

    internal fun syncLocalNetworkAccess(): Boolean = dlna.syncLocalNetworkAccess()

    fun refreshDevices() {
        if (exiting || restoringData) return
        dlna.refresh()
        val state = _uiState.value
        if (state.canRefreshDirectory && browseJob?.isActive != true) {
            browse(requireNotNull(state.browsePageKey), keepVisible = true, manualRefresh = true)
        } else if (state.browseLoadStatus != BrowseLoadStatus.LOADED) {
            retryCurrentBrowse()
        }
    }

    fun selectServer(id: String) {
        if (exiting || restoringData) return
        val state = _uiState.value
        val device = state.servers.firstOrNull { it.id == id } ?: return
        if (state.usesSystemAudio) {
            systemAudio.stop()
            updatePreferences { it.copy(systemAudioSourceSelected = false) }
        }
        userSelectedServer = true
        preferenceStore.saveLastServer(device)
        if (state.selectedServerId == id) {
            retryCurrentBrowse()
            return
        }
        browseJob?.cancel()
        libraryBrowseStore.clear()
        cancelAlbumArtworkResolution()
        selectedServerLocation = dlna.snapshot.value.serverLocations[id]
        _uiState.update {
            it.copy(
                selectedServerId = id,
                rememberedServer = device,
                entries = emptyList(),
                albumSort = preferenceStore.albumSort(id),
                path = listOf(BrowseLocation(ROOT_OBJECT_ID)),
                browsePageKey = BrowsePageKey(id, ROOT_OBJECT_ID),
                browseViewState = BrowseViewState(),
                browseLoadStatus = BrowseLoadStatus.LOADING,
            )
        }
        browse(BrowsePageKey(id, ROOT_OBJECT_ID))
    }

    fun selectRenderer(id: String) {
        if (exiting || restoringData) return
        val state = _uiState.value
        if (state.selectedRendererId == id) return
        val device = state.renderers.firstOrNull { it.id == id } ?: return
        systemAudio.stop()
        dismissPlaybackVolume()
        cancelFinishingSleepTimer()
        playbackCommandGeneration++
        userSelectedRenderer = true
        resetRemotePlayback()
        preferenceStore.saveLastRenderer(device)
        if (state.playbackState != RemotePlaybackState.STOPPED) stopRenderer(state.selectedRendererId)
        _uiState.update {
            it.copy(
                selectedRendererId = id,
                rememberedRenderer = device,
                playbackState = RemotePlaybackState.STOPPED,
                positionMs = 0L,
                durationMs = parseTimeMs(it.queue.getOrNull(it.currentQueueIndex)?.track?.duration),
                bufferedPositionMs = 0L,
            )
        }
    }

    fun selectSystemAudioSource() {
        val state = _uiState.value
        if (exiting || restoringData || !state.preferences.systemAudioEnabled || state.usesSystemAudio) return
        cancelFinishingSleepTimer()
        playbackCommandGeneration++
        resetRemotePlayback()
        browseJob?.cancel()
        cancelLyricsLoadAndReset()
        val preferences = state.preferences.copy(systemAudioSourceSelected = true)
        preferenceStore.save(preferences)
        _uiState.update { it.copy(
            preferences = preferences,
            playbackState = RemotePlaybackState.STOPPED,
            playbackGeneration = it.playbackGeneration + 1,
            positionMs = 0L, bufferedPositionMs = 0L,
            browseLoadStatus = if (it.isBrowsing) BrowseLoadStatus.WAITING_FOR_DEVICE else it.browseLoadStatus,
        ) }
        if (state.playbackState != RemotePlaybackState.STOPPED || pendingLocalPlayback != null) {
            stopRenderer(state.selectedRendererId)
        }
    }

    fun setSystemAudioEnabled(enabled: Boolean) {
        val state = _uiState.value
        if (exiting || restoringData || state.preferences.systemAudioEnabled == enabled) return
        if (!enabled) systemAudio.stop()
        updatePreferences { it.copy(systemAudioEnabled = enabled, systemAudioSourceSelected = false) }
        if (state.usesSystemAudio) retryCurrentBrowse()
    }

    fun setSystemAudioFormat(format: SystemAudioFormat) {
        if (_uiState.value.systemAudioCast == null) updatePreferences { it.copy(systemAudioFormat = format) }
    }

    fun setSystemAudioMutePhone(muted: Boolean) {
        updatePreferences { it.copy(systemAudioMutePhone = muted) }
        systemAudio.setPhoneMuted(muted)
    }

    fun setSystemAudioLowLatency(enabled: Boolean) {
        if (_uiState.value.systemAudioCast == null) updatePreferences { it.copy(systemAudioLowLatency = enabled) }
    }

    internal fun requestSystemAudioConsent(): String? {
        val state = _uiState.value
        if (exiting || restoringData || !state.usesSystemAudio) return null
        return state.castRenderer?.let { systemAudio.request(it.id, state.preferences.systemAudioFormat, state.preferences.systemAudioLowLatency) }
    }

    internal fun authorizeSystemAudio(id: String, grant: Intent?, permissionDenied: Boolean = false) {
        val state = _uiState.value
        if (exiting || restoringData || !state.usesSystemAudio) return
        systemAudio.authorize(id, grant, state.castRenderer, permissionDenied, state.preferences.systemAudioMutePhone)
    }

    fun stopSystemAudio() { systemAudio.stop() }

    fun open(entry: MediaEntry) {
        if (!entry.isContainer) return playNow(entry)
        val state = _uiState.value
        val serverId = state.selectedServerId ?: return
        showBrowsePage(
            key = BrowsePageKey(serverId, entry.id),
            path = state.path + BrowseLocation(
                id = entry.id,
                title = entry.title,
                artworkUri = entry.artworkUri,
                artworkCandidates = entry.artworkCandidates,
                albumArtist = entry.albumArtist.ifBlank { entry.creator }.takeIf { it.isNotBlank() },
                year = entry.year,
                pageKind = if (entry.isAlbum) LibraryPageKind.ALBUM else LibraryPageKind.RESOLVING,
            ),
        )
    }

    fun navigateTo(locationIndex: Int) {
        val state = _uiState.value
        if (locationIndex == state.path.lastIndex) return
        val location = state.path.getOrNull(locationIndex) ?: return
        val serverId = state.selectedServerId ?: return
        showBrowsePage(
            key = BrowsePageKey(serverId, location.id),
            path = state.path.take(locationIndex + 1),
        )
    }

    fun saveBrowseViewState(key: BrowsePageKey, viewState: BrowseViewState) {
        if (key.serverId.isBlank()) return
        libraryBrowseStore.storeViewState(key, viewState)
        _uiState.update {
            if (it.browsePageKey == key) it.copy(browseViewState = viewState) else it
        }
    }

    fun resolveAlbumArtwork(pageKey: BrowsePageKey, targetSizePx: Int) {
        val state = _uiState.value
        if (
            state.browsePageKey != pageKey ||
            state.browseLoadStatus != BrowseLoadStatus.LOADED ||
            state.path.lastOrNull()?.pageKind != LibraryPageKind.ALBUM
        ) {
            return
        }
        val target = targetSizePx.coerceAtLeast(1)
        val location = state.path.last()
        val tracks = state.entries.filterNot(MediaEntry::isContainer)
        val candidates = buildList {
            addAll(location.artworkCandidates)
            location.artworkUri?.let { add(ArtworkCandidate(it)) }
            tracks.forEach { addAll(it.artworkCandidatesWithFallback()) }
        }
        val identity = buildString {
            append(pageKey)
            append('|')
            append(target)
            candidates.forEach { append('|').append(it.uri).append('#').append(it.profileId) }
            tracks.forEach { append('|').append(it.resourceUri).append('#').append(it.resourceSize) }
        }
        if (identity == albumArtworkRequestIdentity &&
            (albumArtworkResolved || albumArtworkRequestRecoveryGeneration == state.artworkRecoveryGeneration)
        ) return

        albumArtworkRequestIdentity = identity
        albumArtworkRequestRecoveryGeneration = state.artworkRecoveryGeneration
        albumArtworkResolved = false
        albumArtworkJob?.cancel()
        val generation = ++albumArtworkGeneration
        val currentDisplayUri = state.albumArtwork
            ?.takeIf { it.pageKey == pageKey }
            ?.displayUri
            ?: selectThumbnailArtworkUri(location.artworkCandidates, location.artworkUri)
            ?: tracks.firstNotNullOfOrNull(MediaEntry::thumbnailArtworkUri)
        _uiState.update {
            it.copy(
                albumArtwork = AlbumArtworkUiState(
                    pageKey = pageKey,
                    targetSizePx = target,
                    displayUri = currentDisplayUri,
                ),
            )
        }
        albumArtworkJob = viewModelScope.launch {
            val resolved = try {
                withContext(Dispatchers.IO) {
                    albumArtworkRepository.resolve(
                        serverId = pageKey.serverId,
                        artworkCandidates = candidates,
                        tracks = tracks,
                        targetSizePx = target,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "Unable to resolve album artwork for ${pageKey.objectId}", error)
                null
            }
            _uiState.update { latest ->
                if (
                    !shouldApplyAlbumArtworkResult(
                        currentPageKey = latest.browsePageKey,
                        resultPageKey = pageKey,
                        currentGeneration = albumArtworkGeneration,
                        resultGeneration = generation,
                    )
                ) {
                    latest
                } else {
                    albumArtworkResolved = resolved != null
                    latest.copy(
                        albumArtwork = AlbumArtworkUiState(
                            pageKey = pageKey,
                            targetSizePx = target,
                            displayUri = resolved?.uri ?: currentDisplayUri,
                        ),
                    )
                }
            }
        }
    }

    internal suspend fun resolveAlbumThumbnailFallback(
        pageKey: BrowsePageKey,
        album: MediaEntry,
        targetSizePx: Int,
    ): String? = albumThumbnailRequests.withPermit {
        val state = _uiState.value
        if (exiting || restoringData || state.browsePageKey != pageKey ||
            state.browseLoadStatus != BrowseLoadStatus.LOADED || state.servers.none { it.id == pageKey.serverId }
        ) return@withPermit null

        val location = selectedServerLocation
        val cachedTracks = libraryBrowseStore.page(BrowsePageKey(pageKey.serverId, album.id))?.entries
        val artwork = try {
            withTimeoutOrNull(ALBUM_THUMBNAIL_FALLBACK_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    albumArtworkRepository.resolveThumbnailFallback(pageKey.serverId, album, targetSizePx) {
                        cachedTracks ?: dlna.browse(pageKey.serverId, album.id, artworkOnly = true)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val latest = _uiState.value
        artwork?.uri?.takeIf {
            !exiting && !restoringData && latest.browsePageKey == pageKey &&
                latest.dataImportGeneration == state.dataImportGeneration && selectedServerLocation == location
        }
    }

    /** Library actions use preferences; queue selection and transport controls bypass them. */
    fun playNow(track: MediaEntry) = playAll(listOf(track))

    fun playAll(tracks: List<MediaEntry>) {
        if (exiting || restoringData) return
        val state = _uiState.value
        val mode = playbackRequestMode(state.preferences, state.currentTrack != null, state.playbackState)
        val result = applyPlaybackRequest(state.queue, tracks, mode)
            ?: return showError(UiText.Resource(R.string.no_playable_tracks))
        if (result.startIndex == null) {
            appendQueueItems(result.addedItems)
            return
        }
        if (state.selectedRendererId == null) return showError(UiText.Resource(R.string.select_player_first))
        cancelFinishingSleepTimer()
        playAt(
            result.startIndex,
            playbackOrder = if (mode == PlaybackRequestMode.REPLACE_AND_PLAY) {
                state.playbackOrder.resetForQueue(null)
            } else state.playbackOrder,
            queue = result.queue,
        )
    }

    /** Randomizes only this request, independently of the now-playing shuffle mode. */
    fun shufflePlay(tracks: List<MediaEntry>) = playAll(tracks.shuffled())

    fun addToQueue(track: MediaEntry) = addAllToQueue(listOf(track))

    fun addAllToQueue(tracks: List<MediaEntry>) {
        if (exiting || restoringData) return
        val result = applyPlaybackRequest(_uiState.value.queue, tracks, PlaybackRequestMode.APPEND_ONLY)
            ?: return showError(UiText.Resource(R.string.no_tracks_to_queue))
        appendQueueItems(result.addedItems)
    }

    private fun appendQueueItems(items: List<QueueItem>) {
        _uiState.update { it.copy(queue = it.queue + items) }
        // A pending start reads the latest application queue when the controller connects.
        if (_uiState.value.selectedRendererId == LOCAL_RENDERER_ID) {
            localController?.takeIf { it.mediaItemCount > 0 }?.addMediaItems(items.map { it.toMediaItem() })
        }
        _queueAddedEvents.tryEmit(items.size)
    }

    fun playQueueItem(queueId: String) {
        if (exiting || restoringData) return
        val index = _uiState.value.queue.indexOfFirst { it.queueId == queueId }
        if (index < 0) return
        cancelFinishingSleepTimer()
        playAt(index)
    }

    fun togglePlayback() {
        if (exiting || restoringData) return
        val state = _uiState.value
        val rendererId = state.selectedRendererId ?: return showError(UiText.Resource(R.string.select_dlna_player_first))
        state.currentTrack ?: return showError(UiText.Resource(R.string.queue_is_empty))
        if (state.playbackState == RemotePlaybackState.PLAYING) cancelFinishingSleepTimer()
        if (rendererId == LOCAL_RENDERER_ID) {
            when (state.playbackState) {
                RemotePlaybackState.PLAYING -> {
                    pendingLocalPlayback = null
                    playbackCommandGeneration++
                    localController?.pause()
                    _uiState.update { it.copy(playbackState = RemotePlaybackState.PAUSED) }
                }
                RemotePlaybackState.PAUSED -> {
                    val controller = localController
                    if (controller == null || controller.currentMediaItem?.mediaId != state.currentQueueItem?.queueId) {
                        playAt(state.currentQueueIndex)
                    } else controller.play()
                }
                RemotePlaybackState.STOPPED -> playAt(state.currentQueueIndex)
            }
            return
        }
        when (state.playbackState) {
            RemotePlaybackState.PLAYING -> setRemotePlaying(rendererId, play = false)
            RemotePlaybackState.PAUSED -> setRemotePlaying(rendererId, play = true)
            RemotePlaybackState.STOPPED -> playAt(state.currentQueueIndex)
        }
    }

    fun next() {
        cancelFinishingSleepTimer()
        advanceToNext(automatic = false)
    }

    fun previous() {
        cancelFinishingSleepTimer()
        playAt(_uiState.value.currentQueueIndex - 1)
    }

    private fun advanceToNext(automatic: Boolean) {
        if (exiting || restoringData) return
        val state = _uiState.value
        val selection = selectNextTrack(
            queue = state.queue,
            currentIndex = state.currentQueueIndex,
            order = state.playbackOrder,
            automatic = automatic,
        )
        if (selection == null) {
            if (automatic) finishPlayback()
            return
        }
        if (automatic && selection.index == state.currentQueueIndex) {
            _uiState.update {
                it.copy(
                    playbackOrder = selection.order,
                    playbackGeneration = it.playbackGeneration + 1L,
                    playbackState = RemotePlaybackState.PLAYING,
                    awaitingPlayback = state.selectedRendererId != LOCAL_RENDERER_ID || localController?.isPlaying != true,
                    positionMs = 0L,
                    bufferedPositionMs = 0L,
                )
            }
            if (state.selectedRendererId != LOCAL_RENDERER_ID) {
                state.selectedRendererId?.let { playOnRenderer(it, state.queue[selection.index].track) }
            }
            return
        }
        playAt(selection.index, selection.order)
    }

    private fun handleAutomaticTrackEnd() {
        val before = _uiState.value
        before.sleepTimer.token?.let { applySleepTimerDeadline(it) }
        val state = _uiState.value
        if (state.sleepTimer.phase == SleepTimerPhase.APPLYING) return
        if (state.sleepTimer.shouldStopAfterTrack(state.currentQueueItem?.queueId, state.playbackGeneration)) {
            finishSleepTrack()
            return
        }
        // The deadline can synchronously pause a local player and consume the timer.
        if (state.playbackState != RemotePlaybackState.PLAYING) return
        advanceToNext(automatic = true)
    }

    private fun finishPlayback() {
        val state = _uiState.value
        if (state.selectedRendererId == LOCAL_RENDERER_ID) {
            localController?.stop()
        }
        _uiState.update {
            it.copy(
                playbackState = RemotePlaybackState.STOPPED,
                positionMs = it.durationMs,
                bufferedPositionMs = 0L,
            )
        }
    }

    private fun playAt(index: Int, playbackOrder: PlaybackOrder? = null, queue: List<QueueItem>? = null) {
        if (exiting || restoringData) return
        val state = _uiState.value
        val targetQueue = queue ?: state.queue
        val item = targetQueue.getOrNull(index) ?: return
        val track = item.track
        val rendererId = state.selectedRendererId ?: return showError(UiText.Resource(R.string.select_player_first))
        if (state.usesSystemAudio) {
            // SetAVTransportURI replaces the stream on this same renderer, with its usual 701 recovery.
            systemAudio.stop(sendRendererStop = false)
            updatePreferences { it.copy(systemAudioSourceSelected = false) }
            retryCurrentBrowse()
        }
        _uiState.update {
            it.copy(
                queue = targetQueue,
                currentQueueIndex = index,
                playbackOrder = (playbackOrder ?: it.playbackOrder).markPlayed(item.queueId),
                playbackGeneration = it.playbackGeneration + 1L,
                playbackState = RemotePlaybackState.PLAYING,
                awaitingPlayback = true,
                positionMs = 0L,
                durationMs = parseTimeMs(track.duration),
                bufferedPositionMs = 0L,
            )
        }
        playOnRenderer(rendererId, track)
    }

    fun removeFromQueue(index: Int) {
        if (exiting || restoringData) return
        val state = _uiState.value
        val removal = removeQueueOccurrence(state.queue, state.currentQueueIndex, index) ?: return
        val removedId = state.queue[index].queueId
        val continuePlaying = removal.removedCurrent && removal.currentIndex >= 0 &&
            state.playbackState == RemotePlaybackState.PLAYING
        if (removal.removedCurrent) {
            cancelFinishingSleepTimer()
            pendingLocalPlayback = null
            if (!continuePlaying && !state.usesSystemAudio) stopRenderer(state.selectedRendererId)
        }
        _uiState.update { it.copy(
            queue = removal.queue,
            currentQueueIndex = removal.currentIndex,
            playbackOrder = it.playbackOrder.copy(
                shuffledQueueIds = it.playbackOrder.shuffledQueueIds.intersect(removal.queue.mapTo(mutableSetOf()) { item -> item.queueId }),
            ),
            playbackState = if (removal.removedCurrent || removal.queue.isEmpty()) RemotePlaybackState.STOPPED else it.playbackState,
            positionMs = if (removal.removedCurrent) 0L else it.positionMs,
            durationMs = if (removal.removedCurrent) parseTimeMs(removal.queue.getOrNull(removal.currentIndex)?.track?.duration) else it.durationMs,
            bufferedPositionMs = if (removal.removedCurrent) 0L else it.bufferedPositionMs,
        ) }
        if (continuePlaying) {
            playAt(removal.currentIndex)
        } else if (!removal.removedCurrent && state.selectedRendererId == LOCAL_RENDERER_ID) {
            // The controller's ordering can differ after a drag. Remove the exact occurrence.
            localController?.let { controller ->
                (0 until controller.mediaItemCount).firstOrNull { controller.getMediaItemAt(it).mediaId == removedId }
                    ?.let(controller::removeMediaItem)
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (exiting || restoringData) return
        _uiState.update { state ->
            if (fromIndex !in state.queue.indices || toIndex !in state.queue.indices || fromIndex == toIndex) {
                return@update state
            }
            state.copy(
                queue = moveListItem(state.queue, fromIndex, toIndex),
                currentQueueIndex = indexAfterListItemMove(
                    trackedIndex = state.currentQueueIndex,
                    fromIndex = fromIndex,
                    toIndex = toIndex,
                ),
            )
        }
        // Playback advancement is driven by this queue. Do not reorder the active Media3 timeline:
        // some controller/service startup states can interpret its first move as a transition.
        // The full Media3 queue is rebuilt from this order whenever a track is played.
    }

    fun clearQueue() {
        if (exiting || restoringData) return
        cancelFinishingSleepTimer()
        if (!_uiState.value.usesSystemAudio) stopRenderer(_uiState.value.selectedRendererId)
        _uiState.update {
            it.copy(
                queue = emptyList(),
                currentQueueIndex = -1,
                playbackOrder = it.playbackOrder.resetForQueue(null),
                playbackState = RemotePlaybackState.STOPPED,
                positionMs = 0L,
                durationMs = 0L,
                bufferedPositionMs = 0L,
            )
        }
    }

    fun seekTo(positionMs: Long) {
        if (exiting || restoringData || _uiState.value.usesSystemAudio) return
        val state = _uiState.value
        val target = positionMs.coerceIn(0L, state.durationMs.coerceAtLeast(0L))
        _uiState.update { it.copy(positionMs = target, seekGeneration = it.seekGeneration + 1L) }
        when (val rendererId = state.selectedRendererId) {
            null -> Unit
            LOCAL_RENDERER_ID -> localController?.seekTo(target)
            else -> {
                val identity = playbackCommandIdentity()
                remotePollJob?.cancel()
                remotePlaybackMonitor.seek()
                dlna.seek(
                    rendererId,
                    formatDlnaTime(target),
                    onError = ::showError,
                    isCurrent = { !exiting && !restoringData && playbackCommandIdentity() == identity },
                )
            }
        }
    }

    fun setDestination(destination: AppDestination) {
        if (!exiting && !restoringData) _uiState.update { it.withDestination(destination) }
    }

    fun openNowPlayingFromMiniPlayer() {
        if (!exiting && !restoringData) _uiState.update { it.openNowPlayingFromMiniPlayer() }
    }

    fun loadLyrics(forceRefresh: Boolean = false) {
        if (exiting || restoringData) return
        val state = _uiState.value
        if (!state.preferences.lyricsEnabled) return
        val track = state.currentTrack ?: return
        val generation = state.playbackGeneration
        if (
            !forceRefresh &&
            state.lyricsPlaybackGeneration == generation &&
            state.lyricsTrackId == track.id &&
            state.lyricsLoadState !is LyricsLoadState.Idle
        ) return

        lyricsJob?.cancel()
        _uiState.update {
            it.copy(
                lyricsLoadState = LyricsLoadState.Loading,
                lyricsPlaybackGeneration = generation,
                lyricsTrackId = track.id,
            )
        }
        val query = LyricsQuery(
            title = track.title,
            artist = track.creator,
            album = track.album,
            durationMs = state.durationMs.takeIf { it > 0L } ?: parseTimeMs(track.duration),
        )
        val trackId = track.id
        val order = state.preferences.lyricsProviderOrder
        lyricsJob = viewModelScope.launch {
            val result = lyricsRepository.load(query, order, forceRefresh)
            _uiState.update { current ->
                if (
                    current.playbackGeneration != generation ||
                    current.currentTrack?.id != trackId ||
                    !current.preferences.lyricsEnabled
                ) {
                    current
                } else {
                    current.copy(
                        lyricsLoadState = when (result) {
                            is LyricsRepositoryResult.Found -> LyricsLoadState.Loaded(result.document)
                            LyricsRepositoryResult.NotFound -> LyricsLoadState.NotFound
                            is LyricsRepositoryResult.Failure -> LyricsLoadState.Error(result.message)
                        },
                        lyricsPlaybackGeneration = generation,
                        lyricsTrackId = trackId,
                    )
                }
            }
            _uiState.update { it.copy(lyricsCacheBytes = lyricsRepository.cacheSizeBytes()) }
        }
    }

    fun retryLyrics() = loadLyrics(forceRefresh = true)

    fun setLyricsEnabled(enabled: Boolean) {
        if (_uiState.value.preferences.lyricsEnabled == enabled) return
        if (!enabled) cancelLyricsLoadAndReset()
        updatePreferences { it.copy(lyricsEnabled = enabled) }
        if (enabled) refreshLyricsCacheSize()
    }

    fun setLyricsProviderOrder(order: List<LyricsProviderId>) {
        val normalized = normalizedProviderOrder(order)
        if (normalized == _uiState.value.preferences.lyricsProviderOrder) return
        updatePreferences { it.copy(lyricsProviderOrder = normalized) }
        cancelLyricsLoadAndReset()
    }

    fun setLyricsTranslationMode(mode: LyricsTranslationMode) = updatePreferences {
        it.copy(lyricsTranslationMode = mode)
    }

    fun setLyricsSourceVisible(visible: Boolean) = updatePreferences {
        it.copy(lyricsSourceVisible = visible)
    }

    fun setLyricsEffectsEnabled(enabled: Boolean) = updatePreferences {
        it.copy(lyricsEffectsEnabled = enabled)
    }

    fun setLyricsFontSizeSp(size: Int) = updatePreferences {
        it.copy(lyricsFontSizeSp = normalizedLyricsFontSizeSp(size))
    }

    fun clearLyricsCache() {
        if (_uiState.value.isClearingLyricsCache) return
        cancelLyricsLoadAndReset()
        _uiState.update { it.copy(isClearingLyricsCache = true) }
        viewModelScope.launch {
            val failure = runCatching { lyricsRepository.clearCache() }.exceptionOrNull()
            val size = runCatching { lyricsRepository.cacheSizeBytes() }
                .getOrDefault(_uiState.value.lyricsCacheBytes)
            _uiState.update {
                it.copy(
                    lyricsCacheBytes = size,
                    isClearingLyricsCache = false,
                )
            }
            if (failure != null) showError(UiText.Resource(R.string.lyrics_cache_clear_failed))
        }
    }

    private fun cancelLyricsLoadAndReset() {
        lyricsJob?.cancel()
        lyricsJob = null
        _uiState.update {
            it.copy(
                lyricsLoadState = LyricsLoadState.Idle,
                lyricsPlaybackGeneration = null,
                lyricsTrackId = null,
            )
        }
    }

    private fun refreshLyricsCacheSize() {
        viewModelScope.launch {
            val size = runCatching { lyricsRepository.cacheSizeBytes() }.getOrNull() ?: return@launch
            _uiState.update { it.copy(lyricsCacheBytes = size) }
        }
    }

    fun cycleRepeatMode() = _uiState.update { state ->
        state.copy(
            playbackOrder = state.playbackOrder.copy(
                repeatMode = when (state.playbackOrder.repeatMode) {
                    RepeatMode.NONE -> RepeatMode.ONE
                    RepeatMode.ONE -> RepeatMode.ALL
                    RepeatMode.ALL -> RepeatMode.NONE
                },
            ),
        )
    }

    fun toggleShuffle() = _uiState.update { state ->
        state.copy(playbackOrder = state.playbackOrder.toggleShuffle(state.currentQueueItem?.queueId))
    }

    fun setAlbumSort(sort: AlbumSort) {
        val serverId = _uiState.value.selectedServerId ?: return
        preferenceStore.saveAlbumSort(serverId, sort)
        _uiState.update { state ->
            if (state.selectedServerId == serverId) state.copy(albumSort = sort) else state
        }
    }

    fun setGalleryScreen(screenKey: String, hasMultipleScreens: Boolean) {
        _uiState.update { it.copy(galleryScreenKey = screenKey, hasMultipleGalleryScreens = hasMultipleScreens) }
    }

    fun setGallerySize(size: GallerySize) {
        val screenKey = _uiState.value.galleryScreenKey ?: return
        updatePreferences { it.withGallerySizeForScreen(screenKey, size) }
    }

    fun setEnqueueWhilePlaying(enabled: Boolean) = updatePreferences { it.copy(enqueueWhilePlaying = enabled) }

    fun setMiniPlayerEnabled(enabled: Boolean) = updatePreferences { it.copy(miniPlayerEnabled = enabled) }

    fun setClearQueueOnPlay(enabled: Boolean) = updatePreferences { it.copy(clearQueueOnPlay = enabled) }

    fun setVolumeControlEnabled(enabled: Boolean) {
        updatePreferences { it.copy(volumeControlEnabled = enabled) }
        if (!enabled) dismissPlaybackVolume()
    }

    internal fun adjustRemotePlaybackVolume(direction: VolumeDirection): Boolean {
        val state = _uiState.value
        if (!state.preferences.volumeControlEnabled || restoringData || exiting) return false
        val rendererId = state.selectedRendererId ?: return false
        if (rendererId == LOCAL_RENDERER_ID) return false

        val adjustment = remoteVolumeAdjustment ?: startRemoteVolumeAdjustment(state, rendererId)
        adjustment.adjust(direction)
        return true
    }

    private fun startRemoteVolumeAdjustment(state: LsMusicUiState, rendererId: String): RemoteVolumeAdjustment {
        val renderer = state.renderers.firstOrNull { it.id == rendererId }
            ?: state.rememberedRenderer?.takeIf { it.id == rendererId }
        val player = renderer?.name?.takeIf(String::isNotBlank)?.let { UiText.Raw(it) }
        volumeFeedbackTimeoutJob?.cancel()
        if (_playbackVolumeFeedback.value?.level == null) _playbackVolumeFeedback.value = PlaybackVolumeFeedback(player)
        return RemoteVolumeAdjustment(
            scope = viewModelScope,
            readVolume = { dlna.readRendererVolume(rendererId) },
            writeVolume = { dlna.setRendererVolume(rendererId, it) },
            onTargetChanged = { level ->
                _playbackVolumeFeedback.value = PlaybackVolumeFeedback(player, level = level)
            },
            onFinished = { result ->
                remoteVolumeAdjustment = null
                showPlaybackVolume(result.fold(
                    onSuccess = { level -> PlaybackVolumeFeedback(player, level = level) },
                    onFailure = { failure ->
                        val error = (failure as? DlnaRequestException)?.error
                            ?: UiText.Resource(R.string.playback_volume_unavailable)
                        PlaybackVolumeFeedback(player, error = error)
                    },
                ))
            },
        ).also { remoteVolumeAdjustment = it }
    }

    private fun showPlaybackVolume(feedback: PlaybackVolumeFeedback) {
        _playbackVolumeFeedback.value = feedback
        volumeFeedbackTimeoutJob?.cancel()
        volumeFeedbackTimeoutJob = viewModelScope.launch {
            val timeout = accessibilityManager.getRecommendedTimeoutMillis(
                VOLUME_FEEDBACK_TIMEOUT_MS,
                AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
            )
            delay(timeout.toLong())
            _playbackVolumeFeedback.value = null
        }
    }

    internal fun dismissPlaybackVolume() {
        remoteVolumeAdjustment?.cancel()
        remoteVolumeAdjustment = null
        volumeFeedbackTimeoutJob?.cancel()
        _playbackVolumeFeedback.value = null
    }

    fun requestSleepTimer(minutes: Int, finishCurrentTrack: Boolean) {
        if (exiting || minutes !in 1..180) return
        val request = SleepTimerRequest(minutes, finishCurrentTrack)
        updatePreferences { it.copy(sleepTimerMinutes = minutes, sleepTimerFinishTrack = finishCurrentTrack) }
        if (sleepTimerScheduler.canSchedule()) {
            startSleepTimer(request)
        } else {
            cancelSleepTimer()
            _uiState.update { it.copy(sleepTimerPermissionRequest = request) }
        }
    }

    fun onSleepTimerPermissionResult() {
        val request = _uiState.value.sleepTimerPermissionRequest ?: return
        _uiState.update { it.copy(sleepTimerPermissionRequest = null) }
        if (sleepTimerScheduler.canSchedule()) startSleepTimer(request)
        else showError(UiText.Resource(R.string.sleep_timer_permission_denied))
    }

    fun dismissSleepTimerPermission() {
        _uiState.update { it.copy(sleepTimerPermissionRequest = null) }
    }

    private fun startSleepTimer(request: SleepTimerRequest) {
        cancelSleepTimer()
        val token = UUID.randomUUID().toString()
        val deadline = SystemClock.elapsedRealtime() + request.minutes * 60_000L
        _uiState.update {
            it.copy(sleepTimer = SleepTimerState(
                phase = SleepTimerPhase.COUNTING_DOWN,
                token = token,
                deadlineElapsedMs = deadline,
                finishCurrentTrack = request.finishCurrentTrack,
            ))
        }
        try {
            sleepTimerScheduler.schedule(token, deadline) { complete ->
                applySleepTimerDeadline(token, complete)
            }
            // Also check while the app is awake; the alarm supplies wakeup during device sleep.
            sleepTimerDeadlineJob = viewModelScope.launch {
                while (SystemClock.elapsedRealtime() < deadline) {
                    delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1L))
                }
                applySleepTimerDeadline(token)
            }
        } catch (_: RuntimeException) {
            cancelSleepTimer()
            showError(UiText.Resource(R.string.sleep_timer_permission_denied))
        }
    }

    fun cancelSleepTimer() {
        sleepTimerScheduler.cancel()
        sleepTimerDeadlineJob?.cancel()
        sleepTimerDeadlineJob = null
        sleepTimerActionJob?.cancel()
        sleepTimerActionJob = null
        sleepTimerAlarmCompletion?.invoke()
        sleepTimerAlarmCompletion = null
        if (_uiState.value.sleepTimer.phase == SleepTimerPhase.APPLYING) playbackCommandGeneration++
        setLocalSleepBoundary(null)
        _uiState.update { it.copy(sleepTimer = SleepTimerState(), sleepTimerPermissionRequest = null) }
    }

    private fun cancelFinishingSleepTimer() {
        if (_uiState.value.sleepTimer.phase in setOf(SleepTimerPhase.FINISHING_TRACK, SleepTimerPhase.APPLYING)) {
            cancelSleepTimer()
        }
    }

    private fun applySleepTimerDeadline(token: String, complete: () -> Unit = {}) {
        val state = _uiState.value
        val action = sleepTimerDeadlineAction(
            state.sleepTimer, token, SystemClock.elapsedRealtime(), state.currentQueueItem?.queueId, state.playbackState,
        )
        if (exiting || action == SleepTimerDeadlineAction.NONE) {
            complete()
            return
        }
        sleepTimerScheduler.cancel()
        sleepTimerDeadlineJob?.cancel()
        // Expiry must also invalidate a controller startup or a renderer's delayed Play.
        val playbackWasPending = pendingLocalPlayback != null ||
            (state.selectedRendererId != LOCAL_RENDERER_ID && !remotePlaybackMonitor.observedPlaying)
        pendingLocalPlayback = null
        playbackCommandGeneration++
        when (action) {
            SleepTimerDeadlineAction.COMPLETE -> {
                if (state.usesSystemAudio) systemAudio.stop()
                cancelSleepTimer()
                complete()
            }
            SleepTimerDeadlineAction.FINISH_TRACK -> {
                if (playbackWasPending) {
                    pauseForSleepTimer(token, complete)
                    return
                }
                val timer = state.sleepTimer.copy(
                    phase = SleepTimerPhase.FINISHING_TRACK,
                    queueId = state.currentQueueItem?.queueId,
                    playbackGeneration = state.playbackGeneration,
                )
                _uiState.update { it.copy(sleepTimer = timer) }
                if (state.selectedRendererId == LOCAL_RENDERER_ID) setLocalSleepBoundary(timer)
                complete()
            }
            SleepTimerDeadlineAction.PAUSE -> pauseForSleepTimer(token, complete)
            SleepTimerDeadlineAction.NONE -> complete()
        }
    }

    private fun setLocalSleepBoundary(timer: SleepTimerState?) {
        val controller = localController ?: return
        val args = Bundle().apply {
            putString(LocalPlaybackService.EXTRA_TIMER_TOKEN, timer?.token)
            putString(LocalPlaybackService.EXTRA_QUEUE_ID, timer?.queueId)
        }
        val result = controller.sendCustomCommand(SessionCommand(LocalPlaybackService.COMMAND_SLEEP_BOUNDARY, Bundle.EMPTY), args)
        if (timer == null) return
        result.addListener({
            if (_uiState.value.sleepTimer.token != timer.token) return@addListener
            if (runCatching { result.get().resultCode }.getOrNull() != SessionResult.RESULT_SUCCESS) {
                // If the service cannot arm a boundary, pause now instead of running indefinitely.
                pauseForSleepTimer(requireNotNull(timer.token)) {}
            }
        }, ContextCompat.getMainExecutor(getApplication()))
    }

    private fun pauseForSleepTimer(token: String, complete: () -> Unit) {
        val state = _uiState.value
        if (state.sleepTimer.token != token) {
            complete()
            return
        }
        val rendererId = state.selectedRendererId ?: run {
            cancelSleepTimer()
            complete()
            return
        }
        pendingLocalPlayback = null
        playbackCommandGeneration++
        val command = playbackCommandGeneration
        val isCurrent = {
            !exiting && !restoringData && playbackCommandGeneration == command && _uiState.value.sleepTimer.token == token &&
                _uiState.value.selectedRendererId == rendererId &&
                _uiState.value.currentQueueItem?.queueId == state.currentQueueItem?.queueId &&
                _uiState.value.playbackGeneration == state.playbackGeneration
        }
        setLocalSleepBoundary(null)
        _uiState.update { it.copy(sleepTimer = it.sleepTimer.copy(phase = SleepTimerPhase.APPLYING)) }
        sleepTimerAlarmCompletion = complete
        if (rendererId == LOCAL_RENDERER_ID) {
            localController?.pause()
            _uiState.update { it.copy(playbackState = RemotePlaybackState.PAUSED) }
            cancelSleepTimer()
            return
        }
        val success: (Boolean) -> Unit = { stopped ->
            viewModelScope.launch {
                if (isCurrent()) {
                    _uiState.update { it.copy(
                        playbackState = if (stopped) RemotePlaybackState.STOPPED else RemotePlaybackState.PAUSED,
                        positionMs = if (stopped) 0L else it.positionMs,
                    ) }
                    cancelSleepTimer()
                    if (stopped) showError(UiText.Resource(R.string.sleep_timer_stopped_fallback))
                }
            }
        }
        val failure: (UiText) -> Unit = { error ->
            viewModelScope.launch { if (isCurrent()) failSleepTimer(error) }
        }
        sleepTimerActionJob = viewModelScope.launch {
            delay(15_000L)
            if (isCurrent()) failSleepTimer(UiText.Resource(R.string.sleep_timer_device_timeout))
        }
        dlna.pause(rendererId, onComplete = { success(false) }, isCurrent = isCurrent, onError = { error ->
            if (isPauseRejected(error)) {
                dlna.stop(rendererId, onComplete = { success(true) }, onError = failure, isCurrent = isCurrent)
            } else failure(error)
        })
    }

    private fun failSleepTimer(error: UiText) {
        val message = UiText.Resource(R.string.sleep_timer_failed, listOf(error))
        val token = _uiState.value.sleepTimer.token
        cancelSleepTimer()
        _uiState.update { it.copy(sleepTimer = SleepTimerState(phase = SleepTimerPhase.FAILED, token = token, error = message)) }
        showError(message)
    }

    private fun finishSleepTrack() {
        val state = _uiState.value
        if (!state.sleepTimer.shouldStopAfterTrack(state.currentQueueItem?.queueId, state.playbackGeneration)) return
        cancelSleepTimer()
        pendingLocalPlayback = null
        playbackCommandGeneration++
        if (state.selectedRendererId == LOCAL_RENDERER_ID) {
            localController?.stop()
            localController?.seekTo(0L)
        }
        _uiState.update { it.copy(playbackState = RemotePlaybackState.STOPPED, positionMs = 0L, bufferedPositionMs = 0L) }
    }

    fun setDefaultGridLayout(enabled: Boolean) = updatePreferences { it.copy(useGridByDefault = enabled) }

    fun setThemeMode(mode: ThemeMode) = updatePreferences { it.copy(themeMode = mode) }

    fun setDynamicColor(enabled: Boolean) = updatePreferences { it.copy(useDynamicColor = enabled) }

    fun setPresetPalette(palette: PresetPalette) = updatePreferences { it.copy(presetPalette = palette) }

    fun setListenBrainzEnabled(enabled: Boolean) {
        if (exiting || restoringData) return
        if (!enabled) {
            listenBrainzPlaybackTracker.discardSession()
            cancelNowPlayingRequest()
        }
        updatePreferences { it.copy(listenBrainzEnabled = enabled) }
        if (enabled && pendingListenRepository.records.value.isNotEmpty()) {
            ListenBrainzUploadScheduler.schedule(getApplication())
            startPendingListenUpload(showFeedback = false)
        } else if (!enabled) {
            pendingListenUploadJob?.cancel()
            ListenBrainzUploadScheduler.cancel(getApplication())
        }
    }

    fun validateAndSaveListenBrainzToken(token: String) {
        if (exiting || restoringData || _uiState.value.dataBackup.phase != DataBackupPhase.IDLE) return
        listenBrainzTokenValidationJob?.cancel()
        val normalized = token.trim()
        if (normalized.isEmpty()) {
            listenBrainzPlaybackTracker.discardSession()
            updatePreferences { it.copy(listenBrainzToken = "") }
            cancelNowPlayingRequest()
            pendingListenUploadJob?.cancel()
            ListenBrainzUploadScheduler.cancel(getApplication())
            _uiState.update {
                it.copy(listenBrainzTokenValidation = ListenBrainzTokenValidationUiState())
            }
            return
        }

        val hadSavedToken = _uiState.value.preferences.listenBrainzToken.isNotBlank()
        _uiState.update {
            it.copy(
                listenBrainzTokenValidation = ListenBrainzTokenValidationUiState(
                    status = ListenBrainzTokenValidationStatus.CHECKING,
                    message = UiText.Resource(R.string.listenbrainz_validating),
                    checkedToken = normalized,
                ),
            )
        }
        listenBrainzTokenValidationJob = viewModelScope.launch {
            runCatching { listenBrainzClient.validateToken(normalized) }
                .onSuccess { result ->
                    if (result.valid) {
                        val message = result.userName?.let { userName ->
                            UiText.Resource(R.string.listenbrainz_validation_success_account, listOf(userName))
                        } ?: UiText.Resource(R.string.listenbrainz_validation_success)
                        saveValidatedToken(
                            ListenBrainzTokenValidationUiState(
                                status = ListenBrainzTokenValidationStatus.VALID,
                                message = message,
                                checkedToken = normalized,
                            ),
                        )
                    } else {
                        _uiState.update {
                            it.copy(
                                listenBrainzTokenValidation = ListenBrainzTokenValidationUiState(
                                    status = ListenBrainzTokenValidationStatus.INVALID,
                                    message = UiText.Resource(
                                        if (hadSavedToken) R.string.listenbrainz_token_invalid_saved
                                        else R.string.listenbrainz_token_invalid_unsaved,
                                    ),
                                    checkedToken = normalized,
                                ),
                            )
                        }
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(
                            listenBrainzTokenValidation = ListenBrainzTokenValidationUiState(
                                status = ListenBrainzTokenValidationStatus.ERROR,
                                message = describeListenBrainzValidationFailure(error).toUiText(hadSavedToken),
                                checkedToken = normalized,
                            ),
                        )
                    }
                }
        }
    }

    fun resolvePendingListensAccount(validation: ListenBrainzTokenValidationUiState, confirmed: Boolean) {
        if (!validation.confirmPendingListens || _uiState.value.listenBrainzTokenValidation !== validation) return
        if (confirmed) {
            saveValidatedToken(validation)
        } else {
            _uiState.update { it.copy(listenBrainzTokenValidation = ListenBrainzTokenValidationUiState()) }
        }
    }

    private fun saveValidatedToken(validation: ListenBrainzTokenValidationUiState) {
        if (exiting || restoringData || _uiState.value.dataBackup.phase == DataBackupPhase.PREVIEW) return
        val token = requireNotNull(validation.checkedToken)
        // Recheck after validation and confirmation. A listen may have finished while waiting.
        val decision = tokenChangeDecision(token, manual = true)
        if (decision == TokenChangeDecision.RESOLVE_LISTENS) {
            _uiState.update {
                it.copy(listenBrainzTokenValidation = ListenBrainzTokenValidationUiState(
                    status = ListenBrainzTokenValidationStatus.ERROR,
                    message = UiText.Resource(R.string.listenbrainz_change_account_blocked),
                    checkedToken = token,
                ))
            }
            return
        }
        if (decision == TokenChangeDecision.CONFIRM_ACCOUNT && !validation.confirmPendingListens) {
            // After clearing a token or restoring a token-free backup, ownership cannot be inferred.
            _uiState.update { it.copy(listenBrainzTokenValidation = validation.copy(confirmPendingListens = true)) }
            return
        }
        cancelNowPlayingRequest()
        pendingListenUploadJob?.cancel()
        ListenBrainzUploadScheduler.cancel(getApplication())
        updatePreferences { it.copy(listenBrainzToken = token) }
        if (_uiState.value.preferences.listenBrainzEnabled && pendingListenRepository.records.value.isNotEmpty()) {
            ListenBrainzUploadScheduler.schedule(getApplication())
            startPendingListenUpload(showFeedback = false)
        }
        _uiState.update { it.copy(listenBrainzTokenValidation = validation.copy(confirmPendingListens = false)) }
    }

    fun setListenBrainzMinimumSeconds(seconds: Int) = updatePreferences {
        it.copy(listenBrainzMinimumSeconds = seconds.coerceIn(30, 600))
    }

    fun setListenBrainzMinimumPercent(percent: Int) = updatePreferences {
        it.copy(listenBrainzMinimumPercent = percent.coerceIn(10, 100))
    }

    fun retryPendingListens(ids: Set<String>? = null) = startPendingListenUpload(ids, showFeedback = true)

    private fun startPendingListenUpload(ids: Set<String>? = null, showFeedback: Boolean) {
        if (exiting || restoringData) return
        val preferences = _uiState.value.preferences
        if (!preferences.listenBrainzEnabled) {
            if (showFeedback) showError(UiText.Resource(R.string.pending_upload_requires_enabled))
            return
        }
        if (preferences.listenBrainzToken.isBlank()) {
            if (showFeedback) showError(UiText.Resource(R.string.pending_upload_requires_token))
            return
        }
        if (pendingListenUploadJob?.isActive == true) return
        pendingListenUploadJob = viewModelScope.launch {
            val result = try {
                pendingListenRepository.upload(
                    token = preferences.listenBrainzToken,
                    ids = ids,
                    client = listenBrainzClient,
                    metadataReader = embeddedAudioMetadataReader,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Log.e(TAG, "Unable to upload pending ListenBrainz listens", error)
                if (pendingListenRepository.records.value.isNotEmpty()) {
                    ListenBrainzUploadScheduler.schedule(getApplication())
                }
                if (showFeedback) {
                    showError(UiText.Resource(
                        R.string.pending_upload_failed,
                        listOf(error.localizedMessage ?: getApplication<Application>().getString(R.string.unknown_network_or_service_error)),
                    ))
                }
                return@launch
            }
            when {
                result.errorMessage != null -> {
                    ListenBrainzUploadScheduler.schedule(getApplication())
                    if (showFeedback) {
                        val message = if (result.errorMessage == "missing_token") {
                            UiText.Resource(R.string.pending_upload_requires_token)
                        } else {
                            UiText.Resource(R.string.pending_upload_remaining, listOf(result.errorMessage))
                        }
                        showError(message)
                    }
                }
                showFeedback && result.uploadedCount > 0 ->
                    showError(UiText.Plural(R.plurals.pending_upload_success, result.uploadedCount, listOf(result.uploadedCount)))
            }
            if (result.remainingCount > 0) {
                ListenBrainzUploadScheduler.schedule(getApplication())
            } else {
                ListenBrainzUploadScheduler.cancel(getApplication())
            }
        }
    }

    fun removePendingListen(id: String) {
        if (_uiState.value.isPendingListensUploading) return
        viewModelScope.launch {
            runCatching { pendingListenRepository.remove(id) }
                .onFailure {
                    showError(UiText.Resource(
                        R.string.pending_remove_failed,
                        listOf(it.localizedMessage ?: getApplication<Application>().getString(R.string.unknown_network_or_service_error)),
                    ))
                }
            if (pendingListenRepository.records.value.isEmpty()) {
                ListenBrainzUploadScheduler.cancel(getApplication())
            }
        }
    }

    fun clearPendingListens() {
        if (_uiState.value.isPendingListensUploading) return
        viewModelScope.launch {
            runCatching { pendingListenRepository.clear() }
                .onFailure {
                    showError(UiText.Resource(
                        R.string.pending_clear_failed,
                        listOf(it.localizedMessage ?: getApplication<Application>().getString(R.string.unknown_network_or_service_error)),
                    ))
                }
            if (pendingListenRepository.records.value.isEmpty()) {
                ListenBrainzUploadScheduler.cancel(getApplication())
            }
        }
    }

    fun consumeError() = _uiState.update { it.copy(error = null) }

    private fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        if (exiting || restoringData) return
        val updated = transform(_uiState.value.preferences)
        preferenceStore.save(updated)
        _uiState.update { it.copy(preferences = updated) }
    }

    private fun showBrowsePage(key: BrowsePageKey, path: List<BrowseLocation>) {
        browseJob?.cancel()
        browseNeedsConnection = false
        cancelAlbumArtworkResolution()
        val cachedPage = libraryBrowseStore.page(key)
        val cachedEntries = cachedPage?.entries
        val resolvedPath = path.withResolvedLastLocation(cachedEntries)
        _uiState.update {
            it.copy(
                path = resolvedPath,
                browsePageKey = key,
                browseViewState = cachedPage?.viewState ?: BrowseViewState(),
                entries = cachedEntries.orEmpty(),
                browseLoadStatus = if (cachedEntries == null) {
                    BrowseLoadStatus.LOADING
                } else {
                    BrowseLoadStatus.LOADED
                },
            )
        }
        trimBrowseCache(resolvedPath, key.serverId)
        if (cachedEntries == null) browse(key)
    }

    private fun List<BrowseLocation>.withResolvedLastLocation(
        entries: List<MediaEntry>?,
    ): List<BrowseLocation> {
        val location = lastOrNull() ?: return this
        val pageKind = resolveLibraryPageKind(location.pageKind, entries)
        return if (pageKind == location.pageKind) this else dropLast(1) + location.copy(pageKind = pageKind)
    }

    private fun trimBrowseCache(path: List<BrowseLocation>, serverId: String) {
        libraryBrowseStore.trim(path.mapTo(mutableSetOf()) { BrowsePageKey(serverId, it.id) })
    }

    private fun retryCurrentBrowse() {
        val state = _uiState.value
        if (state.usesSystemAudio) return
        if (state.browseLoadStatus == BrowseLoadStatus.WAITING_FOR_DEVICE && state.servers.any { it.id == state.selectedServerId }) {
            state.browsePageKey?.let { browse(it) }
            return
        }
        if (state.browseLoadStatus == BrowseLoadStatus.FAILED || browseNeedsConnection) {
            state.browsePageKey?.let { browse(it, keepVisible = state.browseLoadStatus == BrowseLoadStatus.LOADED) }
        }
    }

    private fun browse(key: BrowsePageKey, keepVisible: Boolean = false, manualRefresh: Boolean = false) {
        browseJob?.cancel()
        browseNeedsConnection = false
        val generation = libraryBrowseStore.beginRequest(key)
        if (!keepVisible) {
            _uiState.update { if (it.browsePageKey == key) it.copy(browseLoadStatus = BrowseLoadStatus.LOADING) else it }
        }
        browseJob = viewModelScope.launch {
            try {
                val entries = loadBrowsePage(key)
                if (!libraryBrowseStore.isLatestRequest(key, generation) || _uiState.value.browsePageKey != key) return@launch
                libraryBrowseStore.storeEntries(key, entries)
                _uiState.update {
                    it.copy(
                        path = it.path.withResolvedLastLocation(entries),
                        entries = entries,
                        browseLoadStatus = BrowseLoadStatus.LOADED,
                    )
                }
            } catch (failure: DlnaRequestException) {
                if (!libraryBrowseStore.isLatestRequest(key, generation) || _uiState.value.browsePageKey != key) return@launch
                browseNeedsConnection = failure.connectionLost
                if (manualRefresh) showError(failure.error)
                if (!keepVisible) {
                    _uiState.update {
                        it.copy(
                            path = it.path.withResolvedLastLocation(emptyList()),
                            browseLoadStatus = BrowseLoadStatus.FAILED,
                            error = failure.error,
                        )
                    }
                }
            }
        }
    }

    private suspend fun loadBrowsePage(key: BrowsePageKey): List<MediaEntry> {
        for (retryDelay in BROWSE_RETRY_DELAYS_MS) {
            val recoveryGeneration = dlna.snapshot.value.recoveryGeneration
            try {
                return dlna.browse(key.serverId, key.objectId)
            } catch (failure: DlnaRequestException) {
                if (!failure.connectionLost) throw failure
                if (dlna.snapshot.value.servers.any { it.id == key.serverId }) {
                    withTimeoutOrNull(retryDelay) {
                        dlna.snapshot.first { it.recoveryGeneration != recoveryGeneration }
                    }
                } else {
                    withTimeoutOrNull(DEVICE_RETURN_TIMEOUT_MS) {
                        dlna.snapshot.first { snapshot -> snapshot.servers.any { it.id == key.serverId } }
                    } ?: throw failure
                }
            }
        }
        return dlna.browse(key.serverId, key.objectId)
    }

    private fun showError(message: UiText) = _uiState.update { it.copy(error = message) }

    private fun cancelAlbumArtworkResolution() {
        albumArtworkJob?.cancel()
        albumArtworkJob = null
        albumArtworkRequestIdentity = null
        albumArtworkGeneration++
        _uiState.update { it.copy(albumArtwork = null) }
    }

    private suspend fun trackListenBrainzPlayback(snapshot: ListenBrainzStateSnapshot) {
        if (exiting || restoringData) return
        val preferences = snapshot.preferences
        val configured = preferences.listenBrainzEnabled && preferences.listenBrainzToken.isNotBlank()
        listenBrainzPlaybackTracker.observe(
            observation = ListenBrainzPlaybackObservation(
                track = snapshot.track,
                playbackGeneration = snapshot.playbackGeneration,
                playbackState = snapshot.playbackState,
                positionMs = snapshot.positionMs,
                durationMs = snapshot.durationMs,
                reportingEnabled = configured,
            ),
            elapsedRealtimeMs = SystemClock.elapsedRealtime(),
            epochSeconds = System.currentTimeMillis() / 1_000L,
        ).forEach { report ->
            when (report) {
                is ListenBrainzPlaybackReport.NowPlaying -> listenBrainzSubmissions.trySend(
                    ListenBrainzSubmission.NowPlaying(
                        token = preferences.listenBrainzToken,
                        track = report.track,
                        durationMs = report.durationMs,
                        playbackGeneration = snapshot.playbackGeneration,
                    ),
                )
                is ListenBrainzPlaybackReport.Finished -> if (
                    shouldSubmitListen(
                        listenedMs = report.listenedMs,
                        durationMs = report.durationMs,
                        minimumSeconds = preferences.listenBrainzMinimumSeconds,
                        minimumPercent = preferences.listenBrainzMinimumPercent,
                    )
                ) {
                    val record = PendingListen.fromReport(report, System.currentTimeMillis() / 1_000L)
                    lastFinishedListen = record
                    unpersistedListens[record.id] = record
                    try {
                        pendingListenRepository.enqueue(record)
                        unpersistedListens.remove(record.id)
                        if (!exiting) {
                            ListenBrainzUploadScheduler.schedule(getApplication())
                            startPendingListenUpload(showFeedback = false)
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        showError(UiText.Resource(R.string.pending_save_failed))
                    }
                }
            }
        }
    }

    private fun playbackCommandIdentity(): PlaybackCommandIdentity = _uiState.value.let {
        PlaybackCommandIdentity(it.selectedRendererId, it.currentQueueItem?.queueId, it.playbackGeneration, playbackCommandGeneration)
    }

    private fun beginPlaybackCommand(): () -> Boolean {
        playbackCommandGeneration++
        remotePollJob?.cancel()
        remotePlaybackMonitor.clearStoppedSamples()
        val requested = playbackCommandIdentity()
        return { !exiting && !restoringData && playbackCommandIdentity() == requested }
    }

    private fun resetRemotePlayback(track: MediaEntry? = null) {
        remotePollJob?.cancel()
        pendingRemoteCommand = null
        val uri = track?.resourceUri
        val previousUri = remotePlaybackMonitor.observedTrackUri
            ?.takeIf { uri != null && remotePlaybackMonitor.requestedTrackUri != uri }
        remotePlaybackMonitor = RemotePlaybackMonitor(uri, previousUri)
        remoteTrackRequestedAtMs = SystemClock.elapsedRealtime()
    }

    private fun playOnRenderer(rendererId: String, track: MediaEntry) {
        if (exiting || restoringData) return
        val isCurrent = beginPlaybackCommand()
        if (rendererId == LOCAL_RENDERER_ID) {
            val state = _uiState.value
            val controller = localController
            if (controller == null) {
                pendingLocalPlayback = state.currentQueueItem?.queueId
            } else {
                playLocally(controller, state.queue, state.currentQueueIndex)
            }
        } else {
            resetRemotePlayback(track)
            pendingRemoteCommand = isCurrent
            dlna.setTrack(
                rendererId,
                track,
                playImmediately = true,
                isCurrent = isCurrent,
                onComplete = { viewModelScope.launch { if (isCurrent()) pendingRemoteCommand = null } },
                onError = { message ->
                    viewModelScope.launch {
                        if (isCurrent()) {
                            pendingRemoteCommand = null
                            _uiState.update { it.copy(playbackState = RemotePlaybackState.STOPPED) }
                            showError(message)
                        }
                    }
                },
            )
        }
    }

    private fun stopRenderer(rendererId: String?) {
        playbackCommandGeneration++
        resetRemotePlayback()
        when (rendererId) {
            null -> Unit
            LOCAL_RENDERER_ID -> {
                pendingLocalPlayback = null
                localPlaybackReadyQueueId = null
                localController?.stop()
                localController?.clearMediaItems()
            }
            else -> dlna.stop(rendererId, onError = ::showError)
        }
    }

    private fun setRemotePlaying(rendererId: String, play: Boolean) {
        val isCurrent = beginPlaybackCommand()
        pendingRemoteCommand = isCurrent
        _uiState.update {
            it.copy(
                playbackState = if (play) RemotePlaybackState.PLAYING else RemotePlaybackState.PAUSED,
                awaitingPlayback = play,
            )
        }
        val complete: () -> Unit = {
            viewModelScope.launch { if (isCurrent()) pendingRemoteCommand = null }
        }
        val fail: (UiText) -> Unit = { message ->
            viewModelScope.launch {
                if (isCurrent()) {
                    pendingRemoteCommand = null
                    showError(message)
                }
            }
        }
        if (play) dlna.play(rendererId, onComplete = complete, onError = fail, isCurrent = isCurrent)
        else dlna.pause(rendererId, onComplete = complete, onError = fail, isCurrent = isCurrent)
    }

    private fun handleRemoteMediaCommand(command: String?, positionMs: Long) {
        if (exiting || restoringData || _uiState.value.usesSystemAudio) return
        val state = _uiState.value
        val rendererId = state.selectedRendererId
            ?.takeUnless { it == LOCAL_RENDERER_ID }
            ?: return
        when (command) {
            RemotePlaybackService.COMMAND_PLAY -> when (state.playbackState) {
                RemotePlaybackState.STOPPED -> playAt(state.currentQueueIndex)
                RemotePlaybackState.PLAYING -> Unit
                RemotePlaybackState.PAUSED -> setRemotePlaying(rendererId, play = true)
            }
            RemotePlaybackService.COMMAND_PAUSE -> if (state.playbackState == RemotePlaybackState.PLAYING) {
                cancelFinishingSleepTimer()
                setRemotePlaying(rendererId, play = false)
            }
            RemotePlaybackService.COMMAND_STOP -> {
                cancelFinishingSleepTimer()
                resetRemotePlayback()
                _uiState.update { it.copy(playbackState = RemotePlaybackState.STOPPED, positionMs = 0L) }
                dlna.stop(rendererId, onError = ::showError, isCurrent = beginPlaybackCommand())
            }
            RemotePlaybackService.COMMAND_NEXT -> next()
            RemotePlaybackService.COMMAND_PREVIOUS -> previous()
            RemotePlaybackService.COMMAND_SEEK -> seekTo(positionMs)
        }
    }

    private fun publishRemoteMediaSession(snapshot: RemoteMediaSessionSnapshot) {
        if (exiting || restoringData) return
        val app = getApplication<Application>()
        if (!snapshot.isActive) {
            if (remoteSessionServiceStarted) {
                app.startService(
                    Intent(app, RemotePlaybackService::class.java).setAction(RemotePlaybackService.ACTION_STOP_SERVICE),
                )
                remoteSessionServiceStarted = false
            }
            return
        }
        val update = Intent(app, RemotePlaybackService::class.java).apply {
            action = RemotePlaybackService.ACTION_UPDATE
            putExtra(RemotePlaybackService.EXTRA_MEDIA_ID, snapshot.mediaId)
            putExtra(RemotePlaybackService.EXTRA_MEDIA_URI, snapshot.mediaUri)
            putExtra(RemotePlaybackService.EXTRA_TITLE, snapshot.title)
            putExtra(RemotePlaybackService.EXTRA_ARTIST, snapshot.artist)
            putExtra(RemotePlaybackService.EXTRA_ALBUM, snapshot.album)
            putExtra(RemotePlaybackService.EXTRA_GENRE, snapshot.genre)
            snapshot.trackNumber?.let { putExtra(RemotePlaybackService.EXTRA_TRACK_NUMBER, it) }
            putExtra(RemotePlaybackService.EXTRA_ARTWORK_URI, snapshot.artworkUri)
            putExtra(RemotePlaybackService.EXTRA_POSITION_MS, snapshot.positionMs)
            putExtra(RemotePlaybackService.EXTRA_DURATION_MS, snapshot.durationMs)
            putExtra(RemotePlaybackService.EXTRA_PLAYING, snapshot.isPlaying)
        }
        if (remoteSessionServiceStarted) {
            app.startService(update)
        } else {
            ContextCompat.startForegroundService(app, update)
            remoteSessionServiceStarted = true
        }
    }

    private fun publishLocalQueueControls(controller: MediaController) {
        val state = _uiState.value
        val queueId = state.currentQueueItem?.queueId ?: return
        if (exiting || restoringData || state.selectedRendererId != LOCAL_RENDERER_ID ||
            controller.currentMediaItem?.mediaId != queueId
        ) return
        val args = Bundle().apply {
            putString(LocalPlaybackService.EXTRA_QUEUE_ID, queueId)
            putBoolean(LocalPlaybackService.EXTRA_PREVIOUS, state.canSkipLocally(queueId, forward = false))
            putBoolean(LocalPlaybackService.EXTRA_NEXT, state.canSkipLocally(queueId, forward = true))
        }
        controller.sendCustomCommand(SessionCommand(LocalPlaybackService.COMMAND_QUEUE_CONTROLS, Bundle.EMPTY), args)
    }

    private fun playLocally(controller: MediaController, queue: List<QueueItem>, index: Int) {
        if (exiting || restoringData) return
        pendingLocalPlayback = null
        localPlaybackReadyQueueId = null
        if (index !in queue.indices) return
        controller.setMediaItems(queue.map { it.toMediaItem() }, index, 0L)
        // Repeating the current Media3 item gives the ViewModel one transition point at every
        // track boundary. The app then applies its own repeat/shuffle rules for both local and
        // DLNA playback instead of allowing the two playback paths to diverge.
        controller.repeatMode = Player.REPEAT_MODE_ONE
        controller.shuffleModeEnabled = false
        controller.prepare()
        controller.play()
        // The queue may already have been observed while the controller was connecting.
        publishLocalQueueControls(controller)
        _uiState.value.sleepTimer.takeIf { it.phase == SleepTimerPhase.FINISHING_TRACK }?.let(::setLocalSleepBoundary)
    }

    private fun QueueItem.toMediaItem(): MediaItem {
        val track = track
        val uri = requireNotNull(track.resourceUri) { "Track has no playable resource URL" }
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaId(queueId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setExtras(Bundle().apply { putString(LocalPlaybackService.EXTRA_OWNER, localOwnerId) })
                    .setTitle(track.title)
                    .setArtist(track.creator)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.artworkUri?.let(Uri::parse))
                    .build(),
            )
            .build()
    }

    private fun updateLocalPlaybackState() {
        if (exiting || restoringData || _uiState.value.usesSystemAudio) return
        val controller = localController ?: return
        if (_uiState.value.selectedRendererId != LOCAL_RENDERER_ID) return
        if (pendingLocalPlayback != null) return
        if (controller.currentMediaItem?.mediaId != _uiState.value.currentQueueItem?.queueId) return
        if (
            controller.isPlaying &&
            controller.currentMediaItem?.mediaId == _uiState.value.currentQueueItem?.queueId
        ) {
            // A command sent immediately after setMediaItems may precede service-side preparation.
            if (localPlaybackReadyQueueId != controller.currentMediaItem?.mediaId) publishLocalQueueControls(controller)
            localPlaybackReadyQueueId = controller.currentMediaItem?.mediaId
        }
        _uiState.update {
            it.withLocalPlayback(
                stopped = controller.playbackState == Player.STATE_IDLE || controller.playbackState == Player.STATE_ENDED,
                playWhenReady = controller.playWhenReady,
                isPlaying = controller.isPlaying,
            )
        }
        refreshLocalProgress(controller)
    }

    private fun refreshPlaybackProgress() {
        if (exiting || restoringData || _uiState.value.usesSystemAudio) return
        val state = _uiState.value
        val rendererId = state.selectedRendererId ?: return
        if (rendererId == LOCAL_RENDERER_ID) {
            localController?.let(::refreshLocalProgress)
            return
        }
        if (state.currentQueueItem == null || state.playbackState == RemotePlaybackState.STOPPED ||
            state.sleepTimer.phase == SleepTimerPhase.APPLYING || pendingRemoteCommand?.invoke() == true ||
            remotePollJob?.isActive == true
        ) return
        val requestedIdentity = playbackCommandIdentity()
        remotePollJob = viewModelScope.launch {
            val sample = dlna.readPlaybackStatus(rendererId)
            if (exiting || restoringData || playbackCommandIdentity() != requestedIdentity) return@launch
            if (sample == null) {
                remotePlaybackMonitor.connectionInterrupted()
                _uiState.update { it.withoutPlaybackConfirmation() }
                return@launch
            }
            val current = _uiState.value
            val positionMs = sample.position
                ?.takeUnless { it.isBlank() || it.equals("NOT_IMPLEMENTED", ignoreCase = true) }
                ?.let(::parseTimeMs)
            val readingDurationMs = parseTimeMs(sample.duration)
            val durationMs = current.durationMs.takeIf { it > 0L }
                ?: readingDurationMs
            val nowMs = SystemClock.elapsedRealtime()
            val observation = remotePlaybackMonitor.observe(
                transportState = sample.transportState,
                positionMs = positionMs,
                durationMs = durationMs,
                reportedTrackUri = sample.trackUri,
                nowMs = nowMs,
                playRequested = current.playbackState == RemotePlaybackState.PLAYING,
            )
            when (observation) {
                RemotePlaybackObservation.ENDED -> if (nowMs - remoteTrackRequestedAtMs >= REMOTE_END_GUARD_MS) {
                    handleAutomaticTrackEnd()
                }
                RemotePlaybackObservation.STOPPED -> _uiState.update { it.copy(playbackState = RemotePlaybackState.STOPPED) }
                RemotePlaybackObservation.PLAYING, RemotePlaybackObservation.PAUSED -> _uiState.update {
                    it.copy(
                        playbackState = if (observation == RemotePlaybackObservation.PLAYING) {
                            RemotePlaybackState.PLAYING
                        } else {
                            RemotePlaybackState.PAUSED
                        },
                        awaitingPlayback = false,
                        positionMs = positionMs ?: it.positionMs,
                        durationMs = readingDurationMs.takeIf { value -> value > 0L } ?: it.durationMs,
                    )
                }
                RemotePlaybackObservation.NONE -> _uiState.update {
                    // Some renderers implement GetPositionInfo but not GetTransportInfo.
                    it.withoutPlaybackConfirmation(
                        positionOnly = positionMs.takeIf { sample.transportState.isBlank() },
                        duration = durationMs,
                    )
                }
            }
        }
    }

    private fun refreshLocalProgress(controller: MediaController) {
        if (exiting || restoringData) return
        if (_uiState.value.selectedRendererId != LOCAL_RENDERER_ID) return
        if (pendingLocalPlayback != null || controller.currentMediaItem?.mediaId != _uiState.value.currentQueueItem?.queueId) return
        _uiState.update {
            it.copy(
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.takeUnless { value -> value == C.TIME_UNSET }
                    ?.coerceAtLeast(0L) ?: it.durationMs,
                bufferedPositionMs = controller.bufferedPosition.coerceAtLeast(0L),
            )
        }
    }

    fun exitApp() {
        if (!restoringData) exitCoordinator.exit()
    }

    private fun beginExit() {
        sessionSaveJob?.cancel()
        dismissPlaybackVolume()
        cancelSleepTimer()
        playbackCommandGeneration++
        val state = _uiState.value
        exitPreferences = state.preferences
        exitRendererId = systemAudio.stop(sendRendererStop = false) ?: remoteRendererToStopOnExit(state)
        listenTrackingJob?.cancel()
        // Natural completion may already have persisted this listen just before exit cancelled
        // its foreground upload. Reuse that record instead of losing the short upload attempt.
        lastFinishedListen?.takeIf {
            it.track.id == state.currentTrack?.id && it.track.resourceUri == state.currentTrack?.resourceUri
        }?.let { exitRecordIds += it.id }
        finishEligibleListen(
            listenBrainzPlaybackTracker, exitPreferences, SystemClock.elapsedRealtime(), System.currentTimeMillis() / 1_000L,
        )?.let { record -> unpersistedListens[record.id] = record }
        exitRecordIds.addAll(unpersistedListens.keys)
        nowPlayingJob?.cancel()
        cancelNowPlayingRequest()
        listenBrainzSubmissions.cancel()
        listenBrainzTokenValidationJob?.cancel()
        pendingListenUploadJob?.cancel()
        ListenBrainzUploadScheduler.cancel(getApplication())
        discoveryJob?.cancel()
        playbackProgressJob?.cancel()
        remotePollJob?.cancel()
        browseJob?.cancel()
        remoteSessionJob?.cancel()
        lyricsJob?.cancel()
        albumArtworkJob?.cancel()
        dlna.beginShutdown()
        pendingLocalPlayback = null
        localPlaybackReadyQueueId = null
        localController?.removeListener(localPlayerListener)
        localController?.stop()
        localController?.clearMediaItems()
        releaseLocalController()
        val application = getApplication<Application>()
        application.startService(
            Intent(application, LocalPlaybackService::class.java).setAction(LocalPlaybackService.ACTION_SHUTDOWN),
        )
        application.stopService(Intent(application, RemotePlaybackService::class.java))
        remoteSessionServiceStarted = false
        _uiState.update {
            it.copy(
                queue = emptyList(),
                currentQueueIndex = -1,
                playbackOrder = it.playbackOrder.resetForQueue(null),
                playbackState = RemotePlaybackState.STOPPED,
                positionMs = 0L,
                bufferedPositionMs = 0L,
            )
        }
    }

    private suspend fun stopPlaybackForExit(): Boolean {
        try {
            val rendererId = exitRendererId ?: return true
            return suspendCancellableCoroutine { continuation ->
                dlna.stop(rendererId,
                    onComplete = { if (continuation.isActive) continuation.resume(true) },
                    onError = { if (continuation.isActive) continuation.resume(false) },
                )
            }
        } finally {
            dlna.close()
        }
    }

    private suspend fun persistExitRecords() {
        sessionSaveJob?.join()
        unpersistedListens.values.toList().forEach { record ->
            pendingListenRepository.enqueue(record)
            unpersistedListens.remove(record.id)
        }
        withContext(Dispatchers.IO) { sessionStore.save(_uiState.value.backupSession()) }
    }

    private suspend fun finishExitReporting(persisted: Boolean) {
        val preferences = exitPreferences
        if (!preferences.listenBrainzEnabled || preferences.listenBrainzToken.isBlank()) return
        try {
            supervisorScope {
                launch {
                    try {
                        listenBrainzClient.clearNowPlaying(preferences.listenBrainzToken)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // Ephemeral status will expire if the server cannot be reached.
                    }
                }
                if (persisted && exitRecordIds.isNotEmpty()) {
                    launch {
                        try {
                            pendingListenRepository.upload(
                                token = preferences.listenBrainzToken,
                                ids = exitRecordIds,
                                client = listenBrainzClient,
                                metadataReader = embeddedAudioMetadataReader,
                            )
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            // The saved records are retried by the existing background scheduler.
                        }
                    }
                }
            }
        } finally {
            if (pendingListenRepository.records.value.isNotEmpty()) {
                ListenBrainzUploadScheduler.schedule(getApplication())
            }
        }
    }

    private fun canSubmitNowPlaying(submission: ListenBrainzSubmission.NowPlaying): Boolean {
        val current = _uiState.value
        return !exiting && !restoringData && current.preferences.listenBrainzEnabled &&
            current.preferences.listenBrainzToken == submission.token &&
            current.playbackGeneration == submission.playbackGeneration &&
            current.currentTrack?.id == submission.track.id &&
            current.isOutputPlaying
    }

    private fun cancelNowPlayingRequest() {
        nowPlayingRequestJob?.cancel()
        while (listenBrainzSubmissions.tryReceive().isSuccess) { /* Discard obsolete reports. */ }
    }

    private fun releaseLocalController() {
        if (localControllerReleased) return
        localControllerReleased = true
        localController?.removeListener(localPlayerListener)
        localController = null
        MediaController.releaseFuture(controllerFuture)
    }

    private fun finishLocalPlaybackOnClear() {
        val state = _uiState.value
        if (exiting || restoringData || state.usesSystemAudio || state.selectedRendererId != LOCAL_RENDERER_ID) return
        val record = finishEligibleListen(
            listenBrainzPlaybackTracker, state.preferences, SystemClock.elapsedRealtime(), System.currentTimeMillis() / 1_000L,
        ) ?: return
        // viewModelScope has already been cancelled. Do not retry lastFinishedListen, which may have uploaded.
        val application = getApplication<Application>()
        pendingListenRepository.stoppedPlaybackWriter.save(
            record,
            onSaved = { ListenBrainzUploadScheduler.schedule(application) },
            onFailure = { Log.w(TAG, "Could not persist or schedule a listen after local playback stopped") },
        )
    }

    override fun onCleared() {
        finishLocalPlaybackOnClear()
        systemAudio.stop()
        cancelSleepTimer()
        playbackCommandGeneration++
        lyricsJob?.cancel()
        albumArtworkJob?.cancel()
        nowPlayingJob?.cancel()
        listenBrainzSubmissions.cancel()
        getApplication<Application>().unregisterReceiver(remoteMediaCommandReceiver)
        getApplication<Application>().stopService(Intent(getApplication(), RemotePlaybackService::class.java))
        releaseLocalController()
        dlna.close()
    }

    companion object {
        private const val ALBUM_THUMBNAIL_FALLBACK_TIMEOUT_MS = 10_000L
        private const val TAG = "LsMusicViewModel"
        private const val ROOT_OBJECT_ID = "0"
        private val BROWSE_RETRY_DELAYS_MS = longArrayOf(400L, 1_400L, 3_000L)
        private const val DEVICE_RETURN_TIMEOUT_MS = 7_000L
        private const val REMOTE_END_GUARD_MS = 3_000L
        private const val VOLUME_FEEDBACK_TIMEOUT_MS = 4_000
        const val LOCAL_RENDERER_ID = "local-renderer"
        private val LOCAL_RENDERER = DlnaDevice(
            id = LOCAL_RENDERER_ID,
            name = "",
            manufacturer = "Android",
            model = "",
            kind = DlnaDeviceKind.MEDIA_RENDERER,
        )

        fun parseTimeMs(value: String?): Long {
            if (value.isNullOrBlank() || value == "NOT_IMPLEMENTED") return 0L
            val parts = value.split(':')
            if (parts.isEmpty()) return 0L
            return runCatching {
                val seconds = parts.last().toDouble()
                val minutes = parts.getOrNull(parts.lastIndex - 1)?.toLong() ?: 0L
                val hours = parts.getOrNull(parts.lastIndex - 2)?.toLong() ?: 0L
                ((hours * 3_600L + minutes * 60L) * 1_000L + seconds * 1_000.0).toLong()
            }.getOrDefault(0L)
        }

        private fun formatDlnaTime(value: Long): String {
            val totalSeconds = value.coerceAtLeast(0L) / 1_000L
            val hours = totalSeconds / 3_600L
            val minutes = totalSeconds % 3_600L / 60L
            val seconds = totalSeconds % 60L
            return "%02d:%02d:%02d".format(hours, minutes, seconds)
        }
    }
}
