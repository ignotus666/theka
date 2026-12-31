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
import androidx.compose.runtime.rememberUpdatedState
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

    val metrics by remember(state, itemCount) {
        derivedStateOf {
            val layout = state.layoutInfo
            val visibleItems = layout.visibleItemsInfo
            val spacing = layout.mainAxisItemSpacing
            val avgStep = if (visibleItems.isNotEmpty()) {
                var sum = 0
                for (i in visibleItems.indices) sum += visibleItems[i].size
                (sum.toFloat() / visibleItems.size + spacing).coerceAtLeast(1f)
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
                stepPx = avgStep,
                cols = 1,
            )
        }
    }

    FastScrollbarImpl(
        info = metrics,
        onDispatchDelta = { deltaPx -> state.dispatchRawDelta(deltaPx) },
        onJumpToFraction = { f ->
            val targetPx = f * metrics.maxScrollPx
            val idx = (targetPx / metrics.stepPx).toInt().coerceIn(0, (itemCount - 1).coerceAtLeast(0))
            val offsetPx = (targetPx - idx * metrics.stepPx).roundToInt().coerceAtLeast(0)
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

    val metrics by remember(state, itemCount, columns) {
        derivedStateOf {
            val layout = state.layoutInfo
            val visibleItems = layout.visibleItemsInfo
            val spacing = layout.mainAxisItemSpacing
            var rowCount = 0
            var rowHeightSum = 0
            var lastRowY = Int.MIN_VALUE
            var curRowMaxH = 0
            for (i in visibleItems.indices) {
                val item = visibleItems[i]
                val y = item.offset.y
                val h = item.size.height
                if (y != lastRowY) {
                    if (rowCount > 0) rowHeightSum += curRowMaxH
                    lastRowY = y
                    curRowMaxH = h
                    rowCount++
                } else if (h > curRowMaxH) {
                    curRowMaxH = h
                }
            }
            if (rowCount > 0) rowHeightSum += curRowMaxH
            val cols = if (columns > 0) {
                columns
            } else {
                (visibleItems.size.toFloat() / rowCount.coerceAtLeast(1)).roundToInt().coerceAtLeast(1)
            }
            val rowStep = if (rowCount > 0) {
                (rowHeightSum.toFloat() / rowCount + spacing).coerceAtLeast(1f)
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
                stepPx = rowStep,
                cols = cols,
            )
        }
    }

    FastScrollbarImpl(
        info = metrics,
        onDispatchDelta = { deltaPx -> state.dispatchRawDelta(deltaPx) },
        onJumpToFraction = { f ->
            val targetPx = f * metrics.maxScrollPx
            val rowIdx = (targetPx / metrics.stepPx).toInt().coerceAtLeast(0)
            val itemIdx = (rowIdx * metrics.cols).coerceIn(0, (itemCount - 1).coerceAtLeast(0))
            val offsetPx = (targetPx - rowIdx * metrics.stepPx).roundToInt().coerceAtLeast(0)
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
    val stepPx: Float,
    val cols: Int,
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

    val latestInfo by rememberUpdatedState(info)
    val latestThumbOffsetY by rememberUpdatedState(thumbOffsetY)
    val latestTravelPx by rememberUpdatedState(travelPx)
    val latestOnDispatchDelta by rememberUpdatedState(onDispatchDelta)
    val latestOnJumpToFraction by rememberUpdatedState(onJumpToFraction)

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

        // Non-interactive track measurement container (never blocks taps behind it!)
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(44.dp)
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) },
        ) {
            // Touch handling is attached ONLY to the thumb itself and ONLY while visible/dragging,
            // so taps along the right edge of lists and grids are never swallowed.
            var grabOffsetY by remember { mutableFloatStateOf(0f) }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(0, thumbOffsetY) }
                    .size(width = 44.dp, height = thumbHeightDp)
                    .then(
                        if (visible || dragging) {
                            Modifier.pointerInput(info.totalCount) {
                                detectVerticalDragGestures(
                                    onDragStart = { start ->
                                        dragging = true
                                        grabOffsetY = start.y
                                        val curInfo = latestInfo
                                        lockedMaxScrollPx = curInfo.maxScrollPx.coerceAtLeast(1f)
                                        dragFraction = curInfo.fraction
                                    },
                                    onDragEnd = { dragging = false },
                                    onDragCancel = { dragging = false },
                                    onVerticalDrag = { change, _ ->
                                        change.consume()
                                        val trackY = latestThumbOffsetY + change.position.y - grabOffsetY
                                        val newF = (trackY / latestTravelPx).coerceIn(0f, 1f)
                                        val deltaF = newF - dragFraction
                                        dragFraction = newF
                                        if (newF <= 0.001f) {
                                            latestOnJumpToFraction(0f)
                                        } else if (newF >= 0.999f) {
                                            latestOnJumpToFraction(1f)
                                        } else if (deltaF != 0f) {
                                            latestOnDispatchDelta(deltaF * lockedMaxScrollPx)
                                        }
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.CenterEnd,
            ) {
                // Wider, tactile scrollbar handle pill
                Box(
                    Modifier
                        .padding(end = 3.dp)
                        .size(width = thumbWidth, height = thumbHeightDp)
                        .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 4.dp, bottomEnd = 4.dp))
                        .background(
                            if (dragging) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        ),
                )
            }
        }
    }
}
