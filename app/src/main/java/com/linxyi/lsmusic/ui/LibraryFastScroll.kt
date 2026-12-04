package com.linxyi.lsmusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.linxyi.lsmusic.R
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.abs
import kotlin.math.roundToInt

private val FastScrollTouchWidth = 48.dp
private val FastScrollThumbHeight = 48.dp

private data class FastScrollDrawing(val trackTopPx: Int, val thumbTopPx: Float)

private data class FastScrollDragPosition(val thumbTopPx: Float, val fraction: Float)

private class FastScrollThumbRelease(val thumbTopPx: Float) {
    var progress by mutableFloatStateOf(0f)
}

@Composable
internal fun LibraryFastScrollLayout(
    gridState: LazyGridState,
    enabled: Boolean,
    topContentInset: Dp,
    bottomContentPadding: Dp,
    onDragStateChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxWithConstraintsScope.(Modifier) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val topLimitPx = with(density) { (topContentInset + LibraryFloatingSearchResultInset).roundToPx() }
        val bottomPx = with(density) { maxHeight.roundToPx() - bottomContentPadding.roundToPx() }
        val thumbHeightPx = with(density) { FastScrollThumbHeight.roundToPx() }
        val hasRoom = bottomPx - topLimitPx > thumbHeightPx
        val currentTopLimitPx by rememberUpdatedState(topLimitPx)
        val currentBottomPx by rememberUpdatedState(bottomPx)
        val currentOnDragStateChanged by rememberUpdatedState(onDragStateChanged)
        val layoutDirection = LocalLayoutDirection.current
        var dragPosition by remember(gridState) { mutableStateOf<FastScrollDragPosition?>(null) }
        var thumbRelease by remember(gridState) { mutableStateOf<FastScrollThumbRelease?>(null) }
        LaunchedEffect(thumbRelease) {
            val release = thumbRelease ?: return@LaunchedEffect
            animate(0f, 1f, animationSpec = tween(180, easing = FastOutSlowInEasing)) { progress, _ ->
                release.progress = progress
            }
            if (thumbRelease === release) thumbRelease = null
        }

        val canScroll by remember(gridState) {
            derivedStateOf { gridState.canScrollBackward || gridState.canScrollForward }
        }
        val restingTrackTop by remember(gridState) {
            derivedStateOf {
                gridState.libraryHeaderBottom()?.coerceAtLeast(currentTopLimitPx)
                    ?: currentTopLimitPx.takeIf { gridState.firstVisibleItemIndex >= LIBRARY_GRID_HEADER_COUNT }
            }
        }
        val expandedTrackTop = remember(gridState, maxWidth, density, topLimitPx) { mutableStateOf<Int?>(null) }
        LaunchedEffect(expandedTrackTop) {
            snapshotFlow { restingTrackTop.takeIf { !gridState.canScrollBackward } }
                .filterNotNull()
                .collect { expandedTrackTop.value = it }
        }
        val restingFraction by remember(gridState) {
            derivedStateOf {
                when {
                    !gridState.canScrollBackward -> 0f
                    !gridState.canScrollForward -> 1f
                    else -> gridState.fastScrollRange().positionFraction
                }
            }
        }
        val showRail by remember(gridState, thumbHeightPx) {
            derivedStateOf {
                dragPosition != null || thumbRelease != null ||
                    (canScroll && restingTrackTop?.let { currentBottomPx - it > thumbHeightPx } == true)
            }
        }
        val drawing by remember(gridState, thumbHeightPx) {
            derivedStateOf {
                val topLimit = currentTopLimitPx
                val lastThumbTop = (currentBottomPx - thumbHeightPx).coerceAtLeast(topLimit)
                val trackTop = restingTrackTop ?: lastThumbTop
                val thumbTop = (dragPosition?.thumbTopPx ?: run {
                    val restingTop = lerp(trackTop.coerceAtMost(lastThumbTop), lastThumbTop, restingFraction).toFloat()
                    thumbRelease?.let { lerp(it.thumbTopPx, restingTop, it.progress) } ?: restingTop
                }).coerceIn(topLimit.toFloat(), lastThumbTop.toFloat())
                // The returning header can shorten the rail as far as the thumb being held.
                FastScrollDrawing(minOf(trackTop, thumbTop.roundToInt()), thumbTop)
            }
        }

        // Observe on the grid, so taps still reach the controls and cards next to the rail.
        val scrollGestures = if (enabled && hasRoom) Modifier.pointerInput(gridState, layoutDirection, expandedTrackTop) {
            awaitEachGesture {
                val down = awaitFirstDown(pass = PointerEventPass.Initial)
                if (!canScroll || !showRail) return@awaitEachGesture
                val distanceFromEdge = if (layoutDirection == LayoutDirection.Ltr) {
                    size.width - down.position.x
                } else {
                    down.position.x
                }
                val atPress = drawing
                val visibleTop = atPress.trackTopPx.toFloat()
                val bottom = currentBottomPx
                val lastThumbTop = (bottom - thumbHeightPx).toFloat()
                if (distanceFromEdge !in 0f..FastScrollTouchWidth.toPx() ||
                    down.position.y < visibleTop || down.position.y > bottom || visibleTop >= lastThumbTop
                ) return@awaitEachGesture

                val touchOffset = (down.position.y - atPress.thumbTopPx).takeIf { it in 0f..thumbHeightPx.toFloat() }
                    ?: thumbHeightPx / 2f
                // Use the original start if there's enough travel above this grip for a controlled return.
                val upperLimit = minOf(atPress.thumbTopPx - thumbHeightPx, down.position.y - touchOffset)
                val top = expandedTrackTop.value?.toFloat()?.takeIf {
                    it >= visibleTop && it <= upperLimit
                } ?: visibleTop
                val startFraction = restingFraction
                val range = gridState.fastScrollRange()
                var dragging = false
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes
                            .firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed || change.isConsumed) break
                        if (!dragging) {
                            val movement = change.position - down.position
                            val slop = viewConfiguration.touchSlop
                            if (abs(movement.x) > slop && abs(movement.x) > abs(movement.y)) break
                            if (abs(movement.y) <= slop) continue
                            dragging = true
                            thumbRelease = null
                            currentOnDragStateChanged(true)
                        }
                        change.consume()
                        // Keep the seek scale from the press while drawing in the grid's coordinates.
                        val thumbTop = (change.position.y - touchOffset).coerceIn(top, lastThumbTop)
                        val fraction = fastScrollDragFraction(
                            thumbTop = thumbTop,
                            trackTop = top,
                            lastThumbTop = lastThumbTop,
                            initialThumbTop = atPress.thumbTopPx,
                            initialFraction = startFraction,
                        )
                        val previousFraction = dragPosition?.fraction
                        dragPosition = FastScrollDragPosition(thumbTop, fraction)
                        if (fraction != previousFraction) {
                            gridState.requestFastScroll(range, fraction)
                        }
                    }
                } finally {
                    if (dragging) {
                        thumbRelease = dragPosition?.let { FastScrollThumbRelease(it.thumbTopPx) }
                        dragPosition = null
                        currentOnDragStateChanged(false)
                    }
                }
            }
        } else Modifier
        content(scrollGestures)

        LibraryFastScrollRail(
            visible = enabled && hasRoom && showRail,
            bottomContentPadding = bottomContentPadding,
            drawing = { drawing },
            progress = { dragPosition?.fraction ?: restingFraction },
            onSetProgress = { fraction ->
                if (enabled && fraction.isFinite() && canScroll) {
                    thumbRelease = null
                    gridState.requestFastScroll(gridState.fastScrollRange(), fraction)
                    true
                } else {
                    false
                }
            },
        )
    }
}

@Composable
private fun BoxScope.LibraryFastScrollRail(
    visible: Boolean,
    bottomContentPadding: Dp,
    drawing: () -> FastScrollDrawing,
    progress: () -> Float,
    onSetProgress: (Float) -> Boolean,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(FastScrollTouchWidth),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        val description = stringResource(R.string.fast_scroll_library)
        val topPx = drawing().trackTopPx
        val top = with(LocalDensity.current) { topPx.toDp() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = top, bottom = bottomContentPadding)
                .semantics {
                    contentDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(progress(), 0f..1f)
                    setProgress(action = onSetProgress)
                },
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 6.dp)
                    .fillMaxHeight()
                    .width(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 4.dp)
                    .offset { IntOffset(0, drawing().thumbTopPx.roundToInt() - topPx) }
                    .width(8.dp)
                    .height(FastScrollThumbHeight)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.82f))
                    .testTag("library-fast-scroll-thumb"),
            )
        }
    }
}

private fun LazyGridState.libraryHeaderBottom(): Int? {
    val layout = layoutInfo
    val lastHeader = layout.visibleItemsInfo.firstOrNull { it.index == LIBRARY_GRID_HEADER_COUNT - 1 } ?: return null
    return lastHeader.offset.y + layout.beforeContentPadding + lastHeader.size.height + layout.mainAxisItemSpacing
}

private fun fastScrollDragFraction(
    thumbTop: Float,
    trackTop: Float,
    lastThumbTop: Float,
    initialThumbTop: Float,
    initialFraction: Float,
): Float = when {
    thumbTop <= trackTop -> 0f
    thumbTop >= lastThumbTop -> 1f
    // Keep a re-grab continuous if the thumb is still returning to the resting position.
    thumbTop < initialThumbTop -> initialFraction * (thumbTop - trackTop) / (initialThumbTop - trackTop)
    thumbTop > initialThumbTop -> lerp(initialFraction, 1f, (thumbTop - initialThumbTop) / (lastThumbTop - initialThumbTop))
    else -> initialFraction
}

/** Use fractional rows so a partially visible item and the full-width headers count toward progress. */
private fun LazyGridState.fastScrollRange(): LibraryFastScrollRange {
    val layout = layoutInfo
    val columns = layout.maxSpan.coerceAtLeast(1)
    val lastRow = LibraryFastScrollRange.lastRow(layout.totalItemsCount, columns)
    val visible = layout.visibleItemsInfo
    val firstRow = visible.firstOrNull { it.index == firstVisibleItemIndex }?.row ?: 0
    val endOffset = layout.viewportEndOffset - layout.afterContentPadding
    val endItem = visible.lastOrNull { it.row >= 0 && it.offset.y <= endOffset }
    val firstPosition = firstRow + firstVisibleItemScrollOffset.toFloat() /
        layout.rowStride(firstRow, lastRow).coerceAtLeast(1)
    val endPosition = endItem?.let {
        val rowFraction = (endOffset - it.offset.y).toFloat() / layout.rowStride(it.row, lastRow).coerceAtLeast(1)
        it.row + rowFraction.coerceIn(0f, 1f)
    } ?: firstPosition
    return LibraryFastScrollRange(
        itemCount = layout.totalItemsCount,
        columns = columns,
        scrolledRows = firstPosition,
        remainingRows = (lastRow + 1 - endPosition).coerceAtLeast(0f),
    )
}

private fun LazyGridLayoutInfo.rowStride(row: Int, lastRow: Int): Int {
    val height = visibleItemsInfo.maxOfOrNull { if (it.row == row) it.size.height else 0 } ?: 0
    return if (height > 0 && row < lastRow) height + mainAxisItemSpacing else height
}

private fun LazyGridState.requestFastScroll(range: LibraryFastScrollRange, fraction: Float) {
    val layout = layoutInfo
    if (range.itemCount == 0 || layout.totalItemsCount != range.itemCount || layout.maxSpan != range.columns) return
    if (fraction >= 1f) {
        // Let the grid clamp an offset beyond the last row to the real bottom, even for a tall card.
        requestScrollToItem(range.itemCount - 1, Int.MAX_VALUE / 2)
        return
    }
    val targetRow = range.targetRow(fraction)
    val row = targetRow.toInt().coerceAtMost(range.lastRow)
    val offset = ((targetRow - row) * layout.rowStride(row, range.lastRow)).roundToInt()
    requestScrollToItem(range.firstItemInRow(row), offset)
}
