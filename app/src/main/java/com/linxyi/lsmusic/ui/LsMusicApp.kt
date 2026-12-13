@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.linxyi.lsmusic.ui

import android.os.SystemClock
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SyncDisabled
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.DlnaDevice
import com.linxyi.lsmusic.playback.cast.SystemAudioFormat
import com.linxyi.lsmusic.dlna.MediaEntry
import com.linxyi.lsmusic.dlna.RemotePlaybackState
import com.linxyi.lsmusic.dlna.DlnaDeviceKind
import com.linxyi.lsmusic.dlna.selectThumbnailArtworkUri
import com.linxyi.lsmusic.lyrics.LyricsProviderId
import com.linxyi.lsmusic.lyrics.LyricsTranslationMode
import com.linxyi.lsmusic.ui.theme.LsMusicTheme
import com.linxyi.lsmusic.ui.theme.presetColorScheme
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.asPainter
import coil3.compose.rememberAsyncImagePainter
import coil3.memory.MemoryCache
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.roundToInt

private data class DestinationItem(
    val destination: AppDestination,
    val icon: ImageVector,
)

internal typealias AlbumThumbnailResolver = suspend (BrowsePageKey, MediaEntry, Int) -> String?

@Immutable
internal data class LibraryUiState(
    val entries: List<MediaEntry>,
    val albumSort: AlbumSort,
    val path: List<BrowseLocation>,
    val browsePageKey: BrowsePageKey?,
    val browseViewState: BrowseViewState,
    val preferences: AppPreferences,
    val isSearching: Boolean,
    val servers: List<DlnaDevice>,
    val selectedServerId: String?,
    val browseLoadStatus: BrowseLoadStatus,
    val albumArtwork: AlbumArtworkUiState?,
    val currentTrackId: String?,
    val playbackState: RemotePlaybackState,
    val artworkRecoveryGeneration: Long = 0L,
    val currentTrackUri: String? = null,
) {
    val isBrowsing: Boolean
        get() = browseLoadStatus == BrowseLoadStatus.LOADING

    // The queue survives a server switch, but object IDs are local to each server.
    fun isPlaying(track: MediaEntry): Boolean =
        playbackState == RemotePlaybackState.PLAYING &&
            currentTrackId == track.id && !currentTrackUri.isNullOrBlank() && currentTrackUri == track.resourceUri
}

private const val LIBRARY_TOP_ITEM_INDEX = 0
private const val LIBRARY_SEARCH_ITEM_INDEX = 1
private sealed interface LibrarySearchScrollRequest {
    data object FirstMatch : LibrarySearchScrollRequest
    data class Restore(val position: BrowseScrollPosition) : LibrarySearchScrollRequest
}
private val ReorderEdgeScrollSize = 72.dp
private val ReorderMaximumScrollPerFrame = 20.dp
internal val ReorderVisualPadding = 8.dp
private const val ReorderPlacementAnimationDurationMillis = 110
private const val QueuePostDragClickSuppressionMs = 450L
private const val ALBUM_DETAIL_HEADER_COUNT = 1
private val AlbumDetailTwoPaneMinWidth = 480.dp
private const val ALBUM_DETAIL_TWO_PANE_MIN_ASPECT_RATIO = 1.35f
private val AlbumDetailLargeTwoPaneMinWidth = 840.dp
private const val ALBUM_DETAIL_LARGE_TWO_PANE_MIN_ASPECT_RATIO = 1.2f
private val AlbumDetailFloatingActionSize = 64.dp
private val AlbumDetailSecondaryActionSize = 56.dp
private val AlbumDetailFloatingActionSpacing = 12.dp
private val AlbumDetailCompactActionSize = 48.dp
private val AlbumDetailCompactPlayActionSize = 56.dp
private val AlbumDetailCompactActionSpacing = 8.dp
private val AlbumDetailFloatingActionEndMargin = 20.dp
private val AlbumDetailFloatingActionGap = 16.dp
private val AlbumDetailTrackSpacing = 14.dp
private val AlbumDetailTrackMinimumHeight = 68.dp
private val AlbumDetailFloatingActionHeight =
    AlbumDetailFloatingActionSize + AlbumDetailSecondaryActionSize * 2 + AlbumDetailFloatingActionSpacing * 2
private const val ALBUM_ART_PREFETCH_SCREENS = 2
private const val MAX_ACTIVE_ART_PREFETCHES = 4
private const val ALBUM_ART_PREFETCH_RESUME_DELAY_MS = 150L
private val LargeSquareContentMaxSize = 360.dp
private val WideStatusCardMinWidth = 400.dp
private val WideStatusCardMaxWidth = 520.dp
private val StatusCardTrailingActionMinWidth = 560.dp
private val StatusCardTrailingActionMaxWidth = 640.dp
private val DefaultScreenBottomPadding = 32.dp
private val MiniPlayerHeight = 68.dp
private val MiniPlayerBottomSpacing = 12.dp
private val MiniPlayerShadowPadding = 12.dp
private val MiniPlayerContentInset = MiniPlayerHeight + MiniPlayerBottomSpacing
private val MiniPlayerMaxWidth = 720.dp
private val MiniPlayerShape = RoundedCornerShape(26.dp)
private val MiniPlayerShadow = Shadow(radius = 8.dp, offset = DpOffset(0.dp, 3.dp), alpha = .24f)
private const val MINI_PLAYER_MOTION_DURATION_MILLIS = 400
private val MiniPlayerMotionEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val TRACK_HIGHLIGHT_SWEEP_DURATION_MILLIS = 560
private const val TRACK_HIGHLIGHT_FADE_DURATION_MILLIS = 220
private const val TRACK_HIGHLIGHT_RECOVER_DURATION_MILLIS = 140
private const val TRACK_HIGHLIGHT_EDGE_WIDTH = 0.28f
private const val ALBUM_ARTWORK_RESIZE_SETTLE_MILLIS = 150L
private const val ALBUM_ARTWORK_CROSSFADE_MILLIS = 280

private class MiniPlayerSnapshot {
    var state: LsMusicUiState? = null
}

internal fun LazyItemScope.reorderPlacementModifier(dragged: Boolean): Modifier =
    if (dragged) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = null,
            placementSpec = tween(durationMillis = ReorderPlacementAnimationDurationMillis),
            fadeOutSpec = null,
        )
    }

private val artworkPalettes = listOf(
    listOf(Color(0xFF7454E8), Color(0xFFE263A9)),
    listOf(Color(0xFF1A9A8A), Color(0xFF8CC85A)),
    listOf(Color(0xFFE27A45), Color(0xFFF0B85A)),
    listOf(Color(0xFF376DCC), Color(0xFF6B54E8)),
)

private fun albumArtworkRequest(
    context: android.content.Context,
    artworkUri: String,
    sizePx: Int,
    placeholderMemoryCacheKey: String? = null,
    memoryCacheKey: String = albumArtworkThumbnailMemoryCacheKey(artworkUri),
): ImageRequest = ImageRequest.Builder(context)
    .data(artworkUri)
    .memoryCacheKey(memoryCacheKey)
    .placeholderMemoryCacheKey(placeholderMemoryCacheKey)
    .size(sizePx.coerceAtLeast(1))
    .scale(Scale.FILL)
    .precision(Precision.INEXACT)
    .build()

private fun albumArtworkThumbnailMemoryCacheKey(artworkUri: String?, albumKey: BrowsePageKey? = null): String =
    if (albumKey == null) "album-thumbnail:$artworkUri"
    else "album-thumbnail:${albumKey.serverId}:${albumKey.objectId}:$artworkUri"

@Composable
private fun AlbumArtworkPrefetchEffect(
    pageKey: BrowsePageKey,
    entries: List<MediaEntry>,
    gridState: LazyGridState,
    requestSizePx: Int,
    enabled: Boolean,
    paused: Boolean,
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { SingletonImageLoader.get(context) }

    LaunchedEffect(pageKey, entries, gridState, requestSizePx, enabled, paused) {
        if (!enabled || paused) return@LaunchedEffect
        delay(ALBUM_ART_PREFETCH_RESUME_DELAY_MS)
        val requests = LinkedHashMap<String, Job>()
        val requestSemaphore = Semaphore(MAX_ACTIVE_ART_PREFETCHES)
        var previousFirstEntryIndex = -1
        fun thumbnailRequest(index: Int): Pair<String, String>? {
            val entry = entries.getOrNull(index) ?: return null
            val uri = entry.thumbnailArtworkUri?.takeIf(String::isNotBlank) ?: return null
            val albumKey = if (entry.isContainer) BrowsePageKey(pageKey.serverId, entry.id) else null
            return albumArtworkThumbnailMemoryCacheKey(uri, albumKey) to uri
        }
        try {
            snapshotFlow {
                val visibleEntryIndices = gridState.layoutInfo.visibleItemsInfo
                    .asSequence()
                    .map { it.index - LIBRARY_GRID_HEADER_COUNT }
                    .filter { it in entries.indices }
                    .toList()
                visibleEntryIndices.firstOrNull()?.let { first -> first to visibleEntryIndices.last() }
            }.distinctUntilChanged().collect { visibleRange ->
                val (firstVisible, lastVisible) = visibleRange ?: return@collect
                val scrollingForward = previousFirstEntryIndex < 0 || firstVisible >= previousFirstEntryIndex
                previousFirstEntryIndex = firstVisible
                val visibleCount = (lastVisible - firstVisible + 1).coerceAtLeast(1)
                val prefetchCount = (visibleCount * ALBUM_ART_PREFETCH_SCREENS).coerceIn(6, 24)
                val prefetchIndices = directionalPrefetchIndices(
                    firstVisibleIndex = firstVisible,
                    lastVisibleIndex = lastVisible,
                    lastEntryIndex = entries.lastIndex,
                    prefetchCount = prefetchCount,
                    forward = scrollingForward,
                )
                val prefetchRequests = prefetchIndices.mapNotNull(::thumbnailRequest).toMap()
                val retainedKeys = (firstVisible..lastVisible).mapNotNull { thumbnailRequest(it)?.first } +
                    prefetchRequests.keys

                val iterator = requests.iterator()
                while (iterator.hasNext()) {
                    val request = iterator.next()
                    if (!request.value.isActive || request.key !in retainedKeys) {
                        request.value.cancel()
                        iterator.remove()
                    }
                }

                prefetchRequests.forEach { (cacheKey, uri) ->
                    if (cacheKey !in requests) {
                        requests[cacheKey] = launch {
                            try {
                                requestSemaphore.withPermit {
                                    imageLoader.execute(albumArtworkRequest(
                                        context, uri, requestSizePx, memoryCacheKey = cacheKey,
                                    ))
                                }
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: Exception) {
                                // Prefetch failures are silent; visible AsyncImage requests can retry normally.
                            }
                        }
                    }
                }
            }
        } finally {
            requests.values.forEach(Job::cancel)
        }
    }
}

private val destinations = listOf(
    DestinationItem(AppDestination.LIBRARY, Icons.Rounded.LibraryMusic),
    DestinationItem(AppDestination.QUEUE, Icons.AutoMirrored.Rounded.PlaylistPlay),
    DestinationItem(AppDestination.NOW_PLAYING, Icons.Rounded.GraphicEq),
    DestinationItem(AppDestination.SETTINGS, Icons.Rounded.Settings),
)

@Composable
internal fun AppBackHandler(
    state: LsMusicUiState,
    onDestination: (AppDestination) -> Unit,
    onNavigateTo: (Int) -> Unit,
    backProgress: Animatable<Float, AnimationVector1D>,
    onBackEdge: (Int) -> Unit,
) {
    val playerReturnDestination = state.miniPlayerReturnDestination
        .takeIf { state.destination == AppDestination.NOW_PLAYING }
    PredictiveBackHandler(
        enabled = state.exitStatus != ExitStatus.IDLE || playerReturnDestination != null ||
            state.destination.settingsParent != null ||
            (state.destination == AppDestination.LIBRARY && !state.usesSystemAudio && state.path.size > 1),
    ) { events ->
        try {
            events.collect { event ->
                onBackEdge(event.swipeEdge)
                if (state.exitStatus == ExitStatus.IDLE) backProgress.snapTo(event.progress)
            }
            if (state.exitStatus == ExitStatus.IDLE) {
                when {
                    playerReturnDestination != null -> onDestination(playerReturnDestination)
                    state.destination.settingsParent != null -> onDestination(requireNotNull(state.destination.settingsParent))
                    else -> onNavigateTo(state.path.lastIndex - 1)
                }
            }
        } finally {
            // A cancelled gesture must restore the page without changing navigation.
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                backProgress.animateTo(0f, tween(180))
            }
        }
    }
}

@Composable
fun LsMusicApp(viewModel: LsMusicViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val remoteRendererSelected = state.selectedRendererId?.let { it != LsMusicViewModel.LOCAL_RENDERER_ID } == true
    val darkTheme = resolvesToDarkTheme(
        mode = state.preferences.themeMode,
        systemUsesDarkTheme = isSystemInDarkTheme(),
    )

    LsMusicTheme(
        darkTheme = darkTheme,
        dynamicColor = state.preferences.useDynamicColor,
        presetPalette = state.preferences.presetPalette,
    ) {
        val snackbar = remember { SnackbarHostState() }
        val resources = LocalResources.current
        val localeKey = resources.configuration.locales.toLanguageTags()

        LaunchedEffect(state.error, localeKey) {
            state.error?.let {
                snackbar.showSnackbar(it.resolve(resources))
                viewModel.consumeError()
            }
        }

        val backProgress = remember { Animatable(0f) }
        var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
        AppBackHandler(
            state = state,
            onDestination = viewModel::setDestination,
            onNavigateTo = viewModel::navigateTo,
            backProgress = backProgress,
            onBackEdge = { backEdge = it },
        )

        SleepTimerPermissionEffect(
            state.sleepTimerPermissionRequest,
            onResult = viewModel::onSleepTimerPermissionResult,
            onDismiss = viewModel::dismissSleepTimerPermission,
        )
        ExitProgressDialog(state.exitStatus, state.exitError, viewModel::exitApp)
        PendingListensAccountDialog(state.listenBrainzTokenValidation, viewModel::resolvePendingListensAccount)
        val dataBackupActions = rememberDataBackupActions(
            state.dataBackup, viewModel::exportData, viewModel::inspectDataImport,
            viewModel::importData, viewModel::dismissDataBackup,
            viewModel::retryDataRecovery,
        )
        val startSystemAudioCast = rememberStartSystemAudioCast(viewModel, state.systemAudioCast)
        key(state.dataImportGeneration) {
            LsMusicContent(
                state = state,
                snackbar = snackbar,
                backProgress = { backProgress.value },
                backEdge = { backEdge },
                onDestination = viewModel::setDestination,
                onOpenNowPlayingFromMiniPlayer = viewModel::openNowPlayingFromMiniPlayer,
                onRefresh = viewModel::refreshDevices,
                onSelectServer = viewModel::selectServer,
                onSelectRenderer = viewModel::selectRenderer,
                onSelectSystemAudio = viewModel::selectSystemAudioSource,
                onSystemAudioEnabled = viewModel::setSystemAudioEnabled,
                onSystemAudioFormat = viewModel::setSystemAudioFormat,
                onSystemAudioMutePhone = viewModel::setSystemAudioMutePhone,
                onSystemAudioLowLatency = viewModel::setSystemAudioLowLatency,
                onStartSystemAudio = startSystemAudioCast,
                onStopSystemAudio = viewModel::stopSystemAudio,
                onOpen = viewModel::open,
                onNavigateTo = viewModel::navigateTo,
                onPlay = viewModel::playNow,
                onPlayQueueItem = viewModel::playQueueItem,
                onEnqueueWhilePlaying = viewModel::setEnqueueWhilePlaying,
                onMiniPlayerEnabled = viewModel::setMiniPlayerEnabled,
                onClearQueueOnPlay = viewModel::setClearQueueOnPlay,
                onVolumeControlEnabled = viewModel::setVolumeControlEnabled,
                onStartSleepTimer = viewModel::requestSleepTimer,
                onCancelSleepTimer = viewModel::cancelSleepTimer,
                onQueue = viewModel::addToQueue,
                onPlayAll = viewModel::playAll,
                onShufflePlay = viewModel::shufflePlay,
                onQueueAll = viewModel::addAllToQueue,
                onAlbumSort = viewModel::setAlbumSort,
                onSaveBrowseViewState = viewModel::saveBrowseViewState,
                onResolveAlbumArtwork = viewModel::resolveAlbumArtwork,
                onResolveAlbumThumbnailFallback = viewModel::resolveAlbumThumbnailFallback,
                onTogglePlayback = viewModel::togglePlayback,
                onPrevious = viewModel::previous,
                onNext = viewModel::next,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onToggleShuffle = viewModel::toggleShuffle,
                onSeek = viewModel::seekTo,
                onRemoveQueue = viewModel::removeFromQueue,
                onMoveQueue = viewModel::moveQueueItem,
                onClearQueue = viewModel::clearQueue,
                onGallerySize = viewModel::setGallerySize,
                onDefaultGridLayout = viewModel::setDefaultGridLayout,
                onThemeMode = viewModel::setThemeMode,
                onDynamicColor = viewModel::setDynamicColor,
                onPresetPalette = viewModel::setPresetPalette,
                onLoadLyrics = viewModel::loadLyrics,
                onRetryLyrics = viewModel::retryLyrics,
                onLyricsEnabled = viewModel::setLyricsEnabled,
                onLyricsProviderOrder = viewModel::setLyricsProviderOrder,
                onLyricsTranslationMode = viewModel::setLyricsTranslationMode,
                onLyricsSourceVisible = viewModel::setLyricsSourceVisible,
                onLyricsEffectsEnabled = viewModel::setLyricsEffectsEnabled,
                onLyricsFontSizeSp = viewModel::setLyricsFontSizeSp,
                onClearLyricsCache = viewModel::clearLyricsCache,
                onListenBrainzEnabled = viewModel::setListenBrainzEnabled,
                onListenBrainzToken = viewModel::validateAndSaveListenBrainzToken,
                onListenBrainzMinimumSeconds = viewModel::setListenBrainzMinimumSeconds,
                onListenBrainzMinimumPercent = viewModel::setListenBrainzMinimumPercent,
                onRetryPendingListens = viewModel::retryPendingListens,
                onRemovePendingListen = viewModel::removePendingListen,
                onClearPendingListens = viewModel::clearPendingListens,
                onExit = viewModel::exitApp,
                onExportData = dataBackupActions.export,
                onImportData = dataBackupActions.import,
                volumeOverlay = { modifier ->
                    if (remoteRendererSelected) {
                        val feedback by viewModel.playbackVolumeFeedback.collectAsStateWithLifecycle()
                        PlaybackVolumeOverlay(
                            feedback = feedback,
                            onAdjust = { viewModel.adjustRemotePlaybackVolume(it) },
                            modifier = modifier,
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal fun LsMusicContent(
    state: LsMusicUiState,
    snackbar: SnackbarHostState,
    onDestination: (AppDestination) -> Unit,
    onOpenNowPlayingFromMiniPlayer: () -> Unit,
    onRefresh: () -> Unit,
    onSelectServer: (String) -> Unit,
    onSelectRenderer: (String) -> Unit,
    onOpen: (MediaEntry) -> Unit,
    onNavigateTo: (Int) -> Unit,
    onPlay: (MediaEntry) -> Unit,
    onQueue: (MediaEntry) -> Unit,
    onPlayAll: (List<MediaEntry>) -> Unit,
    onShufflePlay: (List<MediaEntry>) -> Unit,
    onQueueAll: (List<MediaEntry>) -> Unit,
    onAlbumSort: (AlbumSort) -> Unit,
    onSaveBrowseViewState: (BrowsePageKey, BrowseViewState) -> Unit,
    onResolveAlbumArtwork: (BrowsePageKey, Int) -> Unit,
    onTogglePlayback: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onSeek: (Long) -> Unit,
    onRemoveQueue: (Int) -> Unit,
    onMoveQueue: (Int, Int) -> Unit,
    onClearQueue: () -> Unit,
    onGallerySize: (GallerySize) -> Unit,
    onDefaultGridLayout: (Boolean) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onPresetPalette: (PresetPalette) -> Unit,
    onLoadLyrics: () -> Unit,
    onRetryLyrics: () -> Unit,
    onLyricsEnabled: (Boolean) -> Unit,
    onLyricsProviderOrder: (List<LyricsProviderId>) -> Unit,
    onLyricsTranslationMode: (LyricsTranslationMode) -> Unit,
    onLyricsSourceVisible: (Boolean) -> Unit,
    onLyricsEffectsEnabled: (Boolean) -> Unit,
    onLyricsFontSizeSp: (Int) -> Unit,
    onClearLyricsCache: () -> Unit,
    onListenBrainzEnabled: (Boolean) -> Unit,
    onListenBrainzToken: (String) -> Unit,
    onListenBrainzMinimumSeconds: (Int) -> Unit,
    onListenBrainzMinimumPercent: (Int) -> Unit,
    onRetryPendingListens: (Set<String>?) -> Unit,
    onRemovePendingListen: (String) -> Unit,
    onClearPendingListens: () -> Unit,
    onExit: () -> Unit = {},
    onPlayQueueItem: (String) -> Unit = {},
    onEnqueueWhilePlaying: (Boolean) -> Unit = {},
    onMiniPlayerEnabled: (Boolean) -> Unit = {},
    onClearQueueOnPlay: (Boolean) -> Unit = {},
    onVolumeControlEnabled: (Boolean) -> Unit = {},
    onSelectSystemAudio: () -> Unit = {},
    onSystemAudioEnabled: (Boolean) -> Unit = {},
    onSystemAudioFormat: (SystemAudioFormat) -> Unit = {},
    onSystemAudioMutePhone: (Boolean) -> Unit = {},
    onSystemAudioLowLatency: (Boolean) -> Unit = {},
    onStartSystemAudio: () -> Unit = {},
    onStopSystemAudio: () -> Unit = {},
    onStartSleepTimer: (Int, Boolean) -> Unit = { _, _ -> },
    onCancelSleepTimer: () -> Unit = {},
    onExportData: () -> Unit = {},
    onImportData: () -> Unit = {},
    backProgress: () -> Float = { 0f },
    backEdge: () -> Int = { BackEventCompat.EDGE_LEFT },
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    volumeOverlay: @Composable (Modifier) -> Unit = {},
    onResolveAlbumThumbnailFallback: AlbumThumbnailResolver? = null,
) {
    val destinationStateHolder = rememberSaveableStateHolder()
    val libraryState = remember(
        state.entries,
        state.albumSort,
        state.path,
        state.browsePageKey,
        state.browseViewState,
        state.preferences,
        state.gallerySize,
        state.isSearching,
        state.servers,
        state.selectedServerId,
        state.browseLoadStatus,
        state.albumArtwork,
        state.artworkRecoveryGeneration,
        state.currentTrack?.id,
        state.currentTrack?.resourceUri,
        state.playbackState,
    ) {
        LibraryUiState(
            entries = state.entries,
            albumSort = state.albumSort,
            path = state.path,
            browsePageKey = state.browsePageKey,
            browseViewState = state.browseViewState,
            preferences = state.preferences.copy(gallerySize = state.gallerySize),
            isSearching = state.isSearching,
            servers = state.servers,
            selectedServerId = state.selectedServerId,
            browseLoadStatus = state.browseLoadStatus,
            albumArtwork = state.albumArtwork,
            currentTrackId = state.currentTrack?.id,
            currentTrackUri = state.currentTrack?.resourceUri,
            playbackState = state.playbackState,
            artworkRecoveryGeneration = state.artworkRecoveryGeneration,
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = maxWidth >= 720.dp
        val layoutDirection = LocalLayoutDirection.current
        val landscapeRail = if (expanded && maxWidth > maxHeight) {
            LocalDensity.current.landscapeNavigationRailLayout(contentWindowInsets, layoutDirection)
        } else {
            null
        }
        SystemBarAppearance(hasBottomNavigationBar = !expanded)
        val miniPlayerAvailable = state.preferences.miniPlayerEnabled && state.currentTrack != null
        val showMiniPlayer = miniPlayerAvailable && state.destination != AppDestination.NOW_PLAYING
        val floatingControlsBottomInset by animateDpAsState(
            targetValue = if (showMiniPlayer) MiniPlayerContentInset else 0.dp,
            animationSpec = tween(MINI_PLAYER_MOTION_DURATION_MILLIS, easing = MiniPlayerMotionEasing),
            label = "floating-controls-bottom-inset",
        )
        Row(Modifier.fillMaxSize()) {
            if (expanded) {
                AppNavigationRail(
                    state.destination,
                    onDestination,
                    width = landscapeRail?.width ?: AppNavigationRailWidth,
                    itemWidth = landscapeRail?.itemWidth ?: AppNavigationRailItemWidth,
                    windowInsets = if (landscapeRail != null) {
                        contentWindowInsets.only(WindowInsetsSides.Vertical).union(
                            WindowInsets(left = landscapeRail.startInset, right = landscapeRail.startInset)
                                .only(WindowInsetsSides.Start),
                        )
                    } else {
                        NavigationRailDefaults.windowInsets
                    },
                )
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = contentWindowInsets,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbar,
                        modifier = Modifier.padding(bottom = floatingControlsBottomInset),
                    )
                },
                bottomBar = {
                    if (!expanded) AppNavigationBar(state.destination, onDestination)
                },
            ) { padding ->
                val topInset = padding.calculateTopPadding()
                // With a navigation rail, let scrolling pages draw behind the system bar and
                // apply its inset to their content and floating controls instead.
                val bottomInset = if (expanded) padding.calculateBottomPadding() else 0.dp
                val bottomBarInset = if (expanded) 0.dp else padding.calculateBottomPadding()
                val startInset = padding.calculateStartPadding(layoutDirection)
                val endInset = padding.calculateEndPadding(layoutDirection)
                Box(Modifier.fillMaxSize().padding(
                    start = startInset,
                    end = endInset,
                    bottom = bottomBarInset,
                ).graphicsLayer {
                    // Read gesture frames in the layer, without recomposing the app or its pages.
                    val progress = backProgress()
                    scaleX = 1f - 0.08f * progress
                    scaleY = scaleX
                    translationX = (if (backEdge() == BackEventCompat.EDGE_LEFT) 1 else -1) *
                        24.dp.toPx() * progress
                    shape = RoundedCornerShape((28 * progress).dp)
                    clip = progress > 0f
                }) {
                    val miniPlayerTransition = updateTransition(miniPlayerAvailable, label = "mini-player-visibility")
                    val miniPlayerInset by miniPlayerTransition.animateDp(
                        transitionSpec = {
                            tween(MINI_PLAYER_MOTION_DURATION_MILLIS, easing = MiniPlayerMotionEasing)
                        },
                        label = "mini-player-content-inset",
                    ) { visible -> if (visible) MiniPlayerContentInset else 0.dp }
                    val miniPlayerSnapshot = remember { MiniPlayerSnapshot() }
                    SideEffect {
                        if (state.currentTrack != null) {
                            miniPlayerSnapshot.state = state
                        } else if (!miniPlayerTransition.currentState && !miniPlayerTransition.targetState) {
                            miniPlayerSnapshot.state = null
                        }
                    }
                    PlayerPageTransition(
                        destination = state.destination,
                        track = state.currentTrack,
                        miniPlayerEnabled = state.preferences.miniPlayerEnabled,
                        topInset = topInset,
                        miniPlayer = {
                            // Include the shadow in the visibility layer without changing the slide distance.
                            val shadowPaddingPx = with(LocalDensity.current) { MiniPlayerShadowPadding.roundToPx() }
                            Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.BottomCenter) {
                                miniPlayerTransition.AnimatedVisibility(
                                    visible = { it },
                                    enter = fadeIn(tween(MINI_PLAYER_MOTION_DURATION_MILLIS, easing = MiniPlayerMotionEasing)) +
                                        slideInVertically(tween(MINI_PLAYER_MOTION_DURATION_MILLIS, easing = MiniPlayerMotionEasing)) { it - shadowPaddingPx },
                                    exit = fadeOut(tween(MINI_PLAYER_MOTION_DURATION_MILLIS, easing = MiniPlayerMotionEasing)) +
                                        slideOutVertically(tween(MINI_PLAYER_MOTION_DURATION_MILLIS, easing = MiniPlayerMotionEasing)) { it - shadowPaddingPx },
                                ) {
                                    val playerState = if (state.currentTrack != null) state else miniPlayerSnapshot.state
                                    if (playerState != null) {
                                        MiniPlayer(
                                            state = playerState,
                                            onOpen = onOpenNowPlayingFromMiniPlayer,
                                            onTogglePlayback = onTogglePlayback,
                                            onNext = onNext,
                                            enabled = showMiniPlayer,
                                            modifier = Modifier
                                                .padding(
                                                    PaddingValues(
                                                        start = 12.dp,
                                                        end = 12.dp,
                                                        top = MiniPlayerShadowPadding,
                                                        bottom = MiniPlayerBottomSpacing + bottomInset,
                                                    ),
                                                )
                                                .widthIn(max = MiniPlayerMaxWidth),
                                        )
                                    }
                                }
                            }
                        },
                    ) { destination ->
                        val miniPlayerPadding = if (destination == AppDestination.NOW_PLAYING) 0.dp else miniPlayerInset
                        val bottomContentPadding = DefaultScreenBottomPadding + miniPlayerPadding + bottomInset
                        destinationStateHolder.SaveableStateProvider(destination.navigationDestination.name) {
                            if (state.usesSystemAudio && (destination == AppDestination.LIBRARY || destination == AppDestination.NOW_PLAYING)) {
                                SystemAudioScreen(state, onSelectServer, onSelectRenderer, onSelectSystemAudio,
                                    onStartSystemAudio, onStopSystemAudio, bottomContentPadding)
                                return@SaveableStateProvider
                            }
                            when (destination) {
                                AppDestination.LIBRARY -> LibraryScreen(
                                    libraryState,
                                    onOpen,
                                    onNavigateTo,
                                    onPlay,
                                    onQueue,
                                    onPlayAll,
                                    onShufflePlay,
                                    onQueueAll,
                                    onAlbumSort,
                                    onSaveBrowseViewState,
                                    onResolveAlbumArtwork,
                                    bottomContentPadding,
                                    onOpenSettings = { onDestination(AppDestination.SETTINGS) },
                                    onResolveAlbumThumbnailFallback = onResolveAlbumThumbnailFallback,
                                )
                                AppDestination.QUEUE -> QueueScreen(
                                    state,
                                    onPlayQueueItem,
                                    onRemoveQueue,
                                    onMoveQueue,
                                    onClearQueue,
                                    bottomContentPadding,
                                )
                                AppDestination.NOW_PLAYING -> NowPlayingScreen(
                                    state = state,
                                    modifier = Modifier.padding(top = topInset, bottom = bottomInset),
                                    onTogglePlayback = onTogglePlayback,
                                    onPrevious = onPrevious,
                                    onNext = onNext,
                                    onCycleRepeat = onCycleRepeat,
                                    onToggleShuffle = onToggleShuffle,
                                    onSeek = onSeek,
                                    onLoadLyrics = onLoadLyrics,
                                    onRetryLyrics = onRetryLyrics,
                                    horizontalContentPadding = landscapeRail?.let { rail ->
                                        PaddingValues(
                                            start = (rail.startInset - startInset).coerceAtLeast(0.dp),
                                            end = (rail.playerGap - endInset).coerceAtLeast(0.dp),
                                        )
                                    },
                                    volumeOverlay = { modifier ->
                                        if (state.destination == AppDestination.NOW_PLAYING) volumeOverlay(modifier)
                                    },
                                )
                                AppDestination.SETTINGS,
                                AppDestination.SETTINGS_APPEARANCE,
                                AppDestination.SETTINGS_PLAYBACK,
                                AppDestination.SETTINGS_LYRICS,
                                AppDestination.SETTINGS_NETWORK,
                                AppDestination.SETTINGS_ABOUT,
                                AppDestination.PENDING_LISTENS -> SettingsPageTransition(destination) { page ->
                                    if (page == AppDestination.PENDING_LISTENS) {
                                        PendingListensScreen(
                                            state = state,
                                            onBack = { onDestination(AppDestination.SETTINGS_NETWORK) },
                                            onRetry = onRetryPendingListens,
                                            onRemove = onRemovePendingListen,
                                            onClear = onClearPendingListens,
                                            bottomContentPadding = bottomContentPadding,
                                        )
                                    } else {
                                        SettingsScreen(
                                            state = state.copy(destination = page),
                                            preferences = state.preferences,
                                            onRefresh = onRefresh,
                                            onSelectServer = onSelectServer,
                                            onSelectRenderer = onSelectRenderer,
                                            onSelectSystemAudio = onSelectSystemAudio,
                                            onSystemAudioEnabled = onSystemAudioEnabled,
                                            onSystemAudioFormat = onSystemAudioFormat,
                                            onSystemAudioMutePhone = onSystemAudioMutePhone,
                                            onSystemAudioLowLatency = onSystemAudioLowLatency,
                                            onStartSystemAudio = onStartSystemAudio,
                                            onStopSystemAudio = onStopSystemAudio,
                                            onGallerySize = onGallerySize,
                                            onDefaultGridLayout = onDefaultGridLayout,
                                            onThemeMode = onThemeMode,
                                            onDynamicColor = onDynamicColor,
                                            onPresetPalette = onPresetPalette,
                                            onEnqueueWhilePlaying = onEnqueueWhilePlaying,
                                            onMiniPlayerEnabled = onMiniPlayerEnabled,
                                            onClearQueueOnPlay = onClearQueueOnPlay,
                                            onVolumeControlEnabled = onVolumeControlEnabled,
                                            onStartSleepTimer = onStartSleepTimer,
                                            onCancelSleepTimer = onCancelSleepTimer,
                                            onExportData = onExportData,
                                            onImportData = onImportData,
                                            onLyricsEnabled = onLyricsEnabled,
                                            onLyricsProviderOrder = onLyricsProviderOrder,
                                            onLyricsTranslationMode = onLyricsTranslationMode,
                                            onLyricsSourceVisible = onLyricsSourceVisible,
                                            onLyricsEffectsEnabled = onLyricsEffectsEnabled,
                                            onLyricsFontSizeSp = onLyricsFontSizeSp,
                                            onClearLyricsCache = onClearLyricsCache,
                                            onListenBrainzEnabled = onListenBrainzEnabled,
                                            onListenBrainzToken = onListenBrainzToken,
                                            onListenBrainzMinimumSeconds = onListenBrainzMinimumSeconds,
                                            onListenBrainzMinimumPercent = onListenBrainzMinimumPercent,
                                            onOpenPendingListens = { onDestination(AppDestination.PENDING_LISTENS) },
                                            onNavigate = onDestination,
                                            onExit = onExit,
                                            bottomContentPadding = bottomContentPadding,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (state.destination != AppDestination.NOW_PLAYING || state.usesSystemAudio) {
                        val volumeBottomInset = bottomInset + floatingControlsBottomInset
                        volumeOverlay(
                            Modifier.align(Alignment.BottomCenter)
                                .consumeWindowInsets(PaddingValues(bottom = bottomBarInset + volumeBottomInset))
                                .imePadding()
                                .padding(bottom = volumeBottomInset),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavigationBar(selected: AppDestination, onDestination: (AppDestination) -> Unit) {
    val selectedNavigationDestination = selected.navigationDestination
    Box(
        Modifier.fillMaxWidth()
            .testTag("app-navigation-bar")
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .navigationBarsPadding(),
    ) {
        NavigationBar(
            modifier = Modifier.fillMaxWidth(),
            containerColor = Color.Transparent,
        ) {
            destinations.forEach { item ->
                NavigationBarItem(
                    modifier = Modifier.testTag("navigation-${item.destination.name}"),
                    selected = selectedNavigationDestination == item.destination,
                    onClick = { onDestination(item.destination) },
                    icon = { Icon(item.icon, null) },
                    label = { Text(stringResource(item.destination.navigationLabelRes)) },
                )
            }
        }
    }
}

@Composable
internal fun SystemBarAppearance(hasBottomNavigationBar: Boolean = true) {
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        // Gesture navigation remains transparent; let the system protect three-button
        // navigation over scrolling content when there is no bottom app bar.
        window.isNavigationBarContrastEnforced = !hasBottomNavigationBar
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightNavigationBars = colorScheme.surfaceContainer.luminance() > .5f
            isAppearanceLightStatusBars = useDarkStatusBarIcons(colorScheme.background)
        }
    }
}

private val AppNavigationRailWidth = 132.dp
private val AppNavigationRailItemWidth = 116.dp
private val AppNavigationRailIconSize = 24.dp
private val AppNavigationRailIndicatorHorizontalPadding = 32.dp

private data class LandscapeNavigationRailLayout(
    val width: Dp,
    val itemWidth: Dp,
    val startInset: Dp,
    val playerGap: Dp,
)

private fun Density.landscapeNavigationRailLayout(
    windowInsets: WindowInsets,
    layoutDirection: LayoutDirection,
): LandscapeNavigationRailLayout {
    val sideInset = maxOf(windowInsets.getLeft(this, layoutDirection), windowInsets.getRight(this, layoutDirection))
    // NavigationRailItem measures its icon and the indicator padding separately.
    val indicatorWidth = AppNavigationRailIconSize.roundToPx() +
        AppNavigationRailIndicatorHorizontalPadding.roundToPx()
    val preferredItemWidth = AppNavigationRailItemWidth.roundToPx()
    // Center the indicator on whole pixel boundaries in both the item and the rail.
    val itemWidth = preferredItemWidth + (preferredItemWidth - indicatorWidth) % 2
    val railContentWidth = maxOf(AppNavigationRailWidth.roundToPx() - sideInset, itemWidth)
    val indicatorPadding = (railContentWidth - indicatorWidth + 1) / 2
    return LandscapeNavigationRailLayout(
        width = (sideInset + indicatorWidth + indicatorPadding * 2).toDp(),
        itemWidth = itemWidth.toDp(),
        startInset = sideInset.toDp(),
        playerGap = (sideInset + indicatorPadding).toDp(),
    )
}

@Composable
private fun AppNavigationRail(
    selected: AppDestination,
    onDestination: (AppDestination) -> Unit,
    width: Dp,
    itemWidth: Dp,
    windowInsets: WindowInsets,
) {
    val selectedNavigationDestination = selected.navigationDestination
    NavigationRail(modifier = Modifier.fillMaxHeight().width(width), windowInsets = windowInsets) {
        Spacer(Modifier.height(24.dp))
        AppIcon(54.dp)
        Spacer(Modifier.height(28.dp))
        destinations.forEach { item ->
            NavigationRailItem(
                modifier = Modifier.width(itemWidth).testTag("navigation-${item.destination.name}"),
                selected = selectedNavigationDestination == item.destination,
                onClick = { onDestination(item.destination) },
                icon = { Icon(item.icon, null, Modifier.size(AppNavigationRailIconSize)) },
                label = {
                    Text(
                        stringResource(item.destination.navigationLabelRes),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@Composable
internal fun LibraryScreen(
    state: LibraryUiState,
    onOpen: (MediaEntry) -> Unit,
    onNavigateTo: (Int) -> Unit,
    onPlay: (MediaEntry) -> Unit,
    onQueue: (MediaEntry) -> Unit,
    onPlayAll: (List<MediaEntry>) -> Unit,
    onShufflePlay: (List<MediaEntry>) -> Unit,
    onQueueAll: (List<MediaEntry>) -> Unit,
    onAlbumSort: (AlbumSort) -> Unit,
    onSaveBrowseViewState: (BrowsePageKey, BrowseViewState) -> Unit,
    onResolveAlbumArtwork: (BrowsePageKey, Int) -> Unit,
    bottomContentPadding: Dp,
    onOpenSettings: () -> Unit,
    onResolveAlbumThumbnailFallback: AlbumThumbnailResolver? = null,
) {
    LibraryPageTransition(state) { page ->
        val pageKey = page.pageKey
        when (page.pageKind) {
            LibraryPageKind.ALBUM -> AlbumDetailScreen(
                state = page,
                pageKey = pageKey,
                initialViewState = page.browseViewState,
                onSaveBrowseViewState = onSaveBrowseViewState,
                onResolveAlbumArtwork = onResolveAlbumArtwork,
                onPlay = onPlay,
                onQueue = onQueue,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onQueueAll = onQueueAll,
                bottomContentPadding = bottomContentPadding,
            )
            LibraryPageKind.RESOLVING -> ResolvingLibraryPage(
                path = page.path,
                onNavigateTo = onNavigateTo,
            )
            LibraryPageKind.DIRECTORY -> LibraryDirectoryScreen(
                state = page,
                pageKey = pageKey,
                initialViewState = page.browseViewState,
                onOpen = onOpen,
                onNavigateTo = onNavigateTo,
                onPlay = onPlay,
                onQueue = onQueue,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onQueueAll = onQueueAll,
                onAlbumSort = onAlbumSort,
                onSaveBrowseViewState = onSaveBrowseViewState,
                bottomContentPadding = bottomContentPadding,
                onOpenSettings = onOpenSettings,
                onResolveAlbumThumbnailFallback = onResolveAlbumThumbnailFallback,
            )
        }
    }
}

@Composable
private fun ResolvingLibraryPage(
    path: List<BrowseLocation>,
    onNavigateTo: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 20.dp, top = LocalContentTopInset.current + 24.dp, end = 20.dp, bottom = 32.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (path.size > 1) {
                FilledTonalIconButton(onClick = { onNavigateTo(path.lastIndex - 1) }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back_to_parent))
                }
                Spacer(Modifier.width(8.dp))
            }
            Breadcrumbs(path, onNavigateTo, Modifier.weight(1f))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            LoadingPanel(stringResource(R.string.loading_music_content))
        }
    }
}

@Composable
internal fun LibraryDirectoryScreen(
    state: LibraryUiState,
    modifier: Modifier = Modifier,
    pageKey: BrowsePageKey,
    initialViewState: BrowseViewState,
    onOpen: (MediaEntry) -> Unit,
    onNavigateTo: (Int) -> Unit,
    onPlay: (MediaEntry) -> Unit,
    onQueue: (MediaEntry) -> Unit,
    onPlayAll: (List<MediaEntry>) -> Unit,
    onShufflePlay: (List<MediaEntry>) -> Unit,
    onQueueAll: (List<MediaEntry>) -> Unit,
    onAlbumSort: (AlbumSort) -> Unit,
    onSaveBrowseViewState: (BrowsePageKey, BrowseViewState) -> Unit,
    bottomContentPadding: Dp,
    onOpenSettings: () -> Unit,
    onResolveAlbumThumbnailFallback: AlbumThumbnailResolver? = null,
) {
    val topInset = LocalContentTopInset.current
    var query by remember { mutableStateOf(initialViewState.query) }
    var useGrid by remember {
        mutableStateOf(initialViewState.useGrid ?: state.preferences.useGridByDefault)
    }
    var unfilteredPosition by remember { mutableStateOf(initialViewState.unfilteredPosition) }
    var floatingSearchExpanded by remember { mutableStateOf(false) }
    var pendingSearchScroll by remember { mutableStateOf<LibrarySearchScrollRequest?>(null) }
    var keepInlineSearchHidden by remember { mutableStateOf(false) }
    LaunchedEffect(floatingSearchExpanded) {
        if (floatingSearchExpanded) {
            keepInlineSearchHidden = true
        } else if (keepInlineSearchHidden) {
            // Let the floating text disappear before revealing its in-content counterpart.
            delay(220)
            keepInlineSearchHidden = false
        }
    }
    val hideInlineSearch = floatingSearchExpanded || keepInlineSearchHidden
    val inlineSearchAlpha by animateFloatAsState(
        targetValue = if (hideInlineSearch) 0f else 1f,
        animationSpec = tween(durationMillis = 120, easing = MiniPlayerMotionEasing),
        label = "library-inline-search-alpha",
    )
    val isAlbumCollection = remember(state.entries) {
        state.entries.isNotEmpty() &&
            state.entries.all { it.isContainer } &&
            state.entries.any { it.isAlbum }
    }
    val orderedEntries = remember(state.entries, state.albumSort, isAlbumCollection) {
        if (isAlbumCollection) state.entries.sortedAlbums(state.albumSort) else state.entries
    }
    val visibleEntries = remember(orderedEntries, query) {
        if (query.isBlank()) orderedEntries else orderedEntries.filter { it.matchesLibraryQuery(query) }
    }
    val gridState = rememberLazyGridState(
        // The lazy state only consumes its initial position once per page.
        initialFirstVisibleItemIndex = remember(pageKey) {
            initialBrowseItemIndex(visibleEntries, initialViewState, LIBRARY_GRID_HEADER_COUNT)
        },
        initialFirstVisibleItemScrollOffset = initialViewState.scrollOffset.coerceAtLeast(0),
    )
    val searchFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val floatingResultInsetPx = with(density) { (topInset + LibraryFloatingSearchResultInset).roundToPx() }
    val coroutineScope = rememberCoroutineScope()
    var isFastScrollerDragging by remember { mutableStateOf(false) }
    val showFloatingSearchButton by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > LIBRARY_SEARCH_ITEM_INDEX
        }
    }
    val currentQuery by rememberUpdatedState(query)
    val currentUseGrid by rememberUpdatedState(useGrid)
    val currentUnfilteredPosition by rememberUpdatedState(unfilteredPosition)
    val isCurrentPage = LocalLibraryPageMotion.current?.isCurrentPage != false
    val isCurrentDestination = LocalPlayerPageMotion.current?.isCurrentPage != false
    val thumbnailResolver = onResolveAlbumThumbnailFallback?.takeIf {
        isCurrentPage && isCurrentDestination && !isFastScrollerDragging && !gridState.isScrollInProgress
    }
    val visibleArtworkKeys = remember(gridState) {
        derivedStateOf { gridState.layoutInfo.visibleItemsInfo.mapTo(mutableSetOf()) { it.key } }
    }
    val contentStatus = resolveLibraryContentStatus(
        browseLoadStatus = state.browseLoadStatus,
        isSearching = state.isSearching,
        hasSelectedServer = state.selectedServerId != null,
        selectedServerAvailable = state.servers.any { it.id == state.selectedServerId },
        visibleEntriesEmpty = visibleEntries.isEmpty(),
    )

    fun currentBrowsePosition(): BrowseScrollPosition {
        val anchorKey = gridState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == gridState.firstVisibleItemIndex }
            ?.key as? String
        return BrowseScrollPosition(
            anchorEntryKey = anchorKey?.takeIf { it.startsWith(MEDIA_ENTRY_KEY_PREFIX) },
            fallbackItemIndex = gridState.firstVisibleItemIndex,
            scrollOffset = gridState.firstVisibleItemScrollOffset,
        )
    }

    fun updateQuery(nextQuery: String) {
        if (nextQuery == query) return
        if (query.isBlank() && nextQuery.isNotBlank()) {
            unfilteredPosition = currentBrowsePosition()
        }
        if (query.isNotBlank() && nextQuery.isBlank()) {
            pendingSearchScroll = unfilteredPosition?.let { LibrarySearchScrollRequest.Restore(it) }
            unfilteredPosition = null
        } else if (nextQuery.isNotBlank() && floatingSearchExpanded) {
            pendingSearchScroll = LibrarySearchScrollRequest.FirstMatch
        }
        query = nextQuery
    }

    fun closeFloatingSearch() {
        floatingSearchExpanded = false
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    BackHandler(enabled = floatingSearchExpanded && isCurrentPage && isCurrentDestination) {
        closeFloatingSearch()
    }

    fun saveViewState() {
        val position = currentBrowsePosition()
        onSaveBrowseViewState(
            pageKey,
            BrowseViewState(
                query = currentQuery,
                useGrid = currentUseGrid,
                anchorEntryKey = position.anchorEntryKey,
                fallbackItemIndex = position.fallbackItemIndex,
                scrollOffset = position.scrollOffset,
                unfilteredPosition = currentUnfilteredPosition,
            ),
        )
    }
    val openEntry: (MediaEntry) -> Unit = { entry ->
        // Save before navigating: AnimatedContent keeps this page alive during the cover flight.
        saveViewState()
        if (floatingSearchExpanded) closeFloatingSearch()
        onOpen(entry)
    }
    // Publish layout choices before the next tap so the destination starts with the source corners.
    // Scroll frames remain local; the viewport is saved when navigation actually happens.
    LaunchedEffect(query, useGrid) {
        if (isCurrentPage) saveViewState()
    }
    DisposableEffect(pageKey, gridState, isCurrentPage) {
        onDispose {
            if (isCurrentPage) saveViewState()
        }
    }

    LibraryFastScrollLayout(
        gridState = gridState,
        enabled = contentStatus == LibraryContentStatus.CONTENT && isCurrentPage && isCurrentDestination,
        topContentInset = topInset,
        bottomContentPadding = bottomContentPadding,
        onDragStateChanged = { isFastScrollerDragging = it },
        modifier = modifier,
    ) { fastScrollGestures ->
        val gridSpacing = 12.dp
        val headerTop = topInset + 24.dp
        var titleHeightPx by remember { mutableIntStateOf(0) }
        var breadcrumbsHeightPx by remember { mutableIntStateOf(0) }
        val breadcrumbsModifier = Modifier.testTag("library-breadcrumbs")
            .onSizeChanged { breadcrumbsHeightPx = it.height }
        val titleSlotBottom = headerTop + statusTitleSlotHeight()
        val pinnedSearchTopPx = with(density) { (topInset + LibraryFloatingSearchTop).roundToPx() }
        val floatingSearchTopPx = remember(gridState, pinnedSearchTopPx) {
            derivedStateOf {
                val layoutInfo = gridState.layoutInfo
                val inlineTop = layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == LIBRARY_SEARCH_ITEM_INDEX }
                    ?.let { it.offset.y + layoutInfo.beforeContentPadding }
                maxOf(pinnedSearchTopPx, inlineTop ?: pinnedSearchTopPx)
            }
        }
        val availableWidth = (maxWidth - 40.dp).coerceAtLeast(1.dp)
        val minimumCellWidth = state.preferences.gallerySize.minCellSize.dp
        val columnCount = if (useGrid) {
            ((availableWidth + gridSpacing) / (minimumCellWidth + gridSpacing)).toInt().coerceAtLeast(1)
        } else {
            1
        }
        val artworkWidth = (availableWidth - gridSpacing * (columnCount - 1)) / columnCount
        val artworkRequestSizePx = with(density) { artworkWidth.roundToPx() }

        AlbumArtworkPrefetchEffect(
            pageKey = pageKey,
            entries = visibleEntries,
            gridState = gridState,
            requestSizePx = artworkRequestSizePx,
            enabled = useGrid && isAlbumCollection && !state.isBrowsing && visibleEntries.isNotEmpty(),
            paused = isFastScrollerDragging || !isCurrentPage,
        )

        LazyVerticalGrid(
            columns = if (useGrid) GridCells.Adaptive(minimumCellWidth) else GridCells.Fixed(1),
            state = gridState,
            modifier = Modifier.fillMaxSize()
                .then(fastScrollGestures)
                .protectTopEdge(gridState)
                .testTag("library-directory-entries"),
            contentPadding = PaddingValues(
                start = 20.dp,
                top = headerTop,
                end = 20.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(gridSpacing),
            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "library-header") {
                Text(
                    stringResource(R.string.app_name),
                    modifier = Modifier.onSizeChanged { titleHeightPx = it.height },
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "library-header") {
                Box(Modifier.fillMaxWidth().height(LibrarySearchControlHeight).testTag("library-inline-search-slot")) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = ::updateQuery,
                        enabled = !hideInlineSearch,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(LibrarySearchControlHeight)
                            .focusRequester(searchFocusRequester)
                            .graphicsLayer { alpha = inlineSearchAlpha }
                            .then(if (hideInlineSearch) Modifier.clearAndSetSemantics { } else Modifier)
                            .testTag("library-inline-search-input"),
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = {
                            if (query.isNotBlank()) IconButton(onClick = { updateQuery("") }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.clear_search))
                            }
                        },
                        placeholder = { Text(stringResource(R.string.search_current_directory)) },
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "library-header") {
                if (isAlbumCollection) {
                    Column(modifier = breadcrumbsModifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.path.size > 1) {
                                FilledTonalIconButton(onClick = { onNavigateTo(state.path.lastIndex - 1) }) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back_to_parent))
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            Breadcrumbs(state.path, onNavigateTo, Modifier.weight(1f))
                        }
                        AlbumCollectionToolbar(
                            albumCount = visibleEntries.size,
                            sort = state.albumSort,
                            useGrid = useGrid,
                            onSort = onAlbumSort,
                            onToggleLayout = { useGrid = !useGrid },
                        )
                    }
                } else {
                    Row(modifier = breadcrumbsModifier, verticalAlignment = Alignment.CenterVertically) {
                        if (state.path.size > 1) {
                            FilledTonalIconButton(onClick = { onNavigateTo(state.path.lastIndex - 1) }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back_to_parent))
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Breadcrumbs(state.path, onNavigateTo, Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        FilledTonalIconButton(onClick = { useGrid = !useGrid }) {
                            Icon(
                                if (useGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                 if (useGrid) stringResource(R.string.switch_to_list) else stringResource(R.string.switch_to_grid),
                            )
                        }
                    }
                }
            }

            if (contentStatus != LibraryContentStatus.CONTENT) {
                item(key = "library-status", span = { GridItemSpan(maxLineSpan) }, contentType = "library-status") {
                    val headerBottom = with(density) {
                        (headerTop.roundToPx() + titleHeightPx + LibrarySearchControlHeight.roundToPx() +
                            breadcrumbsHeightPx + gridSpacing.roundToPx() * LIBRARY_GRID_HEADER_COUNT).toDp()
                    }
                    val contentBottom = maxHeight - bottomContentPadding
                    if (contentStatus == LibraryContentStatus.LOADING) {
                        val remainingHeight = contentBottom - headerBottom
                        Box(
                            modifier = Modifier.fillMaxWidth().height(remainingHeight.coerceAtLeast(48.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingPanel(
                                stringResource(R.string.loading_music_library),
                                compact = remainingHeight < 96.dp,
                            )
                        }
                    } else {
                        StatusPanelSlot(headerBottom, contentBottom, titleSlotBottom) { availableHeight ->
                            LibraryEmptyPanel(contentStatus, query.isNotBlank(), availableHeight, onOpenSettings)
                        }
                    }
                }
            }

            if (contentStatus == LibraryContentStatus.CONTENT) gridItemsIndexed(
                items = visibleEntries,
                key = { _, it -> mediaEntryKey(it) },
                contentType = { _, _ -> if (useGrid) "media-grid-card" else "media-list-row" },
            ) { index, entry ->
                val entryThumbnailResolver = thumbnailResolver?.takeIf {
                    entry.isAlbum && mediaEntryKey(entry) in visibleArtworkKeys.value
                }
                if (useGrid) {
                    MediaGridCard(
                        entry = entry,
                        gallerySize = state.preferences.gallerySize,
                        artworkRequestSizePx = artworkRequestSizePx,
                        artworkRecoveryGeneration = state.artworkRecoveryGeneration,
                        onOpen = { openEntry(entry) },
                        onQueue = { onQueue(entry) },
                        albumTransitionKey = if (entry.isContainer) BrowsePageKey(pageKey.serverId, entry.id) else null,
                        thumbnailResolver = entryThumbnailResolver,
                    )
                } else {
                    MediaEntryRow(
                        entry = entry,
                        emphasized = index % 5 == 0,
                        artworkRecoveryGeneration = state.artworkRecoveryGeneration,
                        onOpen = { openEntry(entry) },
                        onPlay = { onPlay(entry) },
                        onQueue = { onQueue(entry) },
                        albumTransitionKey = if (entry.isContainer) BrowsePageKey(pageKey.serverId, entry.id) else null,
                        thumbnailResolver = entryThumbnailResolver,
                    )
                }
            }
        }

        SideEffect {
            // Apply the request after the filtered item provider has been updated, but before
            // its next layout. Otherwise the old, shorter result set can clamp the restore index.
            pendingSearchScroll?.let { request ->
                when (request) {
                    LibrarySearchScrollRequest.FirstMatch -> {
                        if (visibleEntries.isEmpty()) gridState.requestScrollToItem(LIBRARY_TOP_ITEM_INDEX)
                        else gridState.requestScrollToItem(LIBRARY_GRID_HEADER_COUNT, -floatingResultInsetPx)
                    }
                    is LibrarySearchScrollRequest.Restore -> gridState.requestScrollToItem(
                        browseItemIndex(orderedEntries, request.position, LIBRARY_GRID_HEADER_COUNT),
                        request.position.scrollOffset,
                    )
                }
                pendingSearchScroll = null
            }
        }

        LibraryFloatingSearch(
            expanded = floatingSearchExpanded,
            showButton = showFloatingSearchButton,
            expandedWidth = (maxWidth - 40.dp).coerceAtLeast(LibrarySearchControlHeight),
            query = query,
            onQueryChange = ::updateQuery,
            onOpen = {
                val first = gridState.firstVisibleItemIndex
                val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: first
                if (isLibrarySearchNearTop(first, last)) {
                    coroutineScope.launch {
                        if (gridState.animateSearchReturnToTop(density)) {
                            searchFocusRequester.requestFocus()
                        }
                    }
                } else {
                    floatingSearchExpanded = true
                }
            },
            onClose = ::closeFloatingSearch,
            onImeSearch = { keyboardController?.hide() },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 20.dp)
                .offset {
                    // Follow the original field as it comes into view, then stick to the
                    // floating position once that field scrolls past the top edge.
                    IntOffset(0, floatingSearchTopPx.value)
                }
                .libraryFloatingSearchOverlay(),
        )
    }
}

@Composable
private fun LibraryEmptyPanel(
    status: LibraryContentStatus,
    hasQuery: Boolean,
    availableHeight: Dp,
    onOpenSettings: () -> Unit,
) {
    val (title, body) = when (status) {
        LibraryContentStatus.NO_SERVER -> R.string.library_not_found_title to R.string.library_not_found_body
        LibraryContentStatus.SERVER_UNAVAILABLE -> R.string.library_unavailable_title to R.string.library_unavailable_body
        LibraryContentStatus.LOAD_FAILED -> R.string.library_load_failed_title to R.string.library_load_failed_body
        LibraryContentStatus.EMPTY -> if (hasQuery) {
            R.string.no_matching_music_title to R.string.no_matching_music_body
        } else {
            R.string.empty_directory_title to R.string.empty_directory_body
        }
        LibraryContentStatus.LOADING, LibraryContentStatus.CONTENT -> return
    }
    EmptyPanel(
        icon = if (status == LibraryContentStatus.NO_SERVER || status == LibraryContentStatus.SERVER_UNAVAILABLE) {
            Icons.Rounded.Devices
        } else {
            Icons.Rounded.MusicNote
        },
        title = stringResource(title),
        body = stringResource(body),
        action = if (status == LibraryContentStatus.EMPTY) null else stringResource(R.string.open_device_settings),
        onAction = onOpenSettings,
        availableHeight = availableHeight,
    )
}

@Composable
private fun AlbumCollectionToolbar(
    albumCount: Int,
    sort: AlbumSort,
    useGrid: Boolean,
    onSort: (AlbumSort) -> Unit,
    onToggleLayout: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    pluralStringResource(R.plurals.album_count, albumCount, albumCount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(R.string.browse_and_sort),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AlbumSortPicker(sort, onSort)
            Spacer(Modifier.width(6.dp))
            FilledTonalIconButton(onClick = onToggleLayout) {
                Icon(
                    if (useGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    if (useGrid) stringResource(R.string.switch_to_list) else stringResource(R.string.switch_to_grid),
                )
            }
        }
    }
}

@Composable
private fun AlbumSortPicker(
    selected: AlbumSort,
    onSelected: (AlbumSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(selected.shortLabel()) },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(18.dp)) },
            trailingIcon = { Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AlbumSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(option.menuLabel())
                            option.explanation()?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    leadingIcon = {
                        if (option == selected) Icon(Icons.Rounded.Check, null)
                        else Spacer(Modifier.size(24.dp))
                    },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun AlbumSort.shortLabel(): String = stringResource(
    when (this) {
        AlbumSort.SERVER_DEFAULT -> R.string.album_sort_server_default_short
        AlbumSort.YEAR_ASCENDING -> R.string.album_sort_year_ascending_short
        AlbumSort.YEAR_DESCENDING -> R.string.album_sort_year_descending_short
        AlbumSort.ALBUM_ARTIST -> R.string.album_sort_album_artist_short
        AlbumSort.TITLE -> R.string.album_sort_title_short
    },
)

@Composable
private fun AlbumSort.menuLabel(): String = stringResource(
    when (this) {
        AlbumSort.SERVER_DEFAULT -> R.string.album_sort_server_default
        AlbumSort.YEAR_ASCENDING -> R.string.album_sort_year_ascending
        AlbumSort.YEAR_DESCENDING -> R.string.album_sort_year_descending
        AlbumSort.ALBUM_ARTIST -> R.string.album_sort_album_artist_short
        AlbumSort.TITLE -> R.string.album_sort_title_short
    },
)

@Composable
private fun AlbumSort.explanation(): String? = when (this) {
    AlbumSort.SERVER_DEFAULT -> stringResource(R.string.album_sort_server_default_explanation)
    AlbumSort.TITLE -> stringResource(R.string.album_sort_title_explanation)
    else -> null
}

@Composable
internal fun AlbumDetailScreen(
    state: LibraryUiState,
    modifier: Modifier = Modifier,
    pageKey: BrowsePageKey,
    initialViewState: BrowseViewState,
    onSaveBrowseViewState: (BrowsePageKey, BrowseViewState) -> Unit,
    onResolveAlbumArtwork: (BrowsePageKey, Int) -> Unit,
    onPlay: (MediaEntry) -> Unit,
    onQueue: (MediaEntry) -> Unit,
    onPlayAll: (List<MediaEntry>) -> Unit,
    onShufflePlay: (List<MediaEntry>) -> Unit,
    onQueueAll: (List<MediaEntry>) -> Unit,
    bottomContentPadding: Dp,
) {
    val topInset = LocalContentTopInset.current
    val tracks = remember(state.entries) { state.entries.filterNot { it.isContainer } }
    val representativeTrack = tracks.firstOrNull()
    val currentLocation = state.path.lastOrNull()
    val title = currentLocation?.title ?: representativeTrack?.album.orEmpty()
    val resolvedArtworkUri = state.albumArtwork
        ?.takeIf { it.pageKey == pageKey }
        ?.displayUri
    val headerArtworkEntry = currentLocation?.let { location ->
        MediaEntry(
            id = location.id,
            parentId = state.path.getOrNull(state.path.lastIndex - 1)?.id.orEmpty(),
            title = title,
            creator = location.albumArtist.orEmpty(),
            albumArtist = location.albumArtist.orEmpty(),
            year = location.year,
            artworkUri = resolvedArtworkUri
                ?: selectThumbnailArtworkUri(location.artworkCandidates, location.artworkUri)
                ?: representativeTrack?.thumbnailArtworkUri,
            isContainer = true,
            isAlbum = true,
        )
    } ?: representativeTrack?.copy(
        isContainer = true,
        isAlbum = true,
    )
    var showFullScreenArtwork by rememberSaveable(pageKey) { mutableStateOf(false) }
    if (showFullScreenArtwork) {
        headerArtworkEntry?.artworkUri?.let { uri ->
            FullScreenArtwork(uri = uri, title = title, onDismiss = { showFullScreenArtwork = false })
        }
    }
    val artists = currentLocation?.albumArtist.orEmpty().ifBlank {
        tracks.map { it.creator }.filter { it.isNotBlank() }.distinct().take(2).joinToString(" · ")
    }
    val trackCount = tracks.size
    val listState = rememberLazyListState(
        // The lazy state only consumes its initial position once per page.
        initialFirstVisibleItemIndex = remember(pageKey) {
            initialBrowseItemIndex(tracks, initialViewState, ALBUM_DETAIL_HEADER_COUNT)
        },
        initialFirstVisibleItemScrollOffset = initialViewState.scrollOffset.coerceAtLeast(0),
    )
    val summaryScrollState = rememberScrollState()

    val isCurrentPage = LocalLibraryPageMotion.current?.isCurrentPage != false
    val trackReveal = animateFloatAsState(
        targetValue = if (state.browseLoadStatus == BrowseLoadStatus.LOADED) 1f else 0f,
        animationSpec = tween(240),
        label = "album-loaded-tracks",
    )
    DisposableEffect(pageKey, listState, isCurrentPage) {
        onDispose {
            if (isCurrentPage) {
                val anchorKey = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == listState.firstVisibleItemIndex }
                    ?.key as? String
                onSaveBrowseViewState(
                    pageKey,
                    initialViewState.copy(
                        anchorEntryKey = anchorKey?.takeIf { it.startsWith(MEDIA_ENTRY_KEY_PREFIX) },
                        fallbackItemIndex = listState.firstVisibleItemIndex,
                        scrollOffset = listState.firstVisibleItemScrollOffset,
                    ),
                )
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        // Measure the actual content area after navigation and system insets.
        val usableHeight = (maxHeight - topInset).coerceAtLeast(0.dp)
        val twoPane = maxWidth >= AlbumDetailTwoPaneMinWidth && (
            maxWidth >= usableHeight * ALBUM_DETAIL_TWO_PANE_MIN_ASPECT_RATIO ||
                (maxWidth >= AlbumDetailLargeTwoPaneMinWidth &&
                    maxWidth >= usableHeight * ALBUM_DETAIL_LARGE_TWO_PANE_MIN_ASPECT_RATIO)
            )
        // Leave room for the loading indicator below the summary on the first phone frame.
        val loadingInset = if (state.isBrowsing && !twoPane) 64.dp else 0.dp
        val summaryAvailableHeight = (usableHeight - 24.dp - bottomContentPadding - loadingInset).coerceAtLeast(0.dp)
        val compactActions = twoPane && summaryAvailableHeight <
            AlbumDetailFloatingActionHeight + AlbumDetailFloatingActionGap + AlbumDetailTrackMinimumHeight
        val compactActionProgress by animateFloatAsState(
            targetValue = if (compactActions) 1f else 0f,
            animationSpec = tween(MINI_PLAYER_MOTION_DURATION_MILLIS, easing = MiniPlayerMotionEasing),
            label = "album-compact-actions",
        )
        val floatingActionHeight = lerp(
            AlbumDetailFloatingActionHeight,
            AlbumDetailCompactPlayActionSize,
            compactActionProgress,
        )
        val compactActionInset = (AlbumDetailCompactPlayActionSize + AlbumDetailFloatingActionGap) * compactActionProgress
        val sideActionInset = (AlbumDetailFloatingActionSize + AlbumDetailFloatingActionGap) * (1f - compactActionProgress)
        val albumSummary: @Composable () -> Unit = {
            AlbumDetailSummary(
                entry = headerArtworkEntry,
                pageKey = pageKey,
                title = title,
                artists = artists,
                trackCount = trackCount,
                entries = state.entries,
                browseLoadStatus = state.browseLoadStatus,
                artworkRecoveryGeneration = state.artworkRecoveryGeneration,
                placeholderArtworkUri = currentLocation?.let { location ->
                    selectThumbnailArtworkUri(location.artworkCandidates, location.artworkUri)
                },
                availableHeight = summaryAvailableHeight,
                twoPane = twoPane,
                onResolveAlbumArtwork = onResolveAlbumArtwork,
                onOpenArtwork = { showFullScreenArtwork = true },
            )
        }
        Row(Modifier.fillMaxSize()) {
            if (twoPane) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(0.4f)
                        .fillMaxHeight()
                        .protectTopEdge(summaryScrollState, 24.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(summaryScrollState)
                            .heightIn(min = maxHeight)
                            .padding(start = 20.dp, top = topInset + 24.dp, end = 12.dp, bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        albumSummary()
                    }
                }
            }
            val trackList: @Composable (Boolean, Modifier) -> Unit = { centerTracks, listModifier ->
                val overflowProgress by animateFloatAsState(
                    targetValue = if (centerTracks) 0f else 1f,
                    animationSpec = tween(MINI_PLAYER_MOTION_DURATION_MILLIS, easing = MiniPlayerMotionEasing),
                    label = "album-track-overflow",
                )
                LazyColumn(
                    state = listState,
                    modifier = listModifier.protectTopEdge(listState).testTag("album-detail-tracks"),
                    contentPadding = PaddingValues(
                        start = if (twoPane) 12.dp else 20.dp,
                        // The zero-height header still contributes one item spacing.
                        top = topInset + if (twoPane) 24.dp - AlbumDetailTrackSpacing * (1f - overflowProgress) else 24.dp,
                        end = 20.dp + if (twoPane) sideActionInset * (1f - overflowProgress) else 0.dp,
                        // The last row can move completely above the floating actions.
                        bottom = bottomContentPadding + if (twoPane) {
                            lerp(compactActionInset, floatingActionHeight + AlbumDetailFloatingActionGap, overflowProgress)
                        } else {
                            0.dp
                        },
                    ),
                    verticalArrangement = if (centerTracks) {
                        Arrangement.spacedBy(AlbumDetailTrackSpacing, Alignment.CenterVertically)
                    } else {
                        Arrangement.spacedBy(AlbumDetailTrackSpacing)
                    },
                ) {
                    // Keep one header in both layouts so saved track indices remain valid.
                    item(key = "album-detail-header", contentType = "header") {
                        if (!twoPane) {
                            Column {
                                albumSummary()
                                Spacer(Modifier.height(14.dp))
                                if (state.isBrowsing) {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        LoadingPanel(stringResource(R.string.loading_music_content), showLabel = false)
                                    }
                                } else {
                                    AlbumPlaybackActions(
                                        tracks = tracks,
                                        enabled = trackCount > 0,
                                        onPlayAll = onPlayAll,
                                        onShufflePlay = onShufflePlay,
                                        onQueueAll = onQueueAll,
                                    )
                                }
                            }
                        }
                    }
                    if (state.browseLoadStatus == BrowseLoadStatus.FAILED) {
                        item(key = "album-detail-error", contentType = "error") {
                            EmptyPanel(
                                icon = Icons.Rounded.MusicNote,
                                title = stringResource(R.string.library_load_failed_title),
                                body = stringResource(R.string.library_load_failed_body),
                            )
                        }
                    } else if (state.browseLoadStatus == BrowseLoadStatus.LOADED && trackCount == 0) {
                        item(key = "album-detail-empty", contentType = "empty") {
                            EmptyPanel(
                                icon = Icons.Rounded.MusicNote,
                                title = stringResource(R.string.album_no_playable_tracks_title),
                                body = stringResource(R.string.album_no_playable_tracks_body),
                            )
                        }
                    }
                    itemsIndexed(
                        items = tracks,
                        key = { _, item -> mediaEntryKey(item) },
                        contentType = { _, _ -> "track" },
                    ) { index, track ->
                        TrackCollectionRow(
                            track = track,
                            number = index + 1,
                            isPlaying = state.isPlaying(track),
                            onPlay = { onPlay(track) },
                            onQueue = { onQueue(track) },
                            modifier = Modifier
                                .albumDetailEnter(delayMillis = 150 + index.coerceAtMost(4) * 20)
                                .graphicsLayer {
                                    alpha = trackReveal.value
                                    translationY = (1f - trackReveal.value) * 10.dp.toPx()
                                },
                        )
                    }
                }
            }
            if (twoPane) {
                Box(Modifier.weight(0.6f).fillMaxHeight()) {
                    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
                        val availableHeight = (constraints.maxHeight - topInset.roundToPx() - 24.dp.roundToPx() -
                            bottomContentPadding.roundToPx() - compactActionInset.roundToPx()).coerceAtLeast(0)
                        // Each row contains a 24 dp icon and 10 dp of vertical padding on both sides.
                        // Skip the measurement entirely when even these minimum heights cannot fit.
                        val minimumRowHeight = 24.dp.roundToPx() + 2 * 10.dp.roundToPx()
                        val minimumContentHeight = trackCount.toLong() * minimumRowHeight +
                            (trackCount - 1).coerceAtLeast(0).toLong() * AlbumDetailTrackSpacing.roundToPx()
                        val centerTracks = if (trackCount > 0 && minimumContentHeight <= availableHeight) {
                            val reservedWidth = 12.dp.roundToPx() + 20.dp.roundToPx() + sideActionInset.roundToPx()
                            val trackWidth = (constraints.maxWidth - reservedWidth).coerceAtLeast(0)
                            // Measure only a potentially short list before composing the visible list, so
                            // restored scroll positions and large-font row heights are handled on the first frame.
                            val measuredTracks = subcompose("track-measurement") {
                                Column(
                                    modifier = Modifier.clearAndSetSemantics { },
                                    verticalArrangement = Arrangement.spacedBy(AlbumDetailTrackSpacing),
                                ) {
                                    tracks.forEachIndexed { index, track ->
                                        TrackCollectionRow(
                                            track = track,
                                            number = index + 1,
                                            isPlaying = state.isPlaying(track),
                                            onPlay = {},
                                            onQueue = {},
                                            animateHighlight = false,
                                        )
                                    }
                                }
                            }.single().measure(Constraints.fixedWidth(trackWidth))
                            measuredTracks.height <= availableHeight
                        } else {
                            false
                        }
                        val list = subcompose("track-list") {
                            trackList(centerTracks, Modifier.fillMaxSize())
                        }.single().measure(constraints)
                        layout(list.width, list.height) { list.placeRelative(0, 0) }
                    }
                    if (state.isBrowsing) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(top = topInset, bottom = bottomContentPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingPanel(stringResource(R.string.loading_music_content), showLabel = false)
                        }
                    }
                }
            } else {
                trackList(false, Modifier.weight(1f).fillMaxHeight())
            }
        }
        if (twoPane && !state.isBrowsing) {
            AlbumFloatingPlaybackActions(
                tracks = tracks,
                enabled = !state.isBrowsing && trackCount > 0,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onQueueAll = onQueueAll,
                compactProgress = compactActionProgress,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = AlbumDetailFloatingActionEndMargin, bottom = bottomContentPadding),
            )
        }
    }
}

@Composable
private fun AlbumDetailSummary(
    entry: MediaEntry?,
    pageKey: BrowsePageKey,
    title: String,
    artists: String,
    trackCount: Int,
    entries: List<MediaEntry>,
    browseLoadStatus: BrowseLoadStatus,
    artworkRecoveryGeneration: Long,
    placeholderArtworkUri: String?,
    availableHeight: Dp,
    twoPane: Boolean,
    onResolveAlbumArtwork: (BrowsePageKey, Int) -> Unit,
    onOpenArtwork: () -> Unit,
) {
    val openArtworkLabel = stringResource(R.string.open_full_screen_artwork)
    val motion = LocalLibraryPageMotion.current
    val artworkCanResolve = motion == null || (motion.isCurrentPage && motion.isSettled)
    val textMeasurer = rememberTextMeasurer()
    val titleStyle = MaterialTheme.typography.headlineSmall
    val artistStyle = MaterialTheme.typography.bodyLarge
    val countStyle = MaterialTheme.typography.labelLarge
    val trackCountLabel = if (browseLoadStatus == BrowseLoadStatus.LOADED) {
        pluralStringResource(R.plurals.track_count, trackCount, trackCount)
    } else {
        null
    }
    SubcomposeLayout(
        modifier = Modifier.fillMaxWidth().testTag("album-detail-summary"),
    ) { constraints ->
        val textConstraints = Constraints(maxWidth = constraints.maxWidth)
        // Interpolate the compact spacing so a changing player inset cannot make the cover jump.
        val expandedSpacing = ((availableHeight - 300.dp) / 40.dp).coerceIn(0f, 1f)
        val artworkGap = lerp(8.dp, 16.dp, expandedSpacing).roundToPx()
        val artistGap = lerp(4.dp, 6.dp, expandedSpacing).roundToPx()
        val countGap = lerp(4.dp, 8.dp, expandedSpacing).roundToPx()
        val availableHeightPx = availableHeight.roundToPx().coerceAtLeast(0)
        val minimumCoverSize = if (twoPane && entry != null) {
            minOf(32.dp.roundToPx(), availableHeightPx / 4)
        } else {
            0
        }
        fun TextStyle.scaledForSummary(scale: Float): TextStyle = if (scale == 1f) this else copy(
            fontSize = fontSize * scale,
            lineHeight = lineHeight * scale,
        )
        val textScale = if (twoPane && entry != null) {
            val textBudget = availableHeightPx - artworkGap - minimumCoverSize
            // Keep the full title and metadata visible if shrinking the artwork alone is insufficient.
            floatArrayOf(1f, .9f, .8f, .7f, .6f).firstOrNull { scale ->
                val titleHeight = textMeasurer.measure(
                    title,
                    style = titleStyle.scaledForSummary(scale),
                    constraints = textConstraints,
                ).size.height
                val artistHeight = if (artists.isNotBlank()) {
                    artistGap + textMeasurer.measure(
                        artists,
                        style = artistStyle.scaledForSummary(scale),
                        constraints = textConstraints,
                    ).size.height
                } else {
                    0
                }
                val countHeight = trackCountLabel?.let {
                    countGap + textMeasurer.measure(
                        it,
                        style = countStyle.scaledForSummary(scale),
                        constraints = textConstraints,
                    ).size.height
                } ?: 0
                titleHeight + artistHeight + countHeight <= textBudget
            } ?: .6f
        } else {
            1f
        }
        val titleText = subcompose("title") {
            Text(
                title,
                modifier = Modifier.fillMaxWidth().testTag("album-detail-title").albumDetailEnter(),
                style = titleStyle.scaledForSummary(textScale),
                textAlign = TextAlign.Center,
            )
        }.single().measure(textConstraints)
        val artistText = if (artists.isNotBlank()) {
            subcompose("artist") {
                Text(
                    artists,
                    modifier = Modifier.fillMaxWidth().testTag("album-detail-artist").albumDetailEnter(),
                    style = artistStyle.scaledForSummary(textScale),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }.single().measure(textConstraints)
        } else {
            null
        }
        val countText = trackCountLabel?.let { label ->
            subcompose("count") {
                Text(
                    label,
                    modifier = Modifier.fillMaxWidth().testTag("album-detail-count").albumDetailEnter(),
                    style = countStyle.scaledForSummary(textScale),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }.single().measure(textConstraints)
        }

        val textHeight = titleText.height + (artistText?.let { artistGap + it.height } ?: 0) +
            (countText?.let { countGap + it.height } ?: 0)
        // In a scrolling single-pane page, the artist and count may continue below the viewport.
        // The cover and title should still fit above the mini player on the first frame.
        val reservedTextHeight = if (twoPane ||
            availableHeightPx >= artworkGap + textHeight + 48.dp.roundToPx()
        ) {
            textHeight
        } else {
            titleText.height
        }
        val artworkSizePx = if (entry != null) {
            val fallbackCoverSize = if (twoPane && textHeight + artworkGap >= availableHeightPx) {
                minOf(16.dp.roundToPx(), availableHeightPx / 4)
            } else {
                0
            }
            minOf(
                constraints.maxWidth,
                LargeSquareContentMaxSize.roundToPx(),
                (availableHeightPx - artworkGap - reservedTextHeight).coerceAtLeast(fallbackCoverSize),
            )
        } else {
            0
        }
        val artwork = if (entry != null && artworkSizePx > 0) {
            subcompose("artwork") {
                // Keep one image request while the available height is changing, then resolve
                // the final size once. This also prevents a new decode on every animation frame.
                var requestSizePx by remember(pageKey) { mutableIntStateOf(artworkSizePx) }
                LaunchedEffect(artworkSizePx) {
                    delay(ALBUM_ARTWORK_RESIZE_SETTLE_MILLIS)
                    requestSizePx = artworkSizePx
                }
                LaunchedEffect(pageKey, requestSizePx, entries, browseLoadStatus, artworkCanResolve, artworkRecoveryGeneration) {
                    // Keep the original thumbnail through the flight, then resolve the large cover.
                    if (artworkCanResolve && browseLoadStatus == BrowseLoadStatus.LOADED) {
                        onResolveAlbumArtwork(pageKey, requestSizePx)
                    }
                }
                ArtworkTile(
                    entry = entry,
                    modifier = Modifier.testTag("album-detail-cover").pointerInput(entry.artworkUri) {
                        detectTapGestures(onDoubleTap = {
                            if (!entry.artworkUri.isNullOrBlank()) onOpenArtwork()
                        })
                    }.semantics {
                        onClick(label = openArtworkLabel) {
                            if (!entry.artworkUri.isNullOrBlank()) {
                                onOpenArtwork()
                                true
                            } else {
                                false
                            }
                        }
                    },
                    size = artworkSizePx.toDp(),
                    imageIdentity = pageKey,
                    requestSizePx = requestSizePx,
                    useCachedAlbumThumbnailAsPlaceholder = true,
                    preferThumbnailSource = false,
                    placeholderArtworkUri = placeholderArtworkUri,
                    recoveryGeneration = artworkRecoveryGeneration,
                    filterQuality = FilterQuality.High,
                    albumTransitionKey = pageKey,
                    useCachedThumbnailDuringFlight = motion?.navigation?.opening == true &&
                        motion.isCurrentPage && !motion.isSettled,
                )
            }.single().measure(Constraints.fixed(artworkSizePx, artworkSizePx))
        } else {
            null
        }
        val contentHeight = artworkSizePx + artworkGap + textHeight
        layout(constraints.maxWidth, contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            artwork?.placeRelative((constraints.maxWidth - artwork.width) / 2, 0)
            var y = artworkSizePx + artworkGap
            titleText.placeRelative(0, y)
            y += titleText.height
            artistText?.let {
                y += artistGap
                it.placeRelative(0, y)
                y += it.height
            }
            countText?.placeRelative(0, y + countGap)
        }
    }
}

@Composable
private fun AlbumPlaybackActions(
    tracks: List<MediaEntry>,
    enabled: Boolean,
    onPlayAll: (List<MediaEntry>) -> Unit,
    onShufflePlay: (List<MediaEntry>) -> Unit,
    onQueueAll: (List<MediaEntry>) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("album-detail-actions").albumDetailEnter(130),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalButton(
            onClick = { onPlayAll(tracks) },
            enabled = enabled,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 6.dp),
        ) {
            Icon(Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.play_all))
        }
        OutlinedButton(
            onClick = { onShufflePlay(tracks) },
            enabled = enabled,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 6.dp),
        ) {
            Icon(Icons.Rounded.Shuffle, null)
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.shuffle_play))
        }
        OutlinedButton(
            onClick = { onQueueAll(tracks) },
            enabled = enabled,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 6.dp),
        ) {
            Icon(Icons.Rounded.Add, null)
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.add_to_queue))
        }
    }
}

@Composable
private fun AlbumFloatingPlaybackActions(
    tracks: List<MediaEntry>,
    enabled: Boolean,
    onPlayAll: (List<MediaEntry>) -> Unit,
    onShufflePlay: (List<MediaEntry>) -> Unit,
    onQueueAll: (List<MediaEntry>) -> Unit,
    compactProgress: Float,
    modifier: Modifier = Modifier,
) {
    val secondarySize = lerp(AlbumDetailSecondaryActionSize, AlbumDetailCompactActionSize, compactProgress)
    val playSize = lerp(AlbumDetailFloatingActionSize, AlbumDetailCompactPlayActionSize, compactProgress)
    val buttons: @Composable () -> Unit = {
        FilledTonalIconButton(
            onClick = { onShufflePlay(tracks) },
            enabled = enabled,
            modifier = Modifier.size(secondarySize)
                .shadow(if (enabled) 6.dp else 0.dp, CircleShape).testTag("album-action-shuffle"),
        ) {
            Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle_play))
        }
        FilledTonalIconButton(
            onClick = { onQueueAll(tracks) },
            enabled = enabled,
            modifier = Modifier.size(secondarySize)
                .shadow(if (enabled) 6.dp else 0.dp, CircleShape).testTag("album-action-queue-all"),
        ) {
            Icon(Icons.Rounded.Add, stringResource(R.string.add_to_queue))
        }
        FilledIconButton(
            onClick = { onPlayAll(tracks) },
            enabled = enabled,
            modifier = Modifier.size(playSize)
                .shadow(if (enabled) 6.dp else 0.dp, CircleShape)
                .testTag("album-action-play-all"),
        ) {
            Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play_all), Modifier.size(28.dp))
        }
    }
    val actionModifier = modifier.testTag("album-detail-floating-actions").albumDetailEnter(130)
    Layout(content = buttons, modifier = actionModifier) { measurables, constraints ->
        val secondary = secondarySize.roundToPx()
        val play = playSize.roundToPx()
        val verticalGap = AlbumDetailFloatingActionSpacing.roundToPx()
        val horizontalGap = AlbumDetailCompactActionSpacing.roundToPx()
        val sizes = listOf(secondary, secondary, play)
        val placeables = measurables.mapIndexed { index, measurable ->
            measurable.measure(Constraints.fixed(sizes[index], sizes[index]))
        }
        val verticalHeight = secondary * 2 + play + verticalGap * 2
        val horizontalWidth = secondary * 2 + play + horizontalGap * 2
        fun interpolate(start: Int, end: Int): Int = (start + (end - start) * compactProgress).roundToInt()
        val width = constraints.constrainWidth(interpolate(play, horizontalWidth))
        val height = constraints.constrainHeight(interpolate(verticalHeight, play))
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val verticalX = (play - sizes[index]) / 2
                val verticalY = index * (secondary + verticalGap)
                val horizontalX = index * (secondary + horizontalGap)
                val horizontalY = (play - sizes[index]) / 2
                placeable.placeRelative(
                    interpolate(verticalX, horizontalX),
                    interpolate(verticalY, horizontalY),
                )
            }
        }
    }
}

@Composable
private fun TrackCollectionRow(
    track: MediaEntry,
    number: Int,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
    animateHighlight: Boolean = true,
) {
    val targetContentColor = if (isPlaying) MaterialTheme.colorScheme.onPrimaryContainer else LocalContentColor.current
    val targetSupportingColor = if (isPlaying) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val colorAnimation = tween<Color>(
        durationMillis = if (isPlaying) MINI_PLAYER_MOTION_DURATION_MILLIS else TRACK_HIGHLIGHT_FADE_DURATION_MILLIS,
        easing = MiniPlayerMotionEasing,
    )
    val contentColor = if (animateHighlight) {
        animateColorAsState(targetContentColor, colorAnimation, label = "track-content-color").value
    } else {
        targetContentColor
    }
    val supportingContentColor = if (animateHighlight) {
        animateColorAsState(targetSupportingColor, colorAnimation, label = "track-supporting-color").value
    } else {
        targetSupportingColor
    }
    val highlight = if (animateHighlight) {
        trackHighlightModifier(mediaEntryKey(track), isPlaying, MaterialTheme.colorScheme.primaryContainer)
    } else {
        Modifier
    }
    val testTag = if (animateHighlight) Modifier.testTag("album-track-${track.id}") else Modifier
    Surface(
        modifier = modifier.fillMaxWidth().then(testTag).clickable(onClick = onPlay),
        color = Color.Transparent,
        contentColor = contentColor,
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = highlight.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                if (isPlaying) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        stringResource(R.string.playing),
                        tint = supportingContentColor,
                    )
                } else {
                    Text(number.toString(), color = supportingContentColor)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    track.creator.ifBlank { track.album.ifBlank { stringResource(R.string.unknown_artist) } },
                    style = MaterialTheme.typography.bodySmall,
                    color = supportingContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                track.duration?.let { formatPlaybackTime(LsMusicViewModel.parseTimeMs(it)) } ?: "--:--",
                style = MaterialTheme.typography.labelMedium,
                color = supportingContentColor,
            )
            IconButton(onClick = onQueue) { Icon(Icons.Rounded.Add, stringResource(R.string.add_to_queue)) }
        }
    }
}

@Composable
private fun trackHighlightModifier(trackKey: String, isPlaying: Boolean, highlightColor: Color): Modifier {
    // A row first composed for an already-playing track should show its settled state.
    val reveal = remember(trackKey) { Animatable(if (isPlaying) 1f else 0f) }
    val opacity = remember(trackKey) { Animatable(if (isPlaying) 1f else 0f) }
    LaunchedEffect(isPlaying, reveal, opacity) {
        if (isPlaying) {
            if (reveal.value == 0f) opacity.snapTo(1f)
            coroutineScope {
                if (opacity.value < 1f) {
                    launch {
                        opacity.animateTo(
                            1f,
                            tween(TRACK_HIGHLIGHT_RECOVER_DURATION_MILLIS, easing = MiniPlayerMotionEasing),
                        )
                    }
                }
                if (reveal.value < 1f) {
                    launch {
                        reveal.animateTo(
                            1f,
                            tween(TRACK_HIGHLIGHT_SWEEP_DURATION_MILLIS, easing = MiniPlayerMotionEasing),
                        )
                    }
                }
            }
        } else {
            if (opacity.value > 0f) {
                opacity.animateTo(
                    0f,
                    tween(TRACK_HIGHLIGHT_FADE_DURATION_MILLIS, easing = MiniPlayerMotionEasing),
                )
            }
            reveal.snapTo(0f)
        }
    }
    val glowColor = lerpColor(highlightColor, Color.White, 0.14f)
    return Modifier.drawWithContent {
        val progress = reveal.value.coerceIn(0f, 1f)
        val alpha = opacity.value.coerceIn(0f, 1f)
        if (progress > 0f && alpha > 0f) {
            val base = highlightColor.copy(alpha = highlightColor.alpha * alpha)
            if (progress >= 1f) {
                drawRect(base)
            } else {
                // Keep the sweep in row-local coordinates so it follows layout and scroll motion.
                val edgeWidth = size.width * TRACK_HIGHLIGHT_EDGE_WIDTH
                val edgeStart = (size.width + edgeWidth) * progress - edgeWidth
                val edgeEnd = edgeStart + edgeWidth
                val filledWidth = edgeStart.coerceIn(0f, size.width)
                val leftToRight = layoutDirection == LayoutDirection.Ltr
                if (filledWidth > 0f) {
                    drawRect(
                        color = base,
                        topLeft = Offset(if (leftToRight) 0f else size.width - filledWidth, 0f),
                        size = Size(filledWidth, size.height),
                    )
                }
                drawRect(
                    brush = Brush.linearGradient(
                        0f to base,
                        0.44f to base,
                        0.67f to glowColor.copy(alpha = glowColor.alpha * alpha),
                        1f to highlightColor.copy(alpha = 0f),
                        start = Offset(if (leftToRight) edgeStart else size.width - edgeStart, 0f),
                        end = Offset(if (leftToRight) edgeEnd else size.width - edgeEnd, 0f),
                    ),
                )
            }
        }
        drawContent()
    }
}

@Composable
internal fun DeviceStrip(
    state: LsMusicUiState,
    onSelectServer: (String) -> Unit,
    onSelectRenderer: (String) -> Unit,
    onSelectSystemAudio: () -> Unit = {},
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = RoundedCornerShape(30.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DevicePicker(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.music_from),
                icon = Icons.Rounded.LibraryMusic,
                devices = state.servers,
                selectedId = state.selectedServerId,
                rememberedDevice = state.rememberedServer,
                rememberedLabel = stringResource(R.string.last_used_library),
                isSearching = state.isSearching,
                emptyLabel = stringResource(R.string.no_library_found),
                onSelected = onSelectServer,
                systemAudioSelected = state.usesSystemAudio.takeIf { state.preferences.systemAudioEnabled },
                onSelectSystemAudio = onSelectSystemAudio,
            )
            DevicePicker(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.play_to),
                icon = Icons.Rounded.Speaker,
                devices = state.renderers,
                selectedId = state.selectedRendererId,
                rememberedDevice = state.rememberedRenderer,
                rememberedLabel = stringResource(R.string.last_used_player),
                isSearching = state.isSearching,
                emptyLabel = stringResource(R.string.choose_player),
                onSelected = onSelectRenderer,
            )
        }
    }
}

@Composable
private fun DevicePicker(
    label: String,
    icon: ImageVector,
    devices: List<DlnaDevice>,
    selectedId: String?,
    rememberedDevice: DlnaDevice?,
    rememberedLabel: String,
    isSearching: Boolean,
    emptyLabel: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    systemAudioSelected: Boolean? = null,
    onSelectSystemAudio: () -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = devices.firstOrNull { it.id == selectedId }
    val rememberedSelection = rememberedDevice?.takeIf { it.id == selectedId }
    val selectedName = when {
        systemAudioSelected == true -> stringResource(R.string.system_audio)
        selected?.id == LsMusicViewModel.LOCAL_RENDERER_ID -> stringResource(R.string.local_player_name)
        !selected?.name.isNullOrBlank() -> selected?.name
        rememberedSelection?.id == LsMusicViewModel.LOCAL_RENDERER_ID -> stringResource(R.string.local_player_name)
        !rememberedSelection?.name.isNullOrBlank() -> rememberedSelection?.name
        rememberedSelection != null -> rememberedLabel
        else -> emptyLabel
    }
    val connectionStatus = when {
        systemAudioSelected == true || selected != null || rememberedSelection == null -> null
        isSearching -> stringResource(R.string.connecting)
        else -> stringResource(R.string.currently_unavailable)
    }
    Box(modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth().clickable(enabled = devices.isNotEmpty() || systemAudioSelected != null) { expanded = true },
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = .7f),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOfNotNull(selectedName, connectionStatus).joinToString(" · "),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp))
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (systemAudioSelected != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.system_audio)) },
                    onClick = { expanded = false; onSelectSystemAudio() },
                )
            }
            devices.forEach { device ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(if (device.id == LsMusicViewModel.LOCAL_RENDERER_ID) stringResource(R.string.local_player_name) else device.name)
                            val detail = if (device.id == LsMusicViewModel.LOCAL_RENDERER_ID) {
                                stringResource(R.string.local_player_model)
                            } else {
                                listOf(device.manufacturer, device.model).filter { it.isNotBlank() }.joinToString(" · ")
                            }
                            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelected(device.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun Breadcrumbs(
    path: List<BrowseLocation>,
    onNavigateTo: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        path.forEachIndexed { index, location ->
            if (index > 0) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
            AssistChip(
                onClick = { onNavigateTo(index) },
                label = { Text(location.title ?: stringResource(R.string.library_root)) },
            )
        }
    }
}

@Composable
private fun MediaGridCard(
    entry: MediaEntry,
    gallerySize: GallerySize,
    artworkRequestSizePx: Int,
    artworkRecoveryGeneration: Long,
    onOpen: () -> Unit,
    onQueue: () -> Unit,
    albumTransitionKey: BrowsePageKey? = null,
    thumbnailResolver: AlbumThumbnailResolver? = null,
) {
    val pageMotion = LocalLibraryPageMotion.current
    val cardCornerRadius = when (gallerySize) {
        GallerySize.COMPACT -> 16.dp
        GallerySize.STANDARD -> 21.dp
        GallerySize.LARGE -> 26.dp
    }
    val artworkCornerRadius = if (entry.isContainer) AlbumArtworkCornerRadius else when (gallerySize) {
        GallerySize.COMPACT -> 9.dp
        GallerySize.STANDARD -> 12.dp
        GallerySize.LARGE -> 16.dp
    }
    val titleStyle = when (gallerySize) {
        GallerySize.COMPACT -> MaterialTheme.typography.bodySmall
        GallerySize.STANDARD -> MaterialTheme.typography.bodyMedium
        GallerySize.LARGE -> MaterialTheme.typography.titleMedium
    }
    val detailStyle = when (gallerySize) {
        GallerySize.COMPACT -> MaterialTheme.typography.labelSmall.copy(
            fontSize = MaterialTheme.typography.labelSmall.fontSize * .9f,
        )
        GallerySize.STANDARD -> MaterialTheme.typography.labelSmall
        GallerySize.LARGE -> MaterialTheme.typography.bodySmall
    }
    val titleMinHeight = when (gallerySize) {
        GallerySize.COMPACT -> 32.dp
        GallerySize.STANDARD -> 40.dp
        GallerySize.LARGE -> 48.dp
    }
    val horizontalPadding = when (gallerySize) {
        GallerySize.COMPACT -> 9.dp
        GallerySize.STANDARD -> 12.dp
        GallerySize.LARGE -> 14.dp
    }
    val verticalPadding = when (gallerySize) {
        GallerySize.COMPACT -> 8.dp
        GallerySize.STANDARD -> 10.dp
        GallerySize.LARGE -> 12.dp
    }
    Card(
        modifier = Modifier.fillMaxWidth().testTag("library-card:${entry.id}").then(
            if (entry.isContainer) Modifier.pressableNavigationClick(
                enabled = pageMotion?.isCurrentPage != false,
                onRelease = { scale -> albumTransitionKey?.let { pageMotion?.handoff?.capture(it, scale) } },
                onAbandon = { albumTransitionKey?.let { pageMotion?.handoff?.clear(it) } },
                onClick = onOpen,
            ) else Modifier.clickable(onClick = onOpen),
        ),
        // The card must not clip the cover to a different radius at the start or end of a flight.
        shape = if (entry.isContainer) RoundedCornerShape(
            topStart = AlbumArtworkCornerRadius,
            topEnd = AlbumArtworkCornerRadius,
            bottomStart = cardCornerRadius,
            bottomEnd = cardCornerRadius,
        ) else RoundedCornerShape(cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        ArtworkTile(
            entry = entry,
            size = null,
            requestSizePx = artworkRequestSizePx,
            recoveryGeneration = artworkRecoveryGeneration,
            cornerRadius = artworkCornerRadius,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).testTag("library-cover:${entry.id}"),
            albumTransitionKey = albumTransitionKey,
            thumbnailResolver = thumbnailResolver,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                start = horizontalPadding,
                top = verticalPadding,
                end = if (entry.isContainer) horizontalPadding else 8.dp,
                bottom = verticalPadding,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    modifier = Modifier.heightIn(min = titleMinHeight),
                    style = titleStyle,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    when {
                        entry.isAlbum -> albumDetails(entry)
                        entry.isContainer && entry.childCount != null ->
                            pluralStringResource(R.plurals.directory_item_count, entry.childCount, entry.childCount)
                        entry.creator.isNotBlank() -> entry.creator
                        entry.album.isNotBlank() -> entry.album
                        entry.isContainer -> stringResource(R.string.folder)
                        else -> entry.duration ?: stringResource(R.string.audio)
                    },
                    style = detailStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!entry.isContainer) {
                IconButton(onClick = onQueue) { Icon(Icons.Rounded.Add, stringResource(R.string.add_to_queue)) }
            }
        }
    }
}

@Composable
private fun MediaEntryRow(
    entry: MediaEntry,
    emphasized: Boolean,
    artworkRecoveryGeneration: Long,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onQueue: () -> Unit,
    albumTransitionKey: BrowsePageKey? = null,
    thumbnailResolver: AlbumThumbnailResolver? = null,
) {
    val pageMotion = LocalLibraryPageMotion.current
    val background = if (emphasized) MaterialTheme.colorScheme.tertiaryContainer
    else MaterialTheme.colorScheme.surfaceContainer
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("library-card:${entry.id}").then(
            if (entry.isContainer) Modifier.pressableNavigationClick(
                enabled = pageMotion?.isCurrentPage != false,
                onRelease = { scale -> albumTransitionKey?.let { pageMotion?.handoff?.capture(it, scale) } },
                onAbandon = { albumTransitionKey?.let { pageMotion?.handoff?.clear(it) } },
                onClick = onOpen,
            ) else Modifier.clickable(onClick = onOpen),
        ),
        color = background,
        shape = RoundedCornerShape(if (emphasized) 28.dp else 20.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val artworkSize = if (emphasized) 62.dp else 54.dp
            ArtworkTile(
                entry = entry,
                size = artworkSize,
                requestSizePx = with(LocalDensity.current) { artworkSize.roundToPx() },
                recoveryGeneration = artworkRecoveryGeneration,
                modifier = Modifier.testTag("library-cover:${entry.id}"),
                albumTransitionKey = albumTransitionKey,
                thumbnailResolver = thumbnailResolver,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val details = when {
                    entry.isAlbum -> albumDetails(entry)
                    entry.isContainer && entry.childCount != null ->
                        pluralStringResource(R.plurals.directory_item_count, entry.childCount, entry.childCount)
                    entry.creator.isNotBlank() && !entry.duration.isNullOrBlank() -> "${entry.creator} · ${entry.duration}"
                    entry.creator.isNotBlank() -> entry.creator
                    !entry.duration.isNullOrBlank() -> entry.duration
                    entry.isContainer -> stringResource(R.string.folder)
                    else -> entry.mimeType?.substringAfter('/')?.uppercase() ?: stringResource(R.string.audio)
                }
                Text(details, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            if (entry.isContainer) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.open))
            } else {
                IconButton(onClick = onQueue) { Icon(Icons.Rounded.Add, stringResource(R.string.add_to_queue)) }
                FilledTonalIconButton(onClick = onPlay) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play_now)) }
            }
        }
    }
}

@Composable
private fun albumDetails(entry: MediaEntry): String = listOfNotNull(
    entry.albumArtist.takeIf { it.isNotBlank() },
    entry.year?.toString(),
    entry.childCount?.let { pluralStringResource(R.plurals.track_count, it, it) },
).joinToString(" · ").ifBlank { stringResource(R.string.album) }

@Immutable
private data class QueueDisplayItem(
    val key: String,
    val stateIndex: Int,
    val entry: MediaEntry,
)

private fun queueDisplayItems(queue: List<QueueItem>): List<QueueDisplayItem> =
    queue.mapIndexed { index, item -> QueueDisplayItem(item.queueId, index, item.track) }

private data class QueueDragHandleInfo(
    val itemKey: String,
    val boundsInRoot: Rect,
    val pinnableContainer: PinnableContainer?,
)

private suspend fun PointerInputScope.detectQueueReorderGestures(
    handleAt: (Offset) -> QueueDragHandleInfo?,
    reorderState: LazyListReorderState,
    onDragStart: () -> Unit,
    onDragEnd: (String) -> Unit,
    onDragCancel: (String) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val handle = handleAt(down.position) ?: return@awaitEachGesture
        val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
        longPress.consume()
        reorderState.startDragging(handle.itemKey, handle.pinnableContainer)
        if (!reorderState.isDragging(handle.itemKey)) return@awaitEachGesture
        onDragStart()

        try {
            val completed = drag(longPress.id) { change ->
                val distance = change.position.y - change.previousPosition.y
                change.consume()
                reorderState.dragBy(distance)
            }
            if (completed) currentEvent.changes.forEach { it.consume() }
            if (completed) onDragEnd(handle.itemKey) else onDragCancel(handle.itemKey)
        } finally {
            reorderState.stopDragging()
        }
    }
}

@Composable
internal fun QueueScreen(
    state: LsMusicUiState,
    onPlay: (String) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onClear: () -> Unit,
    bottomContentPadding: Dp,
) {
    val topInset = LocalContentTopInset.current
    if (state.queue.isEmpty()) {
        CenteredStatusLayout(
            title = stringResource(R.string.queue_up_next),
            modifier = Modifier.padding(top = topInset),
            bottomContentPadding = bottomContentPadding,
            supportingContent = {
                Text(pluralStringResource(R.plurals.queue_summary, 0, 0), color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
        ) { availableHeight ->
            EmptyPanel(
                Icons.AutoMirrored.Rounded.PlaylistPlay,
                stringResource(R.string.queue_empty),
                availableHeight = availableHeight,
            )
        }
        return
    }
    var displayedQueue by remember { mutableStateOf(queueDisplayItems(state.queue)) }
    val listState = rememberLazyListState()
    val reorderState = remember(listState) {
        LazyListReorderState(listState = listState, itemIndexOffset = 1)
    }
    val dragHandles = remember { mutableMapOf<String, QueueDragHandleInfo>() }
    val listPositionInRoot = remember { mutableStateOf(Offset.Zero) }
    var suppressItemClicksUntilMs by remember { mutableLongStateOf(0L) }
    val currentDisplayedQueue by rememberUpdatedState(displayedQueue)
    val currentOnMove by rememberUpdatedState(onMove)
    reorderState.onMove = { fromIndex, toIndex ->
        displayedQueue = moveListItem(displayedQueue, fromIndex, toIndex)
    }
    val suppressQueueItemClicks = {
        suppressItemClicksUntilMs =
            SystemClock.elapsedRealtime() + QueuePostDragClickSuppressionMs
    }
    val commitQueueDrag: (String) -> Unit = { itemKey ->
        val queue = currentDisplayedQueue
        val destination = queue.indexOfFirst { it.key == itemKey }
        val draggedItem = queue.getOrNull(destination)
        if (draggedItem != null && destination != draggedItem.stateIndex) {
            currentOnMove(draggedItem.stateIndex, destination)
        }
        suppressQueueItemClicks()
    }
    LaunchedEffect(state.queue) {
        displayedQueue = queueDisplayItems(state.queue)
    }
    val density = LocalDensity.current
    val reorderEdgeSizePx = with(density) { ReorderEdgeScrollSize.toPx() }
    val reorderMaximumScrollPx = with(density) { ReorderMaximumScrollPerFrame.toPx() }

    LaunchedEffect(reorderState.draggedItemKey, reorderEdgeSizePx, reorderMaximumScrollPx) {
        while (reorderState.draggedItemKey != null) {
            withFrameNanos { }
            reorderState.scrollAtEdge(reorderEdgeSizePx, reorderMaximumScrollPx)
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .protectTopEdge(listState)
            .testTag("queue-list")
            .onGloballyPositioned { listPositionInRoot.value = it.positionInRoot() }
            .pointerInput(reorderState, dragHandles, listPositionInRoot) {
                detectQueueReorderGestures(
                    handleAt = { localPosition ->
                        val rootPosition = localPosition + listPositionInRoot.value
                        dragHandles.values.firstOrNull { it.boundsInRoot.contains(rootPosition) }
                    },
                    reorderState = reorderState,
                    onDragStart = suppressQueueItemClicks,
                    onDragEnd = commitQueueDrag,
                    onDragCancel = commitQueueDrag,
                )
            },
        contentPadding = PaddingValues(20.dp, topInset + 24.dp, 20.dp, bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = reorderState.draggedItemKey == null,
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.queue_up_next), style = MaterialTheme.typography.headlineLarge)
                    Text(pluralStringResource(R.plurals.queue_summary, state.queue.size, state.queue.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (state.queue.isNotEmpty()) FilledTonalButton(onClick = onClear) {
                    Icon(Icons.Rounded.ClearAll, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.clear))
                }
            }
        }
        itemsIndexed(displayedQueue, key = { _, item -> item.key }) { index, queueItem ->
            val item = queueItem.entry
            val dragged = reorderState.isDragging(queueItem.key)
            val pinnableContainer = LocalPinnableContainer.current
            DisposableEffect(queueItem.key) {
                onDispose { dragHandles.remove(queueItem.key) }
            }
            val playing = queueItem.key == state.currentQueueItem?.queueId
            val scale by animateFloatAsState(if (dragged) 1.025f else 1f, label = "queue-drag-scale")
            val elevation by animateDpAsState(if (dragged) 6.dp else 0.dp, label = "queue-drag-elevation")
            val normalContainerColor = if (playing) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
            val containerColor by animateColorAsState(
                if (dragged) MaterialTheme.colorScheme.secondaryContainer else normalContainerColor,
                label = "queue-drag-color",
            )
            Surface(
                modifier = reorderPlacementModifier(dragged)
                    .fillMaxWidth()
                    .testTag("queue-item-${queueItem.key}")
                    .zIndex(if (dragged) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (dragged) reorderState.draggedItemOffset else 0f
                        scaleX = scale
                        scaleY = scale
                    },
                shape = RoundedCornerShape(if (playing) 28.dp else 18.dp),
                color = containerColor,
                shadowElevation = elevation,
            ) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (SystemClock.elapsedRealtime() >= suppressItemClicksUntilMs) {
                                    onPlay(queueItem.key)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                            if (playing) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    stringResource(R.string.playing),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            } else {
                                Text("${index + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        ArtworkTile(item, 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text(item.creator.ifBlank { item.duration ?: stringResource(R.string.audio) }, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Icon(
                        Icons.Rounded.DragHandle,
                        stringResource(R.string.reorder_queue, item.title),
                        modifier = Modifier
                            .size(48.dp)
                            .reorderActions(
                                enabled = reorderState.draggedItemKey == null &&
                                    state.queue.getOrNull(index)?.queueId == queueItem.key,
                                index = index,
                                count = state.queue.size,
                                onMove = onMove,
                            )
                            .onGloballyPositioned { coordinates ->
                                dragHandles[queueItem.key] = QueueDragHandleInfo(
                                    itemKey = queueItem.key,
                                    boundsInRoot = coordinates.boundsInRoot(),
                                    pinnableContainer = pinnableContainer,
                                )
                            }
                            .padding(10.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(onClick = { onRemove(queueItem.stateIndex) }) {
                        Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.remove))
                    }
                }
            }
        }
    }
}

internal fun shouldShowLyricsBesideArtwork(widthDp: Float, heightDp: Float): Boolean {
    if (widthDp <= 0f || heightDp <= 0f) return false
    return widthDp >= LYRICS_SIDE_BY_SIDE_MIN_WIDTH_DP &&
        heightDp >= LYRICS_SIDE_BY_SIDE_MIN_HEIGHT_DP &&
        widthDp / heightDp >= LYRICS_SIDE_BY_SIDE_MIN_ASPECT_RATIO
}

private const val LYRICS_SIDE_BY_SIDE_MIN_WIDTH_DP = 720f
private const val LYRICS_SIDE_BY_SIDE_MIN_HEIGHT_DP = 560f
private const val LYRICS_SIDE_BY_SIDE_MIN_ASPECT_RATIO = 1.25f
private const val LYRICS_PANEL_TRANSITION_DURATION_MS = 320

@Composable
private fun Modifier.lyricsArtworkClick(onClickLabel: String, onClick: () -> Unit): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .94f else 1f,
        animationSpec = if (pressed) {
            tween(durationMillis = 480, easing = LinearOutSlowInEasing)
        } else {
            spring(dampingRatio = .65f, stiffness = 650f, visibilityThreshold = .0005f)
        },
        label = "lyrics-artwork-press-scale",
    )
    return clickable(
        interactionSource = interactions,
        indication = null,
        onClickLabel = onClickLabel,
        onClick = onClick,
    ).graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
internal fun NowPlayingScreen(
    state: LsMusicUiState,
    modifier: Modifier = Modifier,
    onTogglePlayback: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onSeek: (Long) -> Unit,
    onLoadLyrics: () -> Unit,
    onRetryLyrics: () -> Unit,
    horizontalContentPadding: PaddingValues? = null,
    volumeOverlay: @Composable (Modifier) -> Unit = {},
) {
    val track = state.currentTrack
    if (track == null) {
        Box(modifier.fillMaxSize()) {
            CenteredStatusLayout(title = stringResource(R.string.nav_now_playing)) { availableHeight ->
                EmptyPanel(
                    Icons.Rounded.Album,
                    stringResource(R.string.no_current_track),
                    availableHeight = availableHeight,
                )
            }
            volumeOverlay(Modifier.align(Alignment.BottomCenter))
        }
        return
    }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.preferences.lyricsEnabled) {
        if (!state.preferences.lyricsEnabled) showLyrics = false
    }
    val lyricsVisible = showLyrics && state.preferences.lyricsEnabled
    LaunchedEffect(
        lyricsVisible,
        state.playbackGeneration,
        track.id,
        state.preferences.lyricsProviderOrder,
    ) {
        if (lyricsVisible) onLoadLyrics()
    }
    // Artwork beside restored lyrics fades in with the page.
    val shareArtwork = !lyricsVisible || LocalPlayerPageMotion.current?.isCurrentPage == false
    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = maxHeight < 620.dp
        val tight = maxHeight < 440.dp
        val wide = maxWidth >= 720.dp
        val canShowSideBySide = shouldShowLyricsBesideArtwork(maxWidth.value, maxHeight.value)
        val verticalPadding = if (tight) 8.dp else if (compact) 16.dp else 28.dp
        val contentPadding = horizontalContentPadding ?: PaddingValues(horizontal = if (wide) 40.dp else 24.dp)
        val layoutDirection = LocalLayoutDirection.current
        val contentStart = contentPadding.calculateStartPadding(layoutDirection)
        val contentEnd = contentPadding.calculateEndPadding(layoutDirection)
        val contentWidth = maxWidth - contentStart - contentEnd
        // Budget for both mode buttons and four gaps even on a tall, narrow phone.
        val compactControls = compact || contentWidth < 352.dp
        val tightControls = tight || contentWidth < 292.dp
        val primaryControlSize = when {
            contentWidth < 266.dp -> 48.dp
            tightControls -> 56.dp
            compactControls -> 68.dp
            else -> 82.dp
        }
        val secondaryControlSize = if (tightControls) 48.dp else if (compactControls) 50.dp else 58.dp
        val controlIconSize = if (compact) 28.dp else 30.dp
        val primaryIconSize = if (compact) 36.dp else 42.dp
        val modeControlSize = 48.dp
        val landscapeSecondaryControlSize = maxOf(secondaryControlSize, modeControlSize)
        val landscapeControlSpacing = if (compact) 8.dp else 16.dp
        val trackInfoSpacing = 24.dp
        val minTrackInfoWidth = 144.dp
        val landscapeControlsWidth = primaryControlSize + landscapeSecondaryControlSize * 2 +
            modeControlSize * 2 + landscapeControlSpacing * 4
        val showControlsBesideTrackInfo = maxWidth > maxHeight &&
            contentWidth >= minTrackInfoWidth + trackInfoSpacing + landscapeControlsWidth
        val sectionSpacing = if (tight) 4.dp else if (compact) 8.dp else 16.dp
        // The repeat button has room for its touch target beyond the visible end of the seek line.
        val repeatButtonOutset = if (showControlsBesideTrackInfo) 16.dp else 0.dp
        val repeatMode = state.playbackOrder.repeatMode

        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = verticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!tight) {
                Text(
                    stringResource(R.string.nav_now_playing),
                    modifier = Modifier.fillMaxWidth().padding(contentPadding).playerControlsEnter(40),
                    style = MaterialTheme.typography.headlineLarge,
                )
                Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
            }
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                val transition = updateTransition(lyricsVisible, label = "artwork-lyrics")
                val artworkSize = minOf(
                    maxWidth * if (wide) .68f else .84f,
                    maxHeight * .96f,
                    if (wide) 440.dp else 360.dp,
                )
                val splitArtworkWidth = (maxWidth - 24.dp).coerceAtLeast(0.dp) * (7f / 15f)
                val splitArtworkSize = minOf(splitArtworkWidth, maxHeight * .96f, 440.dp)
                val artworkOffset by transition.animateDp(
                    transitionSpec = { tween(LYRICS_PANEL_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing) },
                    label = "artwork-offset",
                ) { visible ->
                    if (visible && canShowSideBySide) (splitArtworkWidth - maxWidth) / 2f else 0.dp
                }
                val artworkScale by transition.animateFloat(
                    transitionSpec = { tween(LYRICS_PANEL_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing) },
                    label = "artwork-scale",
                ) { visible ->
                    if (visible && canShowSideBySide && artworkSize > 0.dp) splitArtworkSize / artworkSize else 1f
                }
                val fadeDuration = LYRICS_PANEL_TRANSITION_DURATION_MS
                transition.AnimatedVisibility(
                    visible = { visible -> !visible || canShowSideBySide },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset { IntOffset(artworkOffset.roundToPx(), 0) }
                        .zIndex(if (canShowSideBySide) 1f else 0f),
                    enter = fadeIn(tween(fadeDuration)) + scaleIn(tween(fadeDuration), initialScale = .96f),
                    exit = fadeOut(tween(fadeDuration)) + scaleOut(tween(fadeDuration), targetScale = .96f),
                ) {
                    val artworkContentDescription = when {
                        !state.preferences.lyricsEnabled -> stringResource(R.string.album_cover, track.title)
                        lyricsVisible -> stringResource(R.string.album_cover_close_lyrics, track.title)
                        else -> stringResource(R.string.album_cover_open_lyrics, track.title)
                    }
                    // Keep one artwork and a stable image size while its position and scale animate.
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = artworkScale
                                scaleY = artworkScale
                            }
                            .semantics { contentDescription = artworkContentDescription }
                            .then(
                                if (state.preferences.lyricsEnabled) {
                                    Modifier.lyricsArtworkClick(
                                        onClickLabel = stringResource(
                                            if (lyricsVisible) R.string.close_lyrics else R.string.open_lyrics,
                                        ),
                                    ) { showLyrics = !showLyrics }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        PlaybackArtwork(
                            track, artworkSize, expanded = true, contentDescription = null,
                            shareArtwork = shareArtwork,
                        )
                    }
                }
                transition.AnimatedVisibility(
                    visible = { it },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(if (canShowSideBySide) (maxWidth - 24.dp) * (8f / 15f) else maxWidth),
                    enter = fadeIn(tween(fadeDuration)) + if (canShowSideBySide) {
                        slideInHorizontally(tween(fadeDuration, easing = FastOutSlowInEasing)) { it / 12 }
                    } else {
                        scaleIn(tween(fadeDuration), initialScale = .96f)
                    },
                    exit = fadeOut(tween(fadeDuration)) + if (canShowSideBySide) {
                        slideOutHorizontally(tween(fadeDuration, easing = FastOutSlowInEasing)) { it / 12 }
                    } else {
                        scaleOut(tween(fadeDuration), targetScale = .96f)
                    },
                ) {
                    LyricsPanel(
                        loadState = state.lyricsLoadState,
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        isPlaying = state.isOutputPlaying,
                        translationMode = state.preferences.lyricsTranslationMode,
                        sourceVisible = state.preferences.lyricsSourceVisible,
                        effectsEnabled = state.preferences.lyricsEffectsEnabled,
                        fontSizeSp = state.preferences.lyricsFontSizeSp,
                        onRetry = onRetryLyrics,
                        onClose = { showLyrics = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                volumeOverlay(Modifier.align(Alignment.BottomCenter).zIndex(2f))
            }
            Spacer(Modifier.height(sectionSpacing))
            if (!showControlsBesideTrackInfo) {
                NowPlayingTrackInfo(track, compact = compact, modifier = Modifier.padding(contentPadding))
                Spacer(Modifier.height(sectionSpacing))
            }
            Column(Modifier.fillMaxWidth().padding(contentPadding)) {
                PlaybackProgress(
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    isPlaying = state.isOutputPlaying,
                    playbackGeneration = state.playbackGeneration,
                    seekGeneration = state.seekGeneration,
                    queueId = state.currentQueueItem?.queueId,
                    rendererId = state.selectedRendererId,
                    durationFallback = track.duration ?: "--:--",
                    extendTrackToEdges = horizontalContentPadding != null,
                    onSeek = onSeek,
                )
            }
            Spacer(Modifier.height(if (showControlsBesideTrackInfo) 8.dp else if (tight) 2.dp else if (compact) 6.dp else 12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(
                    start = contentStart,
                    end = (contentEnd - repeatButtonOutset).coerceAtLeast(0.dp),
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(trackInfoSpacing, Alignment.CenterHorizontally),
            ) {
                if (showControlsBesideTrackInfo) {
                    NowPlayingTrackInfo(
                        track,
                        compact = compact,
                        besideControls = true,
                        modifier = Modifier.weight(1f).padding(top = 8.dp),
                    )
                }
                val modeControlModifier = Modifier.size(modeControlSize)
                val skipControlSize = secondaryControlSize
                val controlSpacing = when {
                    showControlsBesideTrackInfo -> landscapeControlSpacing
                    contentWidth < 266.dp -> 0.dp
                    tightControls -> 4.dp
                    compactControls -> 6.dp
                    else -> 14.dp
                }
                // Multi-window can leave less than five 48 dp targets. Wrap instead of clipping repeat.
                FlowRow(
                    modifier = Modifier.playerControlsEnter(180),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(controlSpacing, Alignment.CenterHorizontally),
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = modeControlModifier) {
                        Icon(
                            if (state.playbackOrder.shuffleEnabled) {
                                Icons.Rounded.Shuffle
                            } else {
                                Icons.Rounded.FormatListNumbered
                            },
                            if (state.playbackOrder.shuffleEnabled) {
                                stringResource(R.string.shuffle_on_accessibility)
                            } else {
                                stringResource(R.string.shuffle_off_accessibility)
                            },
                            tint = if (state.playbackOrder.shuffleEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onPrevious,
                        enabled = state.currentQueueIndex > 0,
                        modifier = Modifier.size(skipControlSize),
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous_track), Modifier.size(controlIconSize))
                    }
                    FilledIconButton(onClick = onTogglePlayback, modifier = Modifier.size(primaryControlSize)) {
                        AnimatedContent(state.playbackState, label = "play pause") { playback ->
                            Icon(
                                if (playback == RemotePlaybackState.PLAYING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (playback == RemotePlaybackState.PLAYING) stringResource(R.string.pause) else stringResource(R.string.play),
                                Modifier.size(primaryIconSize),
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onNext,
                        enabled = canSelectNextTrack(state.queue, state.currentQueueIndex, state.playbackOrder),
                        modifier = Modifier.size(skipControlSize),
                    ) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next_track), Modifier.size(controlIconSize)) }
                    IconButton(onClick = onCycleRepeat, modifier = modeControlModifier) {
                        Icon(
                            when (repeatMode) {
                                RepeatMode.NONE -> Icons.Rounded.SyncDisabled
                                RepeatMode.ONE -> Icons.Rounded.RepeatOne
                                RepeatMode.ALL -> Icons.Rounded.Repeat
                            },
                            when (repeatMode) {
                                RepeatMode.NONE -> stringResource(R.string.repeat_off_accessibility)
                                RepeatMode.ONE -> stringResource(R.string.repeat_one_accessibility)
                                RepeatMode.ALL -> stringResource(R.string.repeat_all_accessibility)
                            },
                            modifier = if (showControlsBesideTrackInfo && repeatMode != RepeatMode.NONE) {
                                Modifier.offset(x = (-1).dp)
                            } else {
                                Modifier
                            },
                            tint = if (repeatMode == RepeatMode.NONE) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingTrackInfo(
    track: MediaEntry,
    compact: Boolean,
    modifier: Modifier = Modifier,
    besideControls: Boolean = false,
) {
    val textAlign = if (besideControls) TextAlign.Start else TextAlign.Center
    val artist = track.creator.ifBlank { stringResource(R.string.unknown_artist) }
    val album = track.album.ifBlank { stringResource(R.string.unknown_album) }
    Column(modifier) {
        Text(
            track.title,
            modifier = Modifier.fillMaxWidth().playerControlsEnter(),
            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = textAlign,
            maxLines = if (besideControls) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (besideControls) "$artist · $album" else artist,
            modifier = Modifier.fillMaxWidth().playerControlsEnter(120),
            style = if (besideControls) {
                MaterialTheme.typography.bodyMedium
            } else if (compact) {
                MaterialTheme.typography.bodyLarge
            } else {
                MaterialTheme.typography.titleMedium
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!besideControls) {
            Spacer(Modifier.height(2.dp))
            Text(
                album,
                modifier = Modifier.fillMaxWidth().playerControlsEnter(140),
                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlaybackProgress(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    playbackGeneration: Long,
    seekGeneration: Long,
    queueId: String?,
    rendererId: String?,
    durationFallback: String,
    extendTrackToEdges: Boolean,
    onSeek: (Long) -> Unit,
) {
    val interpolator = remember(playbackGeneration, queueId, rendererId) {
        PlaybackProgressInterpolator(positionMs, seekGeneration)
    }
    val displayedPosition = remember(interpolator) { mutableLongStateOf(positionMs) }
    LaunchedEffect(interpolator, positionMs, durationMs, isPlaying, seekGeneration) {
        if (!isPlaying) {
            displayedPosition.longValue = interpolator.pause(positionMs, durationMs, seekGeneration)
            return@LaunchedEffect
        }
        while (isActive) {
            withInfiniteAnimationFrameNanos { frameNanos ->
                displayedPosition.longValue = interpolator.frame(
                    reportedPositionMs = positionMs,
                    durationMs = durationMs,
                    seekGeneration = seekGeneration,
                    coarsePosition = rendererId != null && rendererId != LsMusicViewModel.LOCAL_RENDERER_ID,
                    frameNanos = frameNanos,
                )
            }
        }
    }
    key(interpolator) {
        PlaybackSlider(
            positionMs = displayedPosition,
            durationMs = durationMs,
            isPlaying = isPlaying,
            extendTrackToEdges = extendTrackToEdges,
            onSeek = { target ->
                displayedPosition.longValue = interpolator.seekImmediately(target, durationMs)
                onSeek(target)
            },
            modifier = Modifier.playerControlsEnter(160),
        )
    }
    PlaybackTimeLabels(displayedPosition, durationMs, durationFallback)
}

@Composable
private fun PlaybackTimeLabels(positionMs: State<Long>, durationMs: Long, durationFallback: String) {
    val elapsedSeconds by remember(positionMs) { derivedStateOf { positionMs.value / 1_000L } }
    Row(Modifier.fillMaxWidth().playerControlsEnter(160), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatPlaybackTime(elapsedSeconds * 1_000L), style = MaterialTheme.typography.labelMedium)
        Text(
            if (durationMs > 0L) formatPlaybackTime(durationMs) else durationFallback,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

private val PlaybackSeekThumbWidth = 4.dp

@Composable
private fun PlaybackSlider(
    positionMs: State<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    extendTrackToEdges: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draggedFraction by remember { mutableStateOf<Float?>(null) }
    val liveFraction = if (durationMs > 0L) {
        positionMs.value.toFloat().div(durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val sliderState = remember { SliderState() }
    sliderState.value = draggedFraction ?: liveFraction
    Slider(
        state = sliderState,
        onValueChange = {
            sliderState.value = it
            draggedFraction = it
        },
        onValueChangeFinished = {
            draggedFraction?.let { onSeek((it * durationMs).toLong()) }
            draggedFraction = null
        },
        enabled = durationMs > 0L,
        modifier = modifier.fillMaxWidth(),
        thumb = {
            Surface(
                modifier = Modifier.size(width = PlaybackSeekThumbWidth, height = 28.dp),
                shape = RoundedCornerShape(2.dp),
                color = if (durationMs > 0L) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
                },
            ) {}
        },
        track = { sliderState ->
            val trackLayout = if (extendTrackToEdges) {
                Modifier.layout { measurable, constraints ->
                    // Slider measures the track between the thumb centers at both endpoints.
                    val thumbWidth = PlaybackSeekThumbWidth.roundToPx()
                    val extendedWidth = constraints.maxWidth + thumbWidth
                    val track = measurable.measure(constraints.copy(minWidth = extendedWidth, maxWidth = extendedWidth))
                    layout(constraints.maxWidth, track.height) {
                        track.placeRelative(-thumbWidth / 2, 0)
                    }
                }
            } else {
                Modifier
            }
            LinearWavyProgressIndicator(
                progress = { sliderState.value },
                modifier = Modifier.fillMaxWidth().height(12.dp).then(trackLayout),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                stopSize = 0.dp,
                amplitude = { if (isPlaying) .65f else 0f },
                wavelength = 64.dp,
                waveSpeed = 28.dp,
            )
        },
    )
}

private fun formatPlaybackTime(valueMs: Long): String {
    val totalSeconds = valueMs.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = totalSeconds % 3_600L / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}

@Composable
private fun MiniPlayer(
    state: LsMusicUiState,
    onOpen: () -> Unit,
    onTogglePlayback: () -> Unit,
    onNext: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val pageMotion = LocalPlayerPageMotion.current
    // Elevation shadows can shift when the enclosing page switches its fade compositing layer.
    Surface(
        modifier = modifier.fillMaxWidth().testTag("mini-player").pressableNavigationClick(
            enabled = enabled && pageMotion?.isCurrentPage != false,
            onRelease = { scale -> pageMotion?.captureArtworkPress(track, scale) },
            onAbandon = { pageMotion?.handoff?.clear() },
            onClick = onOpen,
        ).dropShadow(MiniPlayerShape, MiniPlayerShadow),
        shape = MiniPlayerShape,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PlaybackArtwork(track, 48.dp, expanded = false)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(
                    state.renderers.firstOrNull { it.id == state.selectedRendererId }?.let {
                        if (it.id == LsMusicViewModel.LOCAL_RENDERER_ID) stringResource(R.string.local_player_name) else it.name
                    } ?: stringResource(R.string.not_selected_player),
                    maxLines = 1,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = onTogglePlayback, enabled = enabled) {
                Icon(if (state.playbackState == RemotePlaybackState.PLAYING) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(R.string.play_or_pause))
            }
            IconButton(
                onClick = onNext,
                enabled = enabled && canSelectNextTrack(state.queue, state.currentQueueIndex, state.playbackOrder),
            ) {
                Icon(Icons.Rounded.SkipNext, stringResource(R.string.next_track))
            }
        }
    }
}

@Composable
private fun ArtworkTile(
    entry: MediaEntry,
    size: androidx.compose.ui.unit.Dp?,
    modifier: Modifier = Modifier,
    imageIdentity: Any = mediaEntryKey(entry),
    requestSizePx: Int? = null,
    useCachedAlbumThumbnailAsPlaceholder: Boolean = false,
    preferThumbnailSource: Boolean = true,
    placeholderArtworkUri: String? = null,
    recoveryGeneration: Long? = null,
    filterQuality: FilterQuality = FilterQuality.Low,
    cornerRadius: Dp? = null,
    albumTransitionKey: BrowsePageKey? = null,
    useCachedThumbnailDuringFlight: Boolean = false,
    thumbnailResolver: AlbumThumbnailResolver? = null,
) {
    val context = LocalContext.current
    val motion = LocalLibraryPageMotion.current
    val returningPlaceholderKey = motion?.returningArtwork?.get(albumTransitionKey)
    val colors = remember(entry.title) {
        artworkPalettes[(entry.title.hashCode() and Int.MAX_VALUE) % artworkPalettes.size]
    }
    val placeholderBrush = remember(colors) { Brush.linearGradient(colors) }
    val primaryArtworkUri = if (preferThumbnailSource) entry.thumbnailArtworkUri else entry.artworkUri
    var primaryArtworkFailed by remember(imageIdentity, primaryArtworkUri, requestSizePx) { mutableStateOf(false) }
    var fallbackUri by remember(imageIdentity, primaryArtworkUri, entry.artworkCandidates, requestSizePx) {
        mutableStateOf<String?>(null)
    }
    var fallbackAttempted by remember(imageIdentity, primaryArtworkUri, entry.artworkCandidates, requestSizePx, recoveryGeneration) {
        mutableStateOf(false)
    }
    if (entry.isAlbum && thumbnailResolver != null && motion != null && requestSizePx != null &&
        fallbackUri == null && !fallbackAttempted && (primaryArtworkUri.isNullOrBlank() || primaryArtworkFailed)
    ) {
        LaunchedEffect(motion.pageKey, imageIdentity, entry.artworkCandidates, primaryArtworkUri, requestSizePx, recoveryGeneration) {
            fallbackUri = thumbnailResolver(motion.pageKey, entry, requestSizePx)
            fallbackAttempted = true
        }
    }
    val selectedArtworkUri = fallbackUri ?: primaryArtworkUri
    // Both thumbnail sources belong to this album and can seed its detail transition.
    val thumbnailCacheKey = albumArtworkThumbnailMemoryCacheKey(
        if (useCachedAlbumThumbnailAsPlaceholder) placeholderArtworkUri else primaryArtworkUri,
        albumTransitionKey,
    )
    val cachedThumbnail = remember(
        context, imageIdentity, selectedArtworkUri, thumbnailCacheKey,
        useCachedAlbumThumbnailAsPlaceholder, useCachedThumbnailDuringFlight,
    ) {
        if (useCachedAlbumThumbnailAsPlaceholder) {
            SingletonImageLoader.get(context).memoryCache
                ?.get(MemoryCache.Key(thumbnailCacheKey))
                ?.image?.asPainter(context, FilterQuality.Low)
        } else null
    }
    var artworkRequestGeneration by remember(
        imageIdentity,
        selectedArtworkUri,
        requestSizePx,
    ) { mutableIntStateOf(0) }
    var artworkFailureCount by remember(
        imageIdentity,
        selectedArtworkUri,
        requestSizePx,
    ) { mutableIntStateOf(0) }
    var lastFailedGeneration by remember(
        imageIdentity,
        selectedArtworkUri,
        requestSizePx,
    ) { mutableIntStateOf(-1) }
    var lastTriedRecovery by remember(imageIdentity, selectedArtworkUri, requestSizePx) {
        mutableStateOf(recoveryGeneration)
    }
    var artworkLoaded by remember(imageIdentity, selectedArtworkUri, requestSizePx) { mutableStateOf(false) }
    LaunchedEffect(
        imageIdentity, selectedArtworkUri, requestSizePx, recoveryGeneration, artworkFailureCount, useCachedThumbnailDuringFlight,
    ) {
        if (recoveryGeneration == null || selectedArtworkUri.isNullOrBlank() || artworkLoaded ||
            useCachedThumbnailDuringFlight
        ) return@LaunchedEffect
        val reconnected = lastTriedRecovery != recoveryGeneration
        val retryDelayMillis = if (reconnected) 250L else {
            albumArtworkRetryDelayMillis(artworkFailureCount) ?: return@LaunchedEffect
        }
        delay(retryDelayMillis)
        if (artworkLoaded) return@LaunchedEffect
        if (reconnected) artworkFailureCount = 0
        lastTriedRecovery = recoveryGeneration
        artworkRequestGeneration += 1
    }
    val requestGeneration = artworkRequestGeneration
    fun artworkResult(success: Boolean) {
        if (recoveryGeneration == null || requestGeneration != artworkRequestGeneration) return
        if (selectedArtworkUri == primaryArtworkUri) primaryArtworkFailed = !success
        if (success) {
            artworkLoaded = true
            artworkFailureCount = 0
        } else if (lastFailedGeneration != requestGeneration) {
            artworkLoaded = false
            lastFailedGeneration = requestGeneration
            artworkFailureCount += 1
        }
    }
    val artworkModel = remember(
        context,
        selectedArtworkUri,
        requestSizePx,
        useCachedAlbumThumbnailAsPlaceholder,
        useCachedThumbnailDuringFlight,
        thumbnailCacheKey,
        returningPlaceholderKey,
    ) {
        selectedArtworkUri?.takeIf { !useCachedThumbnailDuringFlight && it.isNotBlank() }?.let { uri ->
            when {
                useCachedAlbumThumbnailAsPlaceholder -> ImageRequest.Builder(context)
                    .data(uri)
                    .placeholderMemoryCacheKey(thumbnailCacheKey)
                    .apply { if (requestSizePx != null) size(requestSizePx) }
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    // The detail image performs its own transition, including for memory-cache hits.
                    .crossfade(false)
                    .build()
                requestSizePx != null -> albumArtworkRequest(
                    context, uri, requestSizePx,
                    // Reuse this album's large cover if its small thumbnail was evicted while browsing tracks.
                    placeholderMemoryCacheKey = returningPlaceholderKey,
                    memoryCacheKey = thumbnailCacheKey,
                )
                else -> uri
            }
        }
    }
    val resolvedCornerRadius = cornerRadius ?: if (entry.isContainer) AlbumArtworkCornerRadius else 16.dp
    // Size modifiers must follow the shared element so the animated bounds reach the artwork.
    val sharedModifier = Modifier.sharedAlbumArtwork(albumTransitionKey, resolvedCornerRadius).then(modifier)
    val tileModifier = if (size == null) sharedModifier else sharedModifier.size(size)
    Box(
        modifier = tileModifier.background(placeholderBrush),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when {
                entry.isAlbum -> Icons.Rounded.Album
                entry.isContainer -> Icons.Rounded.Folder
                else -> Icons.Rounded.MusicNote
            },
            null,
            tint = Color.White,
            modifier = Modifier.fillMaxSize(.48f),
        )
        if (useCachedAlbumThumbnailAsPlaceholder) {
            key(imageIdentity, placeholderArtworkUri) {
                AlbumDetailArtworkImage(
                    model = artworkModel as? ImageRequest,
                    imageIdentity = imageIdentity,
                    artworkUri = selectedArtworkUri,
                    placeholderArtworkUri = placeholderArtworkUri,
                    requestSizePx = requestSizePx,
                    cachedThumbnail = cachedThumbnail,
                    useCachedThumbnailDuringFlight = useCachedThumbnailDuringFlight,
                    contentDescription = stringResource(R.string.album_cover, entry.title),
                    filterQuality = filterQuality,
                    requestGeneration = requestGeneration,
                    onLoadResult = ::artworkResult,
                )
            }
        } else if (artworkModel != null) {
            key(
                imageIdentity,
                selectedArtworkUri,
                requestSizePx,
                useCachedAlbumThumbnailAsPlaceholder,
                artworkRequestGeneration,
            ) {
                AsyncImage(
                    model = artworkModel,
                    contentDescription = stringResource(R.string.album_cover, entry.title),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    filterQuality = filterQuality,
                    onSuccess = { artworkResult(true) },
                    onError = { artworkResult(false) },
                )
            }
        }
    }
}

@Composable
private fun AlbumDetailArtworkImage(
    model: ImageRequest?,
    imageIdentity: Any,
    artworkUri: String?,
    placeholderArtworkUri: String?,
    requestSizePx: Int?,
    cachedThumbnail: Painter?,
    useCachedThumbnailDuringFlight: Boolean,
    contentDescription: String,
    filterQuality: FilterQuality,
    requestGeneration: Int,
    onLoadResult: (Boolean) -> Unit,
) {
    // Keep the last successfully displayed image while another source or size loads. The
    // thumbnail and previous result belong only to this album and its original artwork URI.
    var displayedPainter by remember(imageIdentity, placeholderArtworkUri) { mutableStateOf(cachedThumbnail) }
    if (useCachedThumbnailDuringFlight) {
        LaunchedEffect(cachedThumbnail) { displayedPainter = cachedThumbnail }
        cachedThumbnail?.let { painter ->
            Image(
                painter = painter,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    } else {
        if (model != null) {
            val requestPainter = key(imageIdentity, artworkUri, requestSizePx, requestGeneration) {
                rememberAsyncImagePainter(
                    model = model,
                    contentScale = ContentScale.Crop,
                    filterQuality = filterQuality,
                )
            }
            val requestState by requestPainter.state.collectAsState()
            val loadedImage = (requestState as? AsyncImagePainter.State.Success)?.result?.image
            val loadedPainter = remember(loadedImage, filterQuality) {
                loadedImage?.asPainter(model.context, filterQuality)
            }
            LaunchedEffect(requestPainter, requestState) {
                if (loadedPainter != null) {
                    displayedPainter = loadedPainter
                    onLoadResult(true)
                } else if (requestState is AsyncImagePainter.State.Error) {
                    onLoadResult(false)
                }
            }
        }
        AnimatedContent(
            targetState = displayedPainter ?: cachedThumbnail,
            modifier = Modifier.fillMaxSize().semantics { this.contentDescription = contentDescription },
            transitionSpec = {
                // Keep the old image opaque beneath the new one to avoid a flash of the tile background.
                fadeIn(tween(ALBUM_ARTWORK_CROSSFADE_MILLIS)) togetherWith ExitTransition.KeepUntilTransitionsFinished
            },
            label = "album-detail-artwork",
        ) { painter ->
            if (painter != null) {
                Image(
                    painter = painter,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

@Composable
internal fun AppIcon(size: Dp) {
    AndroidView(
        factory = { context ->
            ImageView(context).apply { setImageResource(R.mipmap.ic_launcher) }
        },
        modifier = Modifier.size(size).clip(RoundedCornerShape(percent = 28)),
    )
}

@Composable
private fun statusTitleSlotHeight(): Dp = with(LocalDensity.current) {
    MaterialTheme.typography.headlineLarge.lineHeight.toDp() + 8.dp
}

@Composable
private fun CenteredStatusLayout(
    title: String,
    modifier: Modifier = Modifier,
    bottomContentPadding: Dp = DefaultScreenBottomPadding,
    supportingContent: @Composable () -> Unit = {},
    content: @Composable (Dp) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val titleTop = 24.dp
        val titleHeight = statusTitleSlotHeight()
        val contentBottom = maxHeight - bottomContentPadding
        val gap = 12.dp
        val density = LocalDensity.current
        val scrollState = rememberScrollState()
        var headerHeightPx by remember { mutableIntStateOf(0) }
        Column(
            modifier = Modifier.fillMaxSize()
                .protectTopEdge(scrollState, titleTop)
                .verticalScroll(scrollState)
                .padding(start = 20.dp, top = titleTop, end = 20.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Column(Modifier.onSizeChanged { headerHeightPx = it.height }) {
                Text(
                    title,
                    modifier = Modifier.heightIn(min = titleHeight),
                    style = MaterialTheme.typography.headlineLarge,
                )
                supportingContent()
            }
            val headerBottom = with(density) { (titleTop.roundToPx() + headerHeightPx + gap.roundToPx()).toDp() }
            StatusPanelSlot(headerBottom, contentBottom, titleTop + titleHeight, content)
        }
    }
}

@Composable
private fun StatusPanelSlot(
    headerBottom: Dp,
    contentBottom: Dp,
    titleSlotBottom: Dp,
    content: @Composable (Dp) -> Unit,
) {
    val availableHeight = (contentBottom - headerBottom).coerceAtLeast(0.dp)
    Box(Modifier.fillMaxWidth().layout { measurable, constraints ->
        val panel = measurable.measure(constraints)
        val height = maxOf(panel.height, availableHeight.roundToPx())
        val preferredSquareSize = minOf(constraints.maxWidth, LargeSquareContentMaxSize.roundToPx())
        // Keep the shared center on tall screens, clamped to the space below the real header.
        val center = if (availableHeight.roundToPx() >= preferredSquareSize) {
            ((contentBottom + titleSlotBottom) / 2 - headerBottom).roundToPx()
        } else {
            height / 2
        }
        val top = (center - panel.height / 2).coerceIn(0, height - panel.height)
        layout(panel.width, height) { panel.placeRelative(0, top) }
    }) {
        content(availableHeight)
    }
}

@Composable
private fun EmptyPanel(
    icon: ImageVector,
    title: String,
    body: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    availableHeight: Dp = Dp.Infinity,
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val squareSize = minOf(maxWidth, LargeSquareContentMaxSize)
        val compact = minOf(maxHeight, availableHeight) < squareSize
        val sideBySide = compact && maxWidth >= WideStatusCardMinWidth
        val trailingAction = sideBySide && action != null && maxWidth >= StatusCardTrailingActionMinWidth
        val cardModifier = if (sideBySide) {
            Modifier.widthIn(max = if (trailingAction) StatusCardTrailingActionMaxWidth else WideStatusCardMaxWidth)
        } else {
            Modifier.width(squareSize).heightIn(min = if (compact) 0.dp else squareSize)
        }
        val badge: @Composable () -> Unit = {
            val iconSize = if (sideBySide) 28.dp else 36.dp
            Surface(
                modifier = Modifier.testTag("empty-status-icon"),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    icon,
                    null,
                    Modifier.padding(iconSize / 2).size(iconSize),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        val message: @Composable (Modifier) -> Unit = { modifier ->
            val textAlign = if (sideBySide) TextAlign.Start else TextAlign.Center
            Column(
                modifier,
                horizontalAlignment = if (sideBySide) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = textAlign)
                if (!body.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(body, textAlign = textAlign, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (action != null && !trailingAction) {
                    Spacer(Modifier.height(if (compact) 12.dp else 22.dp))
                    Button(onClick = onAction) { Text(action) }
                }
            }
        }
        Surface(
            modifier = cardModifier.testTag("empty-status-card"),
            shape = RoundedCornerShape(34.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            if (sideBySide) {
                Row(
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    badge()
                    message(Modifier.weight(1f, fill = false))
                    if (action != null && trailingAction) {
                        Button(onClick = onAction, modifier = Modifier.widthIn(max = 180.dp)) {
                            Text(action, textAlign = TextAlign.Center)
                        }
                    }
                }
            } else {
                Column(
                    Modifier.padding(horizontal = 28.dp, vertical = if (compact) 20.dp else 42.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
                ) {
                    badge()
                    message(Modifier)
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 892)
@Composable
private fun LibraryPreview() {
    val server = DlnaDevice("server", "客厅媒体库", "Synology", "Audio Station", DlnaDeviceKind.MEDIA_SERVER)
    val renderer = DlnaDevice("renderer", "书房音箱", "WiiM", "WiiM Pro", DlnaDeviceKind.MEDIA_RENDERER)
    val tracks = listOf(
        MediaEntry("albums", "0", "最近添加的唱片", isContainer = true, childCount = 28),
        MediaEntry("1", "0", "A Walk Through the City", creator = "Luna Park", duration = "04:12", resourceUri = "http://example/1.flac", mimeType = "audio/flac", isContainer = false),
        MediaEntry("2", "0", "Soft Focus", creator = "Noon Atlas", duration = "03:48", resourceUri = "http://example/2.flac", mimeType = "audio/flac", isContainer = false),
    )
    LsMusicTheme(dynamicColor = false) {
        LsMusicContent(
            state = LsMusicUiState(
                servers = listOf(server),
                renderers = listOf(renderer),
                selectedServerId = server.id,
                selectedRendererId = renderer.id,
                entries = tracks,
                queue = tracks.filterNot { it.isContainer }.map(QueueItem::create),
                currentQueueIndex = 0,
                playbackState = RemotePlaybackState.PLAYING,
                isSearching = false,
                browseLoadStatus = BrowseLoadStatus.LOADED,
            ),
            snackbar = remember { SnackbarHostState() },
            onDestination = {},
            onOpenNowPlayingFromMiniPlayer = {},
            onRefresh = {},
            onSelectServer = {},
            onSelectRenderer = {},
            onOpen = {},
            onNavigateTo = {},
            onPlay = {},
            onQueue = {},
            onPlayAll = {},
            onShufflePlay = {},
            onQueueAll = {},
            onAlbumSort = {},
            onSaveBrowseViewState = { _, _ -> },
            onResolveAlbumArtwork = { _, _ -> },
            onTogglePlayback = {},
            onPrevious = {},
            onNext = {},
            onCycleRepeat = {},
            onToggleShuffle = {},
            onSeek = {},
            onRemoveQueue = {},
            onMoveQueue = { _, _ -> },
            onClearQueue = {},
            onGallerySize = {},
            onDefaultGridLayout = {},
            onThemeMode = {},
            onDynamicColor = {},
            onPresetPalette = {},
            onLoadLyrics = {},
            onRetryLyrics = {},
            onLyricsEnabled = {},
            onLyricsProviderOrder = {},
            onLyricsTranslationMode = {},
            onLyricsSourceVisible = {},
            onLyricsEffectsEnabled = {},
            onLyricsFontSizeSp = {},
            onClearLyricsCache = {},
            onListenBrainzEnabled = {},
            onListenBrainzToken = {},
            onListenBrainzMinimumSeconds = {},
            onListenBrainzMinimumPercent = {},
            onRetryPendingListens = {},
            onRemovePendingListen = {},
            onClearPendingListens = {},
        )
    }
}
