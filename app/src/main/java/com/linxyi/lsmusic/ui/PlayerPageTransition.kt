@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.linxyi.lsmusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.dlna.MediaEntry

private val PlayerMotionEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val MiniArtworkCornerRadius = 16.dp
private val PlayerArtworkCornerRadius = 28.dp
private const val APP_PAGE_FADE_MILLIS = 280

private data class PlaybackArtworkKey(
    val parentId: String,
    val id: String,
    val resourceUri: String?,
    val artworkUri: String?,
)

private fun MediaEntry.playbackArtworkKey() = PlaybackArtworkKey(
    parentId, id, resourceUri,
    artworkUri?.takeIf(String::isNotBlank) ?: thumbnailArtworkUri?.takeIf(String::isNotBlank),
)

internal class PlayerPageMotionScope(
    val sharedScope: SharedTransitionScope,
    val visibilityScope: AnimatedVisibilityScope,
    val cornerRadius: State<Dp>,
    val durationMillis: Int,
    val enteringFromMiniPlayer: Boolean,
    val isCurrentPage: Boolean,
    val handoff: CoverPressHandoff,
    val pageWeight: State<Float>?,
) {
    fun captureArtworkPress(track: MediaEntry, scale: Float) {
        handoff.capture(track.playbackArtworkKey(), scale)
    }
}

internal val LocalPlayerPageMotion = compositionLocalOf<PlayerPageMotionScope?> { null }
private data class PlaybackArtworkPainter(val key: PlaybackArtworkKey, val painter: Painter)
private val LocalPlaybackArtworkPainter = compositionLocalOf<PlaybackArtworkPainter?> { null }

/** The mini player stays above the tabs and shares its artwork with Now Playing. */
@Composable
internal fun PlayerPageTransition(
    destination: AppDestination,
    track: MediaEntry?,
    miniPlayerEnabled: Boolean,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    miniPlayer: @Composable () -> Unit = {},
    content: @Composable (AppDestination) -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val handoff = remember { CoverPressHandoff(coroutineScope) }
    SharedTransitionLayout(modifier.fillMaxSize()) {
        val sharedScope = this
        val transition = updateTransition(destination, label = "player-navigation")
        // Keep one painter alive across both endpoints and until the outgoing player is gone.
        // Only the current track is decoded, bounded to the largest artwork used by the player.
        val artwork = if (track != null && (miniPlayerEnabled ||
                destination == AppDestination.NOW_PLAYING || transition.currentState == AppDestination.NOW_PLAYING)
        ) {
            PlaybackArtworkPainter(track.playbackArtworkKey(), rememberPlaybackArtworkPainter(track))
        } else {
            null
        }
        val opening = transition.targetState == AppDestination.NOW_PLAYING
        LaunchedEffect(transition.currentState, transition.targetState, sharedScope.isTransitionActive) {
            if (transition.currentState == transition.targetState && !sharedScope.isTransitionActive) handoff.clear()
        }
        val duration = if (opening) COVER_OPEN_DURATION_MILLIS else COVER_CLOSE_DURATION_MILLIS
        val cornerRadius = transition.animateDp(
            transitionSpec = { tween(duration, easing = PlayerMotionEasing) },
            label = "player-artwork-corners",
        ) { if (it == AppDestination.NOW_PLAYING) PlayerArtworkCornerRadius else MiniArtworkCornerRadius }
        CompositionLocalProvider(LocalPlaybackArtworkPainter provides artwork) {
            AppPageCrossfade(destination, topInset) { page, pageWeight ->
                ProvidePlayerPageMotion(
                    sharedScope = sharedScope,
                    cornerRadius = cornerRadius,
                    duration = duration,
                    isCurrentPage = page.navigationDestination == destination.navigationDestination,
                    handoff = handoff,
                    enteringFromMiniPlayer = miniPlayerEnabled && track != null && opening &&
                        transition.currentState != AppDestination.NOW_PLAYING,
                    pageWeight = pageWeight,
                ) { content(page) }
            }
            // A single mini player provides the shared cover even when a tab fade is in flight.
            transition.AnimatedVisibility(
                visible = { it != AppDestination.NOW_PLAYING },
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(tween(APP_PAGE_FADE_MILLIS, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(APP_PAGE_FADE_MILLIS, easing = FastOutSlowInEasing)),
            ) {
                ProvidePlayerPageMotion(
                    sharedScope = sharedScope,
                    cornerRadius = cornerRadius,
                    duration = duration,
                    isCurrentPage = !opening,
                    handoff = handoff,
                    content = miniPlayer,
                )
            }
        }
    }
}

private class AppTransitionPage(destination: AppDestination, initiallyVisible: Boolean) {
    val navigationDestination = destination.navigationDestination
    var destination by mutableStateOf(destination)
    val visibility = MutableTransitionState(if (initiallyVisible) EnterExitState.Visible else EnterExitState.PreEnter)
}

@Composable
private fun AppPageCrossfade(
    destination: AppDestination,
    topInset: Dp,
    content: @Composable AnimatedVisibilityScope.(AppDestination, State<Float>) -> Unit,
) {
    val navigationDestination = destination.navigationDestination
    val pages = remember { mutableStateListOf(AppTransitionPage(destination, initiallyVisible = true)) }
    val weights = remember { mutableStateOf(mapOf(navigationDestination to 1f)) }
    val currentPage = pages.firstOrNull { it.navigationDestination == navigationDestination }
        ?: AppTransitionPage(destination, initiallyVisible = false).also { pages.add(it) }
    // Place the selected page above the others so it can take input immediately.
    if (pages.last() !== currentPage) {
        pages.remove(currentPage)
        pages.add(currentPage)
    }
    currentPage.destination = destination
    pages.forEach { page ->
        page.visibility.targetState = if (page === currentPage) EnterExitState.Visible else EnterExitState.PostExit
    }

    LaunchedEffect(navigationDestination) {
        val start = weights.value
        val initialWeight = start[navigationDestination] ?: 0f
        if (initialWeight == 1f) return@LaunchedEffect
        val participants = start + (navigationDestination to initialWeight)
        // If another tab interrupts, its animation starts with the weights already on screen.
        animate(0f, 1f, animationSpec = tween(APP_PAGE_FADE_MILLIS, easing = FastOutSlowInEasing)) { progress, _ ->
            weights.value = participants.mapValues { (page, weight) ->
                weight * (1f - progress) + if (page == navigationDestination) progress else 0f
            }
        }
        weights.value = mapOf(navigationDestination to 1f)
    }

    val finishedPages by remember {
        derivedStateOf {
            pages.filter { page ->
                page.visibility.targetState == EnterExitState.PostExit && page.visibility.isIdle &&
                    (weights.value[page.navigationDestination] ?: 0f) == 0f
            }
        }
    }
    LaunchedEffect(finishedPages) {
        pages.removeAll(finishedPages.filter { it.visibility.targetState == EnterExitState.PostExit }.toSet())
    }

    Box(Modifier.fillMaxSize()) {
        pages.forEachIndexed { index, page ->
            key(page.navigationDestination) {
                val transition = rememberTransition(page.visibility, label = "page-visibility")
                val scope = remember(transition) { PageVisibilityScope(transition) }
                val weight = remember { derivedStateOf { weights.value[page.navigationDestination] ?: 0f } }
                val pagesBelow = pages.take(index)
                TopEdgeProtection(
                    topInset,
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            // Normalize for the opacity of the layers above. The bottom visible
                            // page fills the viewport, and reordering preserves the current blend.
                            val coveredWeight = pagesBelow.sumOf { (weights.value[it.navigationDestination] ?: 0f).toDouble() }
                                .toFloat()
                            val pageWeight = weight.value
                            alpha = if (pageWeight == 0f) 0f else pageWeight / (pageWeight + coveredWeight)
                        }
                        .background(MaterialTheme.colorScheme.background)
                        .disableOutgoingPageInput(page === currentPage),
                ) {
                    scope.content(page.destination, weight)
                }
            }
        }
    }
}

@Composable
private fun AnimatedVisibilityScope.ProvidePlayerPageMotion(
    sharedScope: SharedTransitionScope,
    cornerRadius: State<Dp>,
    duration: Int,
    isCurrentPage: Boolean,
    handoff: CoverPressHandoff,
    enteringFromMiniPlayer: Boolean = false,
    pageWeight: State<Float>? = null,
    content: @Composable () -> Unit,
) {
    // Playback ticks change page content, but must not invalidate every motion reader.
    val motion = remember(sharedScope, this, cornerRadius, duration, enteringFromMiniPlayer, isCurrentPage, handoff, pageWeight) {
        PlayerPageMotionScope(sharedScope, this, cornerRadius, duration, enteringFromMiniPlayer, isCurrentPage, handoff, pageWeight)
    }
    CompositionLocalProvider(LocalPlayerPageMotion provides motion, content = content)
}

private fun Modifier.disableOutgoingPageInput(isCurrentPage: Boolean): Modifier =
    if (isCurrentPage) this else this.clearAndSetSemantics { }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }

@Composable
private fun rememberPlaybackArtworkPainter(track: MediaEntry): Painter {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 440.dp.roundToPx().coerceAtLeast(1) }
    val artworkKey = track.playbackArtworkKey()
    return key(artworkKey) {
        val request = remember(context, artworkKey, sizePx) {
            ImageRequest.Builder(context)
                .data(artworkKey.artworkUri)
                .size(sizePx)
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
        rememberAsyncImagePainter(request)
    }
}

@Composable
internal fun PlaybackArtwork(
    track: MediaEntry,
    size: Dp,
    expanded: Boolean,
    contentDescription: String? = stringResource(R.string.album_cover, track.title),
) {
    val motion = LocalPlayerPageMotion.current
    val artworkKey = track.playbackArtworkKey()
    val painter = LocalPlaybackArtworkPainter.current?.takeIf { it.key == artworkKey }?.painter
        ?: rememberPlaybackArtworkPainter(track)
    val colors = remember(track.title) {
        if (track.title.hashCode() % 2 == 0) {
            listOf(Color(0xFF6147D7), Color(0xFFFF78A9), Color(0xFFFFC857))
        } else {
            listOf(Color(0xFF167D8D), Color(0xFF6957DE), Color(0xFFEC6B9D))
        }
    }
    val radius = if (expanded) PlayerArtworkCornerRadius else MiniArtworkCornerRadius
    val sharedModifier = if (motion == null) {
        Modifier.graphicsLayer {
            shape = RoundedCornerShape(radius)
            clip = true
        }
    } else {
        Modifier.sharedCoverArtwork(
            sharedScope = motion.sharedScope,
            visibilityScope = motion.visibilityScope,
            contentKey = artworkKey,
            durationMillis = motion.durationMillis,
            cornerRadius = { motion.cornerRadius.value },
            handoff = motion.handoff,
        )
    }
    val background = remember(colors) { Brush.radialGradient(colors) }
    Box(
        modifier = sharedModifier
            .size(size)
            .testTag(if (expanded) "now-playing-artwork" else "mini-player-artwork")
            .background(background),
    ) {
        // Relative geometry makes the no-artwork state continuous at every intermediate size too.
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.Black.copy(alpha = .76f), radius = this.size.minDimension * .29f)
            drawCircle(Color.White.copy(alpha = .85f), radius = this.size.minDimension * .047f)
        }
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Move only the controls, never the layout containing the shared artwork's destination bounds. */
@Composable
internal fun Modifier.playerControlsEnter(delayMillis: Int = 100): Modifier {
    val motion = LocalPlayerPageMotion.current ?: return this
    val distance = with(LocalDensity.current) { 18.dp.roundToPx() }
    return with(motion.visibilityScope) {
        this@playerControlsEnter.animateEnterExit(
            enter = fadeIn(tween(280, delayMillis, PlayerMotionEasing)) + slideInVertically(
                tween(380, delayMillis, PlayerMotionEasing),
                initialOffsetY = { distance },
            ),
            exit = fadeOut(tween(130)) + slideOutVertically(
                tween(180, easing = PlayerMotionEasing),
                targetOffsetY = { distance / 2 },
            ),
        )
    }
}
