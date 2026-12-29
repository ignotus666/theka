package dev.daryl.folio.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun BoxScope.ListFastScrollbar(
    state: LazyListState,
    itemCount: Int,
    bubbleText: ((Int) -> String)? = null,
) {
    val scope = rememberCoroutineScope()

    val info by remember(state, itemCount) {
        derivedStateOf {
            val layout = state.layoutInfo
            val visibleItems = layout.visibleItemsInfo
            val spacing = layout.mainAxisItemSpacing
            val avgStep = if (visibleItems.isNotEmpty()) {
                (visibleItems.sumOf { it.size }.toFloat() / visibleItems.size + spacing).coerceAtLeast(1f)
            } else 1f
            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).coerceAtLeast(1)
            val totalContentPx = itemCount * avgStep + layout.beforeContentPadding + layout.afterContentPadding
            val maxScrollPx = (totalContentPx - viewport).coerceAtLeast(0f)
            val currentPx = (state.firstVisibleItemIndex * avgStep + state.firstVisibleItemScrollOffset).coerceAtLeast(0f)
            val canScroll = state.canScrollForward || state.canScrollBackward
            ScrollInfo(
                fraction = if (maxScrollPx > 1f) (currentPx / maxScrollPx).coerceIn(0f, 1f) else 0f,
                visibleRatio = (viewport / totalContentPx.coerceAtLeast(1f)).coerceIn(0f, 1f),
                scrollable = itemCount > 0 && canScroll && maxScrollPx > 24f,
                maxScrollPx = maxScrollPx,
                totalCount = itemCount,
                isScrolling = state.isScrollInProgress,
            )
        }
    }

    FastScrollbarImpl(
        info = info,
        onDispatchDelta = { deltaPx -> state.dispatchRawDelta(deltaPx) },
        onJumpToFraction = { f ->
            val layout = state.layoutInfo
            val visibleItems = layout.visibleItemsInfo
            val spacing = layout.mainAxisItemSpacing
            val avgStep = if (visibleItems.isNotEmpty()) {
                (visibleItems.sumOf { it.size }.toFloat() / visibleItems.size + spacing).coerceAtLeast(1f)
            } else 1f
            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).coerceAtLeast(1)
            val totalContentPx = itemCount * avgStep + layout.beforeContentPadding + layout.afterContentPadding
            val maxScrollPx = (totalContentPx - viewport).coerceAtLeast(0f)
            val targetPx = f * maxScrollPx
            val idx = (targetPx / avgStep).toInt().coerceIn(0, (itemCount - 1).coerceAtLeast(0))
            val offsetPx = (targetPx - idx * avgStep).roundToInt().coerceAtLeast(0)
            scope.launch { state.scrollToItem(idx, offsetPx) }
        },
        bubbleText = bubbleText,
    )
}

@Composable
fun BoxScope.GridFastScrollbar(
    state: LazyGridState,
    itemCount: Int,
    columns: Int = 0,
    bubbleText: ((Int) -> String)? = null,
) {
    val scope = rememberCoroutineScope()

    val info by remember(state, itemCount, columns) {
        derivedStateOf {
            val layout = state.layoutInfo
            val visibleItems = layout.visibleItemsInfo
            val spacing = layout.mainAxisItemSpacing
            val cols = if (columns > 0) {
                columns
            } else {
                val distinctRows = visibleItems.map { it.offset.y }.distinct().size.coerceAtLeast(1)
                (visibleItems.size.toFloat() / distinctRows).roundToInt().coerceAtLeast(1)
            }
            val rowStep = if (visibleItems.isNotEmpty()) {
                val rowHeights = visibleItems.groupBy { it.offset.y }.values.map { row ->
                    row.maxOf { it.size.height }
                }
                (rowHeights.average().toFloat() + spacing).coerceAtLeast(1f)
            } else 1f
            val totalRows = ceil(itemCount.toFloat() / cols).coerceAtLeast(1f)
            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).coerceAtLeast(1)
            val totalContentPx = totalRows * rowStep + layout.beforeContentPadding + layout.afterContentPadding
            val maxScrollPx = (totalContentPx - viewport).coerceAtLeast(0f)
            val firstRow = state.firstVisibleItemIndex.toFloat() / cols
            val currentPx = (firstRow * rowStep + state.firstVisibleItemScrollOffset).coerceAtLeast(0f)
            val canScroll = state.canScrollForward || state.canScrollBackward
            ScrollInfo(
                fraction = if (maxScrollPx > 1f) (currentPx / maxScrollPx).coerceIn(0f, 1f) else 0f,
                visibleRatio = (viewport / totalContentPx.coerceAtLeast(1f)).coerceIn(0f, 1f),
                scrollable = itemCount > 0 && canScroll && maxScrollPx > 24f,
                maxScrollPx = maxScrollPx,
                totalCount = itemCount,
                isScrolling = state.isScrollInProgress,
            )
        }
    }

    FastScrollbarImpl(
        info = info,
        onDispatchDelta = { deltaPx -> state.dispatchRawDelta(deltaPx) },
        onJumpToFraction = { f ->
            val layout = state.layoutInfo
            val visibleItems = layout.visibleItemsInfo
            val spacing = layout.mainAxisItemSpacing
            val cols = if (columns > 0) {
                columns
            } else {
                val distinctRows = visibleItems.map { it.offset.y }.distinct().size.coerceAtLeast(1)
                (visibleItems.size.toFloat() / distinctRows).roundToInt().coerceAtLeast(1)
            }
            val rowStep = if (visibleItems.isNotEmpty()) {
                val rowHeights = visibleItems.groupBy { it.offset.y }.values.map { row ->
                    row.maxOf { it.size.height }
                }
                (rowHeights.average().toFloat() + spacing).coerceAtLeast(1f)
            } else 1f
            val totalRows = ceil(itemCount.toFloat() / cols).coerceAtLeast(1f)
            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).coerceAtLeast(1)
            val totalContentPx = totalRows * rowStep + layout.beforeContentPadding + layout.afterContentPadding
            val maxScrollPx = (totalContentPx - viewport).coerceAtLeast(0f)
            val targetPx = f * maxScrollPx
            val rowIdx = (targetPx / rowStep).toInt().coerceAtLeast(0)
            val itemIdx = (rowIdx * cols).coerceIn(0, (itemCount - 1).coerceAtLeast(0))
            val offsetPx = (targetPx - rowIdx * rowStep).roundToInt().coerceAtLeast(0)
            scope.launch { state.scrollToItem(itemIdx, offsetPx) }
        },
        bubbleText = bubbleText,
    )
}

private data class ScrollInfo(
    val fraction: Float,
    val visibleRatio: Float,
    val scrollable: Boolean,
    val maxScrollPx: Float,
    val totalCount: Int,
    val isScrolling: Boolean,
)

@Composable
private fun BoxScope.FastScrollbarImpl(
    info: ScrollInfo,
    onDispatchDelta: (Float) -> Float,
    onJumpToFraction: (Float) -> Unit,
    bubbleText: ((Int) -> String)?,
) {
    if (!info.scrollable) return

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lockedMaxScrollPx by remember { mutableFloatStateOf(1f) }
    var trackHeightPx by remember { mutableIntStateOf(1) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(info.isScrolling, dragging) {
        if (info.isScrolling || dragging) {
            visible = true
        } else {
            delay(2500)
            visible = false
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 120 else 320),
        label = "scrollbarAlpha",
    )
    val thumbWidth by animateDpAsState(if (dragging) 15.dp else 11.dp, label = "thumbWidth")

    val fraction = if (dragging) dragFraction else info.fraction

    val density = LocalDensity.current
    val thumbHeightDp = with(density) {
        val proportional = info.visibleRatio * trackHeightPx
        proportional.toDp().coerceIn(56.dp, 112.dp)
    }
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val travelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
    val thumbOffsetY = (fraction * travelPx).roundToInt()

    val currentIndex = (fraction * (info.totalCount - 1).coerceAtLeast(0))
        .roundToInt()
        .coerceIn(0, (info.totalCount - 1).coerceAtLeast(0))

    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = 8.dp, bottom = 16.dp)
            .alpha(alpha),
    ) {
        if (dragging && bubbleText != null) {
            val label = bubbleText(currentIndex)
            if (label.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset {
                            IntOffset(
                                x = -(54.dp.roundToPx()),
                                y = thumbOffsetY.coerceIn(0, (trackHeightPx - 44.dp.roundToPx()).coerceAtLeast(0)),
                            )
                        },
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // Generous 48dp touch strip so the scrollbar is effortless to grab
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(48.dp)
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) }
                .pointerInput(info.totalCount, trackHeightPx, visible) {
                    if (!visible && !dragging) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { start ->
                            dragging = true
                            lockedMaxScrollPx = info.maxScrollPx.coerceAtLeast(1f)
                            val f = ((start.y - thumbHeightPx / 2f) / travelPx).coerceIn(0f, 1f)
                            dragFraction = f
                            // If user grabbed far from the current thumb, jump smoothly to that spot first
                            if (kotlin.math.abs(f - info.fraction) > 0.06f) {
                                onJumpToFraction(f)
                            }
                        },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val newF = (dragFraction + dragAmount / travelPx).coerceIn(0f, 1f)
                            val deltaF = newF - dragFraction
                            dragFraction = newF
                            if (newF <= 0.001f) {
                                onJumpToFraction(0f)
                            } else if (newF >= 0.999f) {
                                onJumpToFraction(1f)
                            } else if (deltaF != 0f) {
                                onDispatchDelta(deltaF * lockedMaxScrollPx)
                            }
                        },
                    )
                },
        ) {
            // Wider, tactile scrollbar handle pill
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 3.dp)
                    .offset { IntOffset(0, thumbOffsetY) }
                    .size(width = thumbWidth, height = thumbHeightDp)
                    .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(
                        if (dragging) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
            )
        }
    }
}
