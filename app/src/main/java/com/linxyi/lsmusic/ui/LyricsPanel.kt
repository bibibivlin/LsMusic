package com.linxyi.lsmusic.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linxyi.lsmusic.R
import com.linxyi.lsmusic.lyrics.LyricsDocument
import com.linxyi.lsmusic.lyrics.LyricsLine
import com.linxyi.lsmusic.lyrics.LyricsLoadState
import com.linxyi.lsmusic.lyrics.LyricsTranslationMode
import com.linxyi.lsmusic.lyrics.activeLyricsLineIndex
import com.linxyi.lsmusic.lyrics.displayTexts
import com.linxyi.lsmusic.lyrics.interpolatedLyricsPosition
import com.linxyi.lsmusic.lyrics.wordSweepProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun LyricsPanel(
    loadState: LyricsLoadState,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    translationMode: LyricsTranslationMode,
    sourceVisible: Boolean,
    effectsEnabled: Boolean,
    fontSizeSp: Int,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val closeInteractionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier.clickable(
            interactionSource = closeInteractionSource,
            indication = null,
            onClickLabel = stringResource(R.string.close_lyrics),
            onClick = onClose,
        ),
    ) {
        when (loadState) {
            LyricsLoadState.Idle,
            LyricsLoadState.Loading -> BoxWithConstraints(
                Modifier.fillMaxSize().padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                LoadingPanel(
                    stringResource(R.string.lyrics_loading),
                    compact = maxHeight < 48.dp,
                    showLabel = false,
                )
            }
            LyricsLoadState.NotFound -> LyricsMessage(onRetry) {
                Text(
                    stringResource(R.string.lyrics_not_found),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            is LyricsLoadState.Error -> LyricsMessage(onRetry) {
                Text(stringResource(R.string.lyrics_load_failed), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.lyrics_check_network),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is LyricsLoadState.Loaded -> LoadedLyrics(
                document = loadState.document,
                positionMs = positionMs,
                durationMs = durationMs,
                isPlaying = isPlaying,
                translationMode = translationMode,
                sourceVisible = sourceVisible,
                effectsEnabled = effectsEnabled,
                fontSizeSp = fontSizeSp,
            )
        }
    }
}

@Composable
private fun LyricsMessage(onRetry: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        content()
        Spacer(Modifier.height(14.dp))
        Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}

@Composable
private fun LoadedLyrics(
    document: LyricsDocument,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    translationMode: LyricsTranslationMode,
    sourceVisible: Boolean,
    effectsEnabled: Boolean,
    fontSizeSp: Int,
) {
    val lines = document.lines
    val sweepEnabled = effectsEnabled && translationMode != LyricsTranslationMode.CHINESE_ONLY
    val interpolatedPosition = interpolatedPlaybackPosition(positionMs, durationMs, isPlaying, lines, sweepEnabled)
    val activeIndex by remember(lines, interpolatedPosition) {
        derivedStateOf { activeLyricsLineIndex(lines, interpolatedPosition.value) }
    }
    val listState = rememberLazyListState()
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    var manuallyBrowsing by remember { mutableStateOf(false) }
    var suppressDistanceEffects by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val estimatedLineSizePx = remember(fontSizeSp, density) {
        with(density) { (fontSizeSp * ESTIMATED_LINE_HEIGHT_MULTIPLIER).sp.toPx().roundToInt() }
    }
    val distanceEffectsVisible = effectsEnabled && !suppressDistanceEffects

    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            manuallyBrowsing = true
            suppressDistanceEffects = true
        } else if (manuallyBrowsing) {
            delay(MANUAL_SCROLL_RESUME_DELAY_MS)
            manuallyBrowsing = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag(LYRICS_VIEWPORT_TEST_TAG),
        ) {
            val verticalContentPadding = if (document.isSynced) maxOf(96.dp, maxHeight / 2) else 96.dp
            LaunchedEffect(activeIndex, manuallyBrowsing, verticalContentPadding, estimatedLineSizePx) {
                if (manuallyBrowsing) return@LaunchedEffect
                if (activeIndex >= 0) centerLyricsLine(listState, activeIndex, estimatedLineSizePx)
                suppressDistanceEffects = false
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                .12f to Color.Black,
                                .84f to Color.Black,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = verticalContentPadding),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(
                    items = lines,
                    key = { _, line -> line.stableId },
                    contentType = { _, line -> if (line.translation == null) "original" else "translated" },
                ) { index, line ->
                    val distance = if (activeIndex < 0) 0 else abs(index - activeIndex)
                    val active = index == activeIndex
                    val blur by animateDpAsState(
                        targetValue = if (distanceEffectsVisible && !active) {
                            (distance * 1.8f).coerceAtMost(8f).dp
                        } else {
                            0.dp
                        },
                        animationSpec = tween(EFFECT_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                        label = "lyrics-blur",
                    )
                    val itemAlpha by animateFloatAsState(
                        targetValue = if (!distanceEffectsVisible || active) {
                            1f
                        } else {
                            (1f - distance * .11f).coerceAtLeast(.35f)
                        },
                        animationSpec = tween(EFFECT_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                        label = "lyrics-alpha",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (!distanceEffectsVisible || active) {
                            1f
                        } else {
                            (1f - distance * .015f).coerceAtLeast(.92f)
                        },
                        animationSpec = tween(EFFECT_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                        label = "lyrics-scale",
                    )
                    val stagger by animateFloatAsState(
                        targetValue = if (distanceEffectsVisible && !active) {
                            lyricsStaggerOffsetDp(distance)
                        } else {
                            0f
                        },
                        animationSpec = tween(EFFECT_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                        label = "lyrics-stagger",
                    )
                    LyricsLineContent(
                        line = line,
                        active = active,
                        position = interpolatedPosition,
                        sweepEnabled = sweepEnabled,
                        translationMode = translationMode,
                        effectsEnabled = effectsEnabled,
                        fontSizeSp = fontSizeSp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = itemAlpha
                                scaleX = scale
                                scaleY = scale
                                translationX = stagger.dp.toPx()
                            }
                            .blur(blur, BlurredEdgeTreatment.Unbounded),
                    )
                }
            }
        }
        if (sourceVisible) {
            Text(
                stringResource(
                    R.string.lyrics_source_label,
                    stringResource(
                        when (document.provider) {
                            com.linxyi.lsmusic.lyrics.LyricsProviderId.NETEASE -> R.string.lyrics_provider_netease
                            com.linxyi.lsmusic.lyrics.LyricsProviderId.QQ -> R.string.lyrics_provider_qq
                        },
                    ),
                ),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag(LYRICS_SOURCE_TEST_TAG),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .72f),
            )
        }
    }
}

internal fun lyricsStaggerOffsetDp(distance: Int): Float =
    (distance.coerceAtLeast(0) * LYRICS_STAGGER_STEP_DP).coerceAtMost(LYRICS_STAGGER_MAX_DP)

private suspend fun centerLyricsLine(
    listState: LazyListState,
    index: Int,
    estimatedLineSizePx: Int,
) {
    snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
    if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
        listState.animateScrollToItem(index, estimatedLineSizePx / 2)
    }
    val layoutInfo = listState.layoutInfo
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    val itemCenter = item.offset + item.size / 2f
    val adjustment = itemCenter - viewportCenter
    if (abs(adjustment) > 1f) {
        listState.animateScrollBy(
            value = adjustment,
            animationSpec = tween(LINE_SCROLL_DURATION_MS, easing = FastOutSlowInEasing),
        )
    }
}

@Composable
private fun LyricsLineContent(
    line: LyricsLine,
    active: Boolean,
    position: State<Long>,
    sweepEnabled: Boolean,
    translationMode: LyricsTranslationMode,
    effectsEnabled: Boolean,
    fontSizeSp: Int,
    modifier: Modifier,
) {
    val (primaryText, secondaryText) = line.displayTexts(translationMode)
    val emphasis by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (effectsEnabled) {
            tween(ACTIVE_LINE_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)
        } else {
            snap()
        },
        label = "lyrics-active-line",
    )
    val highlight = MaterialTheme.colorScheme.primary
    var layout by remember(primaryText) { mutableStateOf<TextLayoutResult?>(null) }
    val baseColor = lerp(
        MaterialTheme.colorScheme.onSurface.copy(alpha = .56f),
        MaterialTheme.colorScheme.onSurface.copy(alpha = .30f),
        emphasis,
    )
    val secondaryColor = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onSurface,
        emphasis,
    )
    Column(modifier) {
        Text(
            primaryText,
            modifier = Modifier.drawWithContent {
                drawContent()
                val textLayout = layout ?: return@drawWithContent
                if (emphasis <= 0f) return@drawWithContent
                // Observe the clock only while drawing the active word-timed line.
                val progress = if (active && sweepEnabled && line.words.isNotEmpty()) {
                    wordSweepProgress(line, position.value)
                } else {
                    1f
                }
                if (progress >= 1f) {
                    drawText(textLayout, color = highlight, alpha = emphasis)
                } else if (progress > 0f) {
                    clipPath(lyricsSweepPath(textLayout, progress)) {
                        drawText(textLayout, color = highlight, alpha = emphasis)
                    }
                }
            },
            onTextLayout = { layout = it },
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.18f).sp,
            fontWeight = FontWeight.SemiBold,
            color = baseColor,
        )
        if (secondaryText != null) {
            Spacer(Modifier.height(5.dp))
            Text(
                secondaryText,
                fontSize = (fontSizeSp * .62f).sp,
                lineHeight = (fontSizeSp * .78f).sp,
                color = secondaryColor,
            )
        }
    }
}

// Progress is weighted by UTF-16 lengths, the same offsets used by TextLayoutResult.
// A selection follows the actual glyphs across soft wraps and mixed text directions.
internal fun lyricsSweepPath(layout: TextLayoutResult, progress: Float): Path {
    val length = layout.layoutInput.text.length
    val cursor = progress.coerceIn(0f, 1f) * length
    val offset = cursor.toInt()
    val path = layout.getPathForRange(0, offset)
    val fraction = cursor - offset
    if (fraction > 0f && offset < length) {
        val bounds = layout.getBoundingBox(offset)
        val width = bounds.width * fraction
        val partial = if (layout.getBidiRunDirection(offset) == ResolvedTextDirection.Rtl) {
            bounds.copy(left = bounds.right - width)
        } else {
            bounds.copy(right = bounds.left + width)
        }
        path.addRect(partial)
    }
    return path
}

internal fun lyricsFrameDelayMs(lines: List<LyricsLine>, positionMs: Long, sweepEnabled: Boolean): Long? {
    val index = activeLyricsLineIndex(lines, positionMs)
    val active = lines.getOrNull(index)
    if (sweepEnabled && active != null && active.words.isNotEmpty()) {
        val last = active.words.last()
        val lineStart = active.startMs ?: 0L
        val start = if (last.startMs < lineStart) lineStart + last.startMs else last.startMs
        if (positionMs - start < last.durationMs.coerceAtLeast(1L)) return 0L
    }
    return lines.getOrNull(index + 1)?.startMs?.minus(positionMs)
}

@Composable
private fun interpolatedPlaybackPosition(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    lines: List<LyricsLine>,
    sweepEnabled: Boolean,
) = produceState(positionMs, positionMs, durationMs, isPlaying, lines, sweepEnabled) {
    value = positionMs
    if (!isPlaying || lines.firstOrNull()?.startMs == null) return@produceState
    val anchorNanos = withFrameNanos { it }
    while (isActive && (durationMs <= 0L || value < durationMs)) {
        val waitMs = lyricsFrameDelayMs(lines, value, sweepEnabled) ?: break
        if (waitMs > 0L) delay(waitMs)
        withFrameNanos { frameNanos ->
            val elapsedMs = (frameNanos - anchorNanos) / 1_000_000L
            value = interpolatedLyricsPosition(positionMs, elapsedMs, true, durationMs)
        }
    }
}

private const val MANUAL_SCROLL_RESUME_DELAY_MS = 3_000L
private const val LINE_SCROLL_DURATION_MS = 520
private const val EFFECT_TRANSITION_DURATION_MS = 360
private const val ACTIVE_LINE_TRANSITION_DURATION_MS = 480
private const val ESTIMATED_LINE_HEIGHT_MULTIPLIER = 1.5f
private const val LYRICS_STAGGER_STEP_DP = 4f
private const val LYRICS_STAGGER_MAX_DP = 12f
internal const val LYRICS_VIEWPORT_TEST_TAG = "lyrics-viewport"
internal const val LYRICS_SOURCE_TEST_TAG = "lyrics-source"
