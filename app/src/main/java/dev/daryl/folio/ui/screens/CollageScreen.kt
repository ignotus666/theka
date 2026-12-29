package dev.daryl.folio.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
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

private val COLLAGE_BG_COLORS = listOf(
    Color.White,
    Color(0xFF101214),
    Color(0xFF27272A),
    Color(0xFFF5F0E6),
    Color(0xFF0F292E),
)

@Composable
fun CollageScreen(vm: MainViewModel, screen: Screen.Collage) {
    var orderedItems by remember(screen.items) { mutableStateOf(screen.items) }
    var bitmaps by remember(screen.items) { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var layout by remember { mutableStateOf(CollageLayout.GRID) }
    var spacing by remember { mutableFloatStateOf(16f) }
    var cornerRadius by remember { mutableFloatStateOf(18f) }
    var bgColor by remember { mutableStateOf(Color.White) }

    BackHandler { vm.back() }

    LaunchedEffect(screen.items) {
        bitmaps = withContext(Dispatchers.IO) {
            screen.items.mapNotNull { item ->
                runCatching { PhotoEditorEngine.decodeBitmap(item.file, maxDim = 1200) }
                    .getOrNull()?.let { item.path to it }
            }.toMap()
        }
    }

    val previewBitmap = remember(orderedItems, bitmaps, layout, spacing, cornerRadius, bgColor) {
        val imgs = orderedItems.mapNotNull { bitmaps[it.path] }
        if (imgs.size < 2) null
        else renderCollage(imgs, layout, targetSize = 1200, spacingPx = spacing, cornerPx = cornerRadius, bgArgb = bgColor.toArgb())
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF101214))) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 6.dp),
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
                        val full = renderCollage(
                            imgs,
                            layout,
                            targetSize = 2200,
                            spacingPx = spacing * 1.8f,
                            cornerPx = cornerRadius * 1.8f,
                            bgArgb = bgColor.toArgb(),
                        )
                        val dest = orderedItems.firstOrNull()?.file?.parentFile
                            ?: File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Theka Collages")
                        vm.saveCollageBitmap(full, dest)
                    }
                },
            ) {
                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(t("Save"))
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (previewBitmap == null) {
                CircularProgressIndicator()
            } else {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Collage preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Surface(color = Color(0xFF1A1D21)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 6.dp),
                ) {
                    items(CollageLayout.entries) { opt ->
                        FilterChip(
                            selected = opt == layout,
                            onClick = { layout = opt },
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
        }
    }
}

private fun renderCollage(
    images: List<Bitmap>,
    layout: CollageLayout,
    targetSize: Int,
    spacingPx: Float,
    cornerPx: Float,
    bgArgb: Int,
): Bitmap {
    val n = images.size
    val (outW, outH) = when (layout) {
        CollageLayout.GRID -> targetSize to targetSize
        CollageLayout.HORIZONTAL -> targetSize to (targetSize * 0.62f).roundToInt()
        CollageLayout.VERTICAL -> (targetSize * 0.62f).roundToInt() to targetSize
        CollageLayout.HERO -> targetSize to (targetSize * 0.85f).roundToInt()
    }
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
