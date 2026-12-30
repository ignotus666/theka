package dev.daryl.folio.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Environment
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.PhotoEditorEngine
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

private enum class CollageLayout(val label: String) {
    GRID("Grid"),
    HORIZONTAL("Side by side"),
    VERTICAL("Vertical strip"),
    HERO("Hero + side"),
}

private enum class CollageAspect(val label: String, val icon: ImageVector) {
    SQUARE("Square", Icons.Rounded.CropSquare),
    PORTRAIT("Portrait", Icons.Rounded.CropPortrait),
    LANDSCAPE("Landscape", Icons.Rounded.CropLandscape),
}

private val COLLAGE_BG_COLORS = listOf(
    Color.White,
    Color(0xFF101214),
    Color(0xFF27272A),
    Color(0xFFF5F0E6),
    Color(0xFF0F292E),
)

@Composable
fun CollageScreen(vm: MainViewModel, screen: Screen.Collage) {
    val view = LocalView.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val primaryColor = MaterialTheme.colorScheme.primary

    var orderedItems by remember(screen.items) { mutableStateOf(screen.items) }
    var bitmaps by remember(screen.items) { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var layout by remember { mutableStateOf(CollageLayout.GRID) }
    var aspect by remember { mutableStateOf(CollageAspect.SQUARE) }
    var spacing by remember { mutableFloatStateOf(16f) }
    var cornerRadius by remember { mutableFloatStateOf(18f) }
    var bgColor by remember { mutableStateOf(Color.White) }

    // Hold-and-drag photo swap state
    var previewBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var draggingIdx by remember { mutableStateOf<Int?>(null) }
    var hoverIdx by remember { mutableStateOf<Int?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }

    BackHandler { vm.back() }

    LaunchedEffect(screen.items) {
        bitmaps = withContext(Dispatchers.IO) {
            screen.items.mapNotNull { item ->
                runCatching { PhotoEditorEngine.decodeBitmap(item.file, maxDim = 1200) }
                    .getOrNull()?.let { item.path to it }
            }.toMap()
        }
    }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(orderedItems, bitmaps, layout, aspect, spacing, cornerRadius, bgColor) {
        val imgs = orderedItems.mapNotNull { bitmaps[it.path] }
        if (imgs.size < 2) {
            previewBitmap = null
        } else {
            val bgArgb = bgColor.toArgb()
            previewBitmap = withContext(Dispatchers.Default) {
                renderCollage(
                    imgs,
                    layout,
                    aspect,
                    targetSize = 1200,
                    spacingPx = spacing,
                    cornerPx = cornerRadius,
                    bgArgb = bgArgb,
                )
            }
        }
    }

    val screenCells = remember(previewBoxSize, orderedItems.size, layout, aspect, spacing) {
        val (cw, ch) = computeCollageDimensions(aspect, targetSize = 1200)
        val fit = fitCollageRect(previewBoxSize, cw, ch)
        if (fit.width <= 0f || fit.height <= 0f || orderedItems.isEmpty()) {
            emptyList()
        } else {
            val sx = fit.width / cw.toFloat()
            val sy = fit.height / ch.toFloat()
            computeCellRects(orderedItems.size, layout, cw.toFloat(), ch.toFloat(), spacing).map { r ->
                ComposeRect(
                    left = fit.left + r.left * sx,
                    top = fit.top + r.top * sy,
                    right = fit.left + r.right * sx,
                    bottom = fit.top + r.bottom * sy,
                )
            }
        }
    }

    val latestCells by rememberUpdatedState(screenCells)
    val latestItems by rememberUpdatedState(orderedItems)
    val dragThumbPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 235 } }
    val dragClipPath = remember { Path() }
    val dragDstRect = remember { RectF() }

    val previewPane: @Composable (Modifier) -> Unit = { mod ->
        Column(
            mod.padding(horizontal = 16.dp, vertical = if (isLandscape) 8.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { previewBoxSize = it }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                val hit = latestCells.indexOfFirst { it.contains(offset) }
                                if (hit >= 0) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    draggingIdx = hit
                                    hoverIdx = hit
                                    dragPos = offset
                                }
                            },
                            onDrag = { change, dragAmount ->
                                if (draggingIdx == null) return@detectDragGesturesAfterLongPress
                                change.consume()
                                val nextPos = dragPos + dragAmount
                                dragPos = nextPos
                                val target = latestCells.indexOfFirst { it.contains(nextPos) }
                                if (target >= 0 && target != hoverIdx) {
                                    hoverIdx = target
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            },
                            onDragEnd = {
                                val from = draggingIdx
                                val to = hoverIdx
                                val list = latestItems
                                if (from != null && to != null && from != to &&
                                    from in list.indices && to in list.indices
                                ) {
                                    val mutable = list.toMutableList()
                                    val tmp = mutable[from]
                                    mutable[from] = mutable[to]
                                    mutable[to] = tmp
                                    orderedItems = mutable
                                }
                                draggingIdx = null
                                hoverIdx = null
                            },
                            onDragCancel = {
                                draggingIdx = null
                                hoverIdx = null
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                val preview = previewBitmap
                if (preview == null) {
                    CircularProgressIndicator()
                } else {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = "Collage preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )

                    val activeDrag = draggingIdx
                    if (activeDrag != null && activeDrag in screenCells.indices) {
                        val draggedBmp = orderedItems.getOrNull(activeDrag)?.let { bitmaps[it.path] }
                        val targetCell = hoverIdx?.takeIf { it != activeDrag && it in screenCells.indices }
                        Canvas(Modifier.fillMaxSize()) {
                            val srcCell = screenCells[activeDrag]
                            val rPx = 10.dp.toPx()

                            // Dim source cell
                            drawRoundRect(
                                color = Color.Black.copy(alpha = 0.50f),
                                topLeft = Offset(srcCell.left, srcCell.top),
                                size = Size(srcCell.width, srcCell.height),
                                cornerRadius = CornerRadius(rPx, rPx),
                            )
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.85f),
                                topLeft = Offset(srcCell.left, srcCell.top),
                                size = Size(srcCell.width, srcCell.height),
                                cornerRadius = CornerRadius(rPx, rPx),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                                ),
                            )

                            // Highlight drop target cell
                            if (targetCell != null) {
                                val dstCell = screenCells[targetCell]
                                drawRoundRect(
                                    color = primaryColor.copy(alpha = 0.25f),
                                    topLeft = Offset(dstCell.left, dstCell.top),
                                    size = Size(dstCell.width, dstCell.height),
                                    cornerRadius = CornerRadius(rPx, rPx),
                                )
                                drawRoundRect(
                                    color = primaryColor,
                                    topLeft = Offset(dstCell.left, dstCell.top),
                                    size = Size(dstCell.width, dstCell.height),
                                    cornerRadius = CornerRadius(rPx, rPx),
                                    style = Stroke(width = 3.5.dp.toPx()),
                                )
                            }

                            // Floating thumbnail under finger
                            if (draggedBmp != null) {
                                val cardW = (srcCell.width * 0.72f).coerceIn(84.dp.toPx(), 160.dp.toPx())
                                val cardH = (srcCell.height * 0.72f).coerceIn(84.dp.toPx(), 160.dp.toPx())
                                val left = dragPos.x - cardW / 2f
                                val top = dragPos.y - cardH / 2f
                                dragDstRect.set(left, top, left + cardW, top + cardH)
                                val srcR = centerCropRect(draggedBmp.width, draggedBmp.height, cardW / cardH.coerceAtLeast(1f))
                                val native = drawContext.canvas.nativeCanvas
                                native.save()
                                dragClipPath.reset()
                                dragClipPath.addRoundRect(dragDstRect, rPx, rPx, Path.Direction.CW)
                                native.clipPath(dragClipPath)
                                native.drawBitmap(draggedBmp, srcR, dragDstRect, dragThumbPaint)
                                native.restore()
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(left, top),
                                    size = Size(cardW, cardH),
                                    cornerRadius = CornerRadius(rPx, rPx),
                                    style = Stroke(width = 2.5.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }

            Text(
                t("Hold and drag a photo onto another to swap"),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }

    val controlsContent: @Composable () -> Unit = {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 4.dp),
        ) {
            items(CollageLayout.entries) { opt ->
                FilterChip(
                    selected = opt == layout,
                    onClick = { layout = opt },
                    label = { Text(t(opt.label)) },
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 6.dp),
        ) {
            items(CollageAspect.entries) { opt ->
                FilterChip(
                    selected = opt == aspect,
                    onClick = { aspect = opt },
                    leadingIcon = { Icon(opt.icon, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(t(opt.label)) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Gap"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f), modifier = Modifier.width(64.dp))
            Slider(value = spacing, onValueChange = { spacing = it }, valueRange = 0f..36f, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Corners"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f), modifier = Modifier.width(64.dp))
            Slider(value = cornerRadius, onValueChange = { cornerRadius = it }, valueRange = 0f..48f, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(t("Border"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f), modifier = Modifier.width(64.dp))
            COLLAGE_BG_COLORS.forEach { swatch ->
                val selected = swatch == bgColor
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                            shape = CircleShape,
                        )
                        .clickable { bgColor = swatch },
                )
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF101214))) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                .padding(horizontal = 4.dp, vertical = if (isLandscape) 2.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.Rounded.Close, "Close", tint = Color.White)
            }
            Text(
                t("Create collage (${orderedItems.size})"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            IconButton(onClick = { orderedItems = orderedItems.shuffled() }) {
                Icon(Icons.Rounded.Shuffle, "Shuffle order", tint = Color.White)
            }
            TextButton(
                enabled = previewBitmap != null,
                onClick = {
                    val imgs = orderedItems.mapNotNull { bitmaps[it.path] }
                    if (imgs.size >= 2) {
                        val snapLayout = layout
                        val snapAspect = aspect
                        val snapSpacing = spacing * 1.8f
                        val snapCorner = cornerRadius * 1.8f
                        val snapBg = bgColor.toArgb()
                        val dest = orderedItems.firstOrNull()?.file?.parentFile
                            ?: File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Theka Collages")
                        vm.saveCollage(dest) {
                            renderCollage(
                                imgs,
                                snapLayout,
                                snapAspect,
                                targetSize = 2200,
                                spacingPx = snapSpacing,
                                cornerPx = snapCorner,
                                bgArgb = snapBg,
                            )
                        }
                    }
                },
            ) {
                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(t("Save"))
            }
        }

        if (isLandscape) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                previewPane(Modifier.weight(1.3f).fillMaxHeight())
                VerticalDivider(color = Color.White.copy(alpha = 0.1f))
                Surface(
                    color = Color(0xFF1A1D21),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        controlsContent()
                    }
                }
            }
        } else {
            previewPane(Modifier.weight(1f).fillMaxWidth())
            Surface(color = Color(0xFF1A1D21)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    controlsContent()
                }
            }
        }
    }
}

private fun computeCollageDimensions(aspect: CollageAspect, targetSize: Int): Pair<Int, Int> = when (aspect) {
    CollageAspect.SQUARE -> targetSize to targetSize
    CollageAspect.PORTRAIT -> (targetSize * 0.75f).roundToInt() to targetSize
    CollageAspect.LANDSCAPE -> targetSize to (targetSize * 0.75f).roundToInt()
}

private fun fitCollageRect(box: IntSize, bmpW: Int, bmpH: Int): ComposeRect {
    if (box.width <= 0 || box.height <= 0 || bmpW <= 0 || bmpH <= 0) return ComposeRect.Zero
    val scale = minOf(box.width.toFloat() / bmpW, box.height.toFloat() / bmpH)
    val w = bmpW * scale
    val h = bmpH * scale
    val l = (box.width - w) / 2f
    val t = (box.height - h) / 2f
    return ComposeRect(l, t, l + w, t + h)
}

private fun renderCollage(
    images: List<Bitmap>,
    layout: CollageLayout,
    aspect: CollageAspect,
    targetSize: Int,
    spacingPx: Float,
    cornerPx: Float,
    bgArgb: Int,
): Bitmap {
    val n = images.size
    val (outW, outH) = computeCollageDimensions(aspect, targetSize)
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    canvas.drawColor(bgArgb)

    val rects = computeCellRects(n, layout, outW.toFloat(), outH.toFloat(), spacingPx)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    for (i in images.indices) {
        val dst = rects.getOrNull(i) ?: continue
        val bmp = images[i]
        canvas.save()
        if (cornerPx > 0.5f) {
            val clipPath = Path().apply { addRoundRect(dst, cornerPx, cornerPx, Path.Direction.CW) }
            canvas.clipPath(clipPath)
        }
        val src = centerCropRect(bmp.width, bmp.height, dst.width() / dst.height().coerceAtLeast(1f))
        canvas.drawBitmap(bmp, src, dst, paint)
        canvas.restore()
    }
    return out
}

private fun computeCellRects(n: Int, layout: CollageLayout, w: Float, h: Float, gap: Float): List<RectF> {
    val res = mutableListOf<RectF>()
    when (layout) {
        CollageLayout.HORIZONTAL -> {
            val cellW = (w - gap * (n + 1)) / n
            val cellH = h - gap * 2
            for (i in 0 until n) {
                val l = gap + i * (cellW + gap)
                res += RectF(l, gap, l + cellW, gap + cellH)
            }
        }
        CollageLayout.VERTICAL -> {
            val cellW = w - gap * 2
            val cellH = (h - gap * (n + 1)) / n
            for (i in 0 until n) {
                val t = gap + i * (cellH + gap)
                res += RectF(gap, t, gap + cellW, t + cellH)
            }
        }
        CollageLayout.HERO -> {
            val heroW = (w - gap * 3) * 0.58f
            res += RectF(gap, gap, gap + heroW, h - gap)
            val rest = (n - 1).coerceAtLeast(1)
            val sideL = gap * 2 + heroW
            val sideW = w - sideL - gap
            val sideH = (h - gap * (rest + 1)) / rest
            for (i in 0 until rest) {
                val t = gap + i * (sideH + gap)
                res += RectF(sideL, t, sideL + sideW, t + sideH)
            }
        }
        CollageLayout.GRID -> {
            val cols = if (n <= 2) 2 else if (n <= 4) 2 else 3
            val rows = ceil(n.toFloat() / cols).toInt()
            val cellH = (h - gap * (rows + 1)) / rows
            var idx = 0
            for (r in 0 until rows) {
                val itemsInRow = if (r == rows - 1) n - idx else cols
                val cellW = (w - gap * (itemsInRow + 1)) / itemsInRow
                val t = gap + r * (cellH + gap)
                for (c in 0 until itemsInRow) {
                    val l = gap + c * (cellW + gap)
                    res += RectF(l, t, l + cellW, t + cellH)
                    idx++
                }
            }
        }
    }
    return res
}

private fun centerCropRect(bmpW: Int, bmpH: Int, targetAspect: Float): Rect {
    val srcAspect = bmpW.toFloat() / bmpH.coerceAtLeast(1)
    return if (srcAspect > targetAspect) {
        val newW = (bmpH * targetAspect).roundToInt().coerceIn(1, bmpW)
        val x = (bmpW - newW) / 2
        Rect(x, 0, x + newW, bmpH)
    } else {
        val newH = (bmpW / targetAspect).roundToInt().coerceIn(1, bmpH)
        val y = (bmpH - newH) / 2
        Rect(0, y, bmpW, y + newH)
    }
}
