package dev.daryl.folio.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class PhotoFilter(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    CRISP("Crisp"),
    WARM("Warm"),
    SUNSET("Sunset"),
    COOL("Cool"),
    EMERALD("Emerald"),
    VINTAGE("Vintage"),
    FADE("Fade"),
    BW("B&W"),
    NOIR("Noir"),
    SEPIA("Sepia"),
    DRAMATIC("Dramatic"),
}

enum class BrushMode(val label: String) {
    PEN("Pen"),
    HIGHLIGHTER("Highlight"),
    ARROW("Arrow"),
    LINE("Line"),
    RECT("Box"),
    OVAL("Circle"),
    CLONE("Heal"),
    PIXELATE("Blur"),
    ERASER("Erase"),
}

val BrushMode.isShape: Boolean
    get() = this == BrushMode.ARROW || this == BrushMode.LINE || this == BrushMode.RECT || this == BrushMode.OVAL

enum class BlurShape(val label: String) {
    BRUSH("Brush"),
    RECT("Box"),
    OVAL("Circle"),
    AREA("Area"),
}

enum class ExportFormat(val label: String) {
    JPEG("JPG"),
    WEBP("WebP"),
    PNG("PNG"),
}

enum class DocCleanMode(val label: String) {
    OFF("Off"),
    COLOUR("Colour"),
    BW("B&W"),
    HIGH_CONTRAST("Sharp B&W"),
}

data class NormPoint(val x: Float, val y: Float)

data class DrawStroke(
    val points: List<NormPoint>,
    val colorArgb: Int,
    /** Brush diameter as a fraction of the image's shortest side (e.g. 0.015f). */
    val widthFraction: Float,
    val mode: BrushMode,
    val softEdge: Boolean = false,
    /** Normalized source-to-target offset for BrushMode.CLONE (source = point + offset). */
    val cloneOffsetX: Float = 0f,
    val cloneOffsetY: Float = 0f,
    /** Fill shape when mode == BrushMode.PIXELATE (brush, box, circle, or freehand closed area). */
    val blurShape: BlurShape = BlurShape.BRUSH,
)

enum class TextBgStyle(val label: String) {
    NONE("No box"),
    DARK("Dark pill"),
    LIGHT("Light pill"),
    SPEECH_LEFT("Speech ↙"),
    SPEECH_RIGHT("Speech ↘"),
    THOUGHT("Thought"),
}

data class TextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    /** Normalized center position in [0..1] of the rotated/flipped image. */
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val colorArgb: Int = Color.WHITE,
    val bgStyle: TextBgStyle = TextBgStyle.DARK,
    /** Font size as a fraction of the image's shortest side (e.g. 0.06f). */
    val sizeFraction: Float = 0.065f,
)

enum class CutoutMode(val label: String) {
    KEEP_INSIDE("Keep inside"),
    CUT_INSIDE("Cut inside"),
    BLUR_BACKGROUND("Blur background"),
}

data class CutoutSelection(
    /** Closed polygon points in normalized [0..1] coordinates of the rotated/flipped image. */
    val points: List<NormPoint>,
    val mode: CutoutMode = CutoutMode.KEEP_INSIDE,
    /** Feather/soft-edge radius in logical pixels (0f..40f). */
    val featherPx: Float = 4f,
    /** Background blur strength when mode == BLUR_BACKGROUND (4f..32f). */
    val blurStrength: Float = 16f,
    /** When true and mode == KEEP_INSIDE, crops transparent margins tightly around the cutout. */
    val trimToBounds: Boolean = true,
) {
    val keepInside: Boolean get() = mode == CutoutMode.KEEP_INSIDE
    val producesTransparency: Boolean get() = mode != CutoutMode.BLUR_BACKGROUND
}

data class ImageOverlay(
    val id: String = UUID.randomUUID().toString(),
    val path: String,
    /** Normalized center position in [0..1] of the rotated/flipped image. */
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    /** Width of the overlay as a fraction of the base image width. */
    val scaleFraction: Float = 0.42f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f,
    val flipH: Boolean = false,
)

sealed interface WarpOp {
    /** 2-finger squeeze/stretch distortion between two points. */
    data class PinchStretch(
        val cx: Float,
        val cy: Float,
        val radius: Float,
        val ax: Float,
        val ay: Float,
        val amount: Float,
    ) : WarpOp

    /** 1-finger directional push/liquify smudge. */
    data class Push(
        val x: Float,
        val y: Float,
        val dx: Float,
        val dy: Float,
        val radius: Float,
    ) : WarpOp
}

data class WarpGesture(val ops: List<WarpOp>)

data class PhotoEditState(
    val rotationDegrees: Int = 0, // 0, 90, 180, 270
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    /** Normalized crop rect in [0f..1f] of the rotated/flipped image. */
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val brightness: Float = 0f,   // -1f..1f
    val contrast: Float = 0f,     // -1f..1f
    val saturation: Float = 0f,   // -1f..1f
    val warmth: Float = 0f,       // -1f..1f
    val shadows: Float = 0f,      // -1f..1f
    val highlights: Float = 0f,   // -1f..1f
    val sharpen: Float = 0f,      // 0f..1f
    val vignette: Float = 0f,     // 0f..1f
    val filter: PhotoFilter = PhotoFilter.ORIGINAL,
    val splashColorArgb: Int? = null,
    val splashTolerance: Float = 0.22f, // 0.06f..0.50f
    val splashInvert: Boolean = false,
    val docCleanMode: DocCleanMode = DocCleanMode.OFF,
    /** Controls how aggressively grey paper & shadows snap to pure white (0f..1f). */
    val docCleanWhiten: Float = 0.72f,
    /** Controls ink darkness and text crispness (0f..1f). */
    val docCleanContrast: Float = 0.55f,
    val strokes: List<DrawStroke> = emptyList(),
    val texts: List<TextOverlay> = emptyList(),
    val cutout: CutoutSelection? = null,
    val imageOverlays: List<ImageOverlay> = emptyList(),
    val warpGestures: List<WarpGesture> = emptyList(),
) {
    val isCropped: Boolean
        get() = cropLeft > 0.005f || cropTop > 0.005f || cropRight < 0.995f || cropBottom < 0.995f

    val hasPixelAdjustments: Boolean
        get() = docCleanMode != DocCleanMode.OFF ||
            abs(shadows) > 0.005f || abs(highlights) > 0.005f || sharpen > 0.005f || splashColorArgb != null

    val hasChanges: Boolean
        get() = rotationDegrees % 360 != 0 || flipH || flipV || isCropped ||
            brightness != 0f || contrast != 0f || saturation != 0f || warmth != 0f ||
            abs(shadows) > 0.005f || abs(highlights) > 0.005f || sharpen > 0.005f ||
            vignette > 0.005f || filter != PhotoFilter.ORIGINAL || splashColorArgb != null ||
            docCleanMode != DocCleanMode.OFF ||
            strokes.isNotEmpty() || texts.isNotEmpty() ||
            cutout != null || imageOverlays.isNotEmpty() || warpGestures.isNotEmpty()
}

object PhotoEditorEngine {

    /** Builds a combined 4x5 Android ColorMatrix matching the live preview & final export. */
    fun buildColorMatrix(state: PhotoEditState): ColorMatrix {
        val m = ColorMatrix()

        // 1. Preset filter
        when (state.filter) {
            PhotoFilter.ORIGINAL -> Unit
            PhotoFilter.VIVID -> {
                m.postConcat(ColorMatrix().apply { setSaturation(1.38f) })
                m.postConcat(contrastMatrix(1.12f))
            }
            PhotoFilter.CRISP -> {
                m.postConcat(contrastMatrix(1.18f))
                m.postConcat(ColorMatrix().apply { setSaturation(1.10f) })
                m.postConcat(brightnessMatrix(6f))
            }
            PhotoFilter.WARM -> {
                m.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.10f, 0f, 0f, 0f, 8f,
                            0f, 1.02f, 0f, 0f, 2f,
                            0f, 0f, 0.88f, 0f, -6f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
            }
            PhotoFilter.SUNSET -> {
                m.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.18f, 0.04f, 0f, 0f, 12f,
                            0f, 0.98f, 0.04f, 0f, 2f,
                            0f, 0f, 0.86f, 0f, 6f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
            }
            PhotoFilter.COOL -> {
                m.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.90f, 0f, 0f, 0f, -5f,
                            0f, 1.00f, 0f, 0f, 0f,
                            0f, 0f, 1.14f, 0f, 10f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
            }
            PhotoFilter.EMERALD -> {
                m.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.88f, 0f, 0f, 0f, -4f,
                            0f, 1.08f, 0.03f, 0f, 6f,
                            0f, 0.04f, 1.06f, 0f, 4f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
            }
            PhotoFilter.VINTAGE -> {
                m.postConcat(ColorMatrix().apply { setSaturation(0.68f) })
                m.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.06f, 0.04f, 0f, 0f, 16f,
                            0f, 1.00f, 0f, 0f, 12f,
                            0f, 0f, 0.86f, 0f, 18f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
            }
            PhotoFilter.FADE -> {
                m.postConcat(ColorMatrix().apply { setSaturation(0.82f) })
                m.postConcat(contrastMatrix(0.84f))
                m.postConcat(brightnessMatrix(18f))
            }
            PhotoFilter.BW -> {
                m.postConcat(ColorMatrix().apply { setSaturation(0f) })
                m.postConcat(contrastMatrix(1.10f))
            }
            PhotoFilter.NOIR -> {
                m.postConcat(ColorMatrix().apply { setSaturation(0f) })
                m.postConcat(contrastMatrix(1.48f))
                m.postConcat(brightnessMatrix(-16f))
            }
            PhotoFilter.SEPIA -> {
                m.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            0.393f, 0.769f, 0.189f, 0f, 0f,
                            0.349f, 0.686f, 0.168f, 0f, 0f,
                            0.272f, 0.534f, 0.131f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
            }
            PhotoFilter.DRAMATIC -> {
                m.postConcat(ColorMatrix().apply { setSaturation(0.75f) })
                m.postConcat(contrastMatrix(1.32f))
                m.postConcat(brightnessMatrix(-12f))
            }
        }

        // 2. Saturation slider (-1..1 -> 0..2)
        if (state.saturation != 0f) {
            m.postConcat(ColorMatrix().apply { setSaturation((1f + state.saturation).coerceIn(0f, 2f)) })
        }

        // 3. Contrast slider (-1..1 -> 0.4..1.8)
        if (state.contrast != 0f) {
            val factor = if (state.contrast >= 0f) 1f + state.contrast * 0.8f else 1f + state.contrast * 0.6f
            m.postConcat(contrastMatrix(factor))
        }

        // 4. Brightness slider (-1..1 -> -90..+90)
        if (state.brightness != 0f) {
            m.postConcat(brightnessMatrix(state.brightness * 90f))
        }

        // 5. Warmth slider (-1..1)
        if (state.warmth != 0f) {
            val w = state.warmth
            m.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f + w * 0.16f, 0f, 0f, 0f, w * 14f,
                        0f, 1f + w * 0.03f, 0f, 0f, 0f,
                        0f, 0f, 1f - w * 0.16f, 0f, -w * 14f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }

        return m
    }

    private fun contrastMatrix(scale: Float): ColorMatrix {
        val t = (1f - scale) * 127.5f
        return ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, t,
                0f, scale, 0f, 0f, t,
                0f, 0f, scale, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }

    private fun brightnessMatrix(delta: Float): ColorMatrix = ColorMatrix(
        floatArrayOf(
            1f, 0f, 0f, 0f, delta,
            0f, 1f, 0f, 0f, delta,
            0f, 0f, 1f, 0f, delta,
            0f, 0f, 0f, 1f, 0f,
        )
    )

    /** Decodes a bitmap scaled down to fit within [maxDim] for fast preview (or full-res if null). */
    fun decodeBitmap(file: File, maxDim: Int? = null): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(file)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                if (maxDim != null) {
                    val w = info.size.width
                    val h = info.size.height
                    val largest = maxOf(w, h)
                    if (largest > maxDim) {
                        val scale = maxDim.toFloat() / largest
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1),
                        )
                    }
                }
            }
        }
        val opts = BitmapFactory.Options()
        if (maxDim != null) {
            opts.inJustDecodeBounds = true
            BitmapFactory.decodeFile(file.absolutePath, opts)
            var sample = 1
            val largest = maxOf(opts.outWidth, opts.outHeight)
            while (largest / sample > maxDim * 2) sample *= 2
            opts.inJustDecodeBounds = false
            opts.inSampleSize = sample
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
            ?: throw IOException("Couldn't decode image")
    }

    /**
     * Renders cumulative blur/pixelate strokes & filled blur shapes (Box, Circle, Freehand Area) onto [canvas].
     * Pass 1 starts light and subsequent passes over the same region gradually increase the blur strength (1x..5x).
     */
    fun drawPixelateStrokes(canvas: Canvas, sourceBitmap: Bitmap, strokes: List<DrawStroke>) {
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        val minDim = minOf(w, h).toFloat()
        val baseBlock = (minDim / 72f).roundToInt().coerceIn(6, 20)
        val maxBx = (w - 1) / baseBlock
        val maxBy = (h - 1) / baseBlock
        val blockPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        // Track how many separate strokes/shapes have covered each base-grid cell
        val passCounts = HashMap<Long, Int>()

        fun markCell(bx: Int, by: Int, touched: HashSet<Long>) {
            val key = (bx.toLong() shl 32) or (by.toLong() and 0xFFFFFFFFL)
            if (touched.add(key)) {
                passCounts[key] = (passCounts[key] ?: 0) + 1
            }
        }

        for (stroke in strokes) {
            if (stroke.mode != BrushMode.PIXELATE || stroke.points.isEmpty()) continue
            val pts = stroke.points
            val touched = HashSet<Long>()
            when (stroke.blurShape) {
                BlurShape.BRUSH -> {
                    val radius = (stroke.widthFraction * minDim * 0.9f).coerceAtLeast(baseBlock.toFloat())
                    val maxDist = radius + baseBlock * 0.45f
                    val maxDistSq = maxDist * maxDist
                    val halfBlock = baseBlock / 2
                    fun stampBrush(px: Float, py: Float) {
                        val bxMin = ((px - radius).toInt() / baseBlock).coerceAtLeast(0)
                        val bxMax = ((px + radius).toInt() / baseBlock).coerceAtMost(maxBx)
                        val byMin = ((py - radius).toInt() / baseBlock).coerceAtLeast(0)
                        val byMax = ((py + radius).toInt() / baseBlock).coerceAtMost(maxBy)
                        for (bx in bxMin..bxMax) {
                            val cx = (bx * baseBlock + halfBlock).coerceIn(0, w - 1)
                            val dx = cx - px
                            val dxSq = dx * dx
                            if (dxSq > maxDistSq) continue
                            for (by in byMin..byMax) {
                                val cy = (by * baseBlock + halfBlock).coerceIn(0, h - 1)
                                val dy = cy - py
                                if (dxSq + dy * dy <= maxDistSq) {
                                    markCell(bx, by, touched)
                                }
                            }
                        }
                    }
                    val stepDiv = baseBlock * 0.6f
                    for (i in pts.indices) {
                        val x1 = pts[i].x * w
                        val y1 = pts[i].y * h
                        stampBrush(x1, y1)
                        if (i + 1 < pts.size) {
                            val x2 = pts[i + 1].x * w
                            val y2 = pts[i + 1].y * h
                            val dist = hypot(x2 - x1, y2 - y1)
                            val steps = (dist / stepDiv).toInt().coerceAtMost(240)
                            for (s in 1 until steps) {
                                val t = s.toFloat() / steps
                                stampBrush(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t)
                            }
                        }
                    }
                }
                BlurShape.RECT -> if (pts.size >= 2) {
                    val x0 = pts.first().x * w
                    val y0 = pts.first().y * h
                    val x1 = pts.last().x * w
                    val y1 = pts.last().y * h
                    val left = minOf(x0, x1)
                    val right = maxOf(x0, x1)
                    val top = minOf(y0, y1)
                    val bottom = maxOf(y0, y1)
                    val bxMin = (left.toInt() / baseBlock).coerceIn(0, maxBx)
                    val bxMax = (right.toInt() / baseBlock).coerceIn(0, maxBx)
                    val byMin = (top.toInt() / baseBlock).coerceIn(0, maxBy)
                    val byMax = (bottom.toInt() / baseBlock).coerceIn(0, maxBy)
                    for (bx in bxMin..bxMax) {
                        for (by in byMin..byMax) {
                            val cx = bx * baseBlock + baseBlock / 2f
                            val cy = by * baseBlock + baseBlock / 2f
                            if (cx in left..right && cy in top..bottom) {
                                markCell(bx, by, touched)
                            }
                        }
                    }
                }
                BlurShape.OVAL -> if (pts.size >= 2) {
                    val x0 = pts.first().x * w
                    val y0 = pts.first().y * h
                    val x1 = pts.last().x * w
                    val y1 = pts.last().y * h
                    val left = minOf(x0, x1)
                    val right = maxOf(x0, x1)
                    val top = minOf(y0, y1)
                    val bottom = maxOf(y0, y1)
                    val ecx = (left + right) / 2f
                    val ecy = (top + bottom) / 2f
                    val rx = ((right - left) / 2f).coerceAtLeast(1f)
                    val ry = ((bottom - top) / 2f).coerceAtLeast(1f)
                    val bxMin = (left.toInt() / baseBlock).coerceIn(0, maxBx)
                    val bxMax = (right.toInt() / baseBlock).coerceIn(0, maxBx)
                    val byMin = (top.toInt() / baseBlock).coerceIn(0, maxBy)
                    val byMax = (bottom.toInt() / baseBlock).coerceIn(0, maxBy)
                    for (bx in bxMin..bxMax) {
                        for (by in byMin..byMax) {
                            val nx = (bx * baseBlock + baseBlock / 2f - ecx) / rx
                            val ny = (by * baseBlock + baseBlock / 2f - ecy) / ry
                            if (nx * nx + ny * ny <= 1f) {
                                markCell(bx, by, touched)
                            }
                        }
                    }
                }
                BlurShape.AREA -> if (pts.size >= 3) {
                    val polyX = FloatArray(pts.size) { pts[it].x * w }
                    val polyY = FloatArray(pts.size) { pts[it].y * h }
                    var minX = Float.MAX_VALUE; var maxX = 0f
                    var minY = Float.MAX_VALUE; var maxY = 0f
                    for (i in pts.indices) {
                        if (polyX[i] < minX) minX = polyX[i]
                        if (polyX[i] > maxX) maxX = polyX[i]
                        if (polyY[i] < minY) minY = polyY[i]
                        if (polyY[i] > maxY) maxY = polyY[i]
                    }
                    val bxMin = (minX.toInt() / baseBlock).coerceIn(0, maxBx)
                    val bxMax = (maxX.toInt() / baseBlock).coerceIn(0, maxBx)
                    val byMin = (minY.toInt() / baseBlock).coerceIn(0, maxBy)
                    val byMax = (maxY.toInt() / baseBlock).coerceIn(0, maxBy)
                    for (bx in bxMin..bxMax) {
                        for (by in byMin..byMax) {
                            val cx = bx * baseBlock + baseBlock / 2f
                            val cy = by * baseBlock + baseBlock / 2f
                            if (pointInPolygon(cx, cy, polyX, polyY)) {
                                markCell(bx, by, touched)
                            }
                        }
                    }
                }
            }
        }

        if (passCounts.isEmpty()) return

        // Draw cells grouped by pass level (1 = light -> 2, 3, 4 -> 5+ = heavy privacy blur)
        val drawnLarger = HashSet<Long>()
        val entries = passCounts.entries.sortedBy { it.value }
        for ((key, passes) in entries) {
            val bx = (key ushr 32).toInt()
            val by = key.toInt()
            val mult = passes.coerceIn(1, 5)
            val block = baseBlock * mult
            val gx = (bx * baseBlock) / block
            val gy = (by * baseBlock) / block
            val groupKey = (mult.toLong() shl 48) or (gx.toLong() shl 24) or (gy.toLong() and 0xFFFFFFL)
            if (!drawnLarger.add(groupKey)) continue

            val left = (gx * block).coerceIn(0, w - 1)
            val top = (gy * block).coerceIn(0, h - 1)
            val right = ((gx + 1) * block).coerceAtMost(w)
            val bottom = ((gy + 1) * block).coerceAtMost(h)
            blockPaint.color = averageBlockColor(sourceBitmap, left, top, right, bottom)
            canvas.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), blockPaint)
        }
    }

    private fun pointInPolygon(x: Float, y: Float, polyX: FloatArray, polyY: FloatArray): Boolean {
        var inside = false
        var j = polyX.size - 1
        for (i in polyX.indices) {
            val yi = polyY[i]; val yj = polyY[j]
            if ((yi > y) != (yj > y)) {
                val xi = polyX[i]; val xj = polyX[j]
                val intersectX = (xj - xi) * (y - yi) / (yj - yi) + xi
                if (x < intersectX) inside = !inside
            }
            j = i
        }
        return inside
    }

    private fun averageBlockColor(bmp: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Int {
        var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0
        val stepX = ((right - left) / 3).coerceAtLeast(1)
        val stepY = ((bottom - top) / 3).coerceAtLeast(1)
        var x = left
        while (x < right) {
            var y = top
            while (y < bottom) {
                val px = bmp.getPixel(x, y)
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
                y += stepY
            }
            x += stepX
        }
        if (count == 0) return bmp.getPixel(left, top)
        return Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    }

    /** Renders pen/highlighter strokes, text overlays, and vignette onto [canvas]. */
    fun drawOverlays(canvas: Canvas, width: Int, height: Int, state: PhotoEditState) {
        val minDim = minOf(width, height).toFloat()

        // 1. Vignette
        if (state.vignette > 0.005f) {
            val radius = hypot(width / 2f, height / 2f)
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width / 2f,
                    height / 2f,
                    radius,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        Color.argb((state.vignette * 215f).roundToInt().coerceIn(0, 225), 0, 0, 0),
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
        }

        // 2. Pen, Highlighter & Shape strokes
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val strokePath = Path()
        val shapeOvalRect = RectF()
        for (stroke in state.strokes) {
            if (stroke.mode == BrushMode.PIXELATE || stroke.mode == BrushMode.ERASER || stroke.mode == BrushMode.CLONE || stroke.points.isEmpty()) continue
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeWidth = (stroke.widthFraction * minDim).coerceAtLeast(2f)
            strokePaint.color = stroke.colorArgb
            if (stroke.mode == BrushMode.HIGHLIGHTER) strokePaint.alpha = 105
            if (stroke.mode.isShape) {
                if (stroke.points.size >= 2) {
                    val p0 = stroke.points.first()
                    val p1 = stroke.points.last()
                    val x0 = p0.x * width
                    val y0 = p0.y * height
                    val x1 = p1.x * width
                    val y1 = p1.y * height
                    when (stroke.mode) {
                        BrushMode.LINE -> canvas.drawLine(x0, y0, x1, y1, strokePaint)
                        BrushMode.ARROW -> {
                            canvas.drawLine(x0, y0, x1, y1, strokePaint)
                            val angle = atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                            val headLen = (strokePaint.strokeWidth * 3.4f).coerceIn(18f, minDim * 0.12f)
                            val wingAngle = Math.toRadians(28.0)
                            val wx1 = x1 - (headLen * cos(angle - wingAngle)).toFloat()
                            val wy1 = y1 - (headLen * sin(angle - wingAngle)).toFloat()
                            val wx2 = x1 - (headLen * cos(angle + wingAngle)).toFloat()
                            val wy2 = y1 - (headLen * sin(angle + wingAngle)).toFloat()
                            canvas.drawLine(x1, y1, wx1, wy1, strokePaint)
                            canvas.drawLine(x1, y1, wx2, wy2, strokePaint)
                        }
                        BrushMode.RECT -> {
                            val left = minOf(x0, x1)
                            val top = minOf(y0, y1)
                            val right = maxOf(x0, x1)
                            val bottom = maxOf(y0, y1)
                            canvas.drawRect(left, top, right, bottom, strokePaint)
                        }
                        BrushMode.OVAL -> {
                            shapeOvalRect.set(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1))
                            canvas.drawOval(shapeOvalRect, strokePaint)
                        }
                        else -> Unit
                    }
                }
            } else if (stroke.points.size == 1) {
                val p = stroke.points[0]
                strokePaint.style = Paint.Style.FILL
                canvas.drawCircle(p.x * width, p.y * height, strokePaint.strokeWidth / 2f, strokePaint)
            } else {
                strokePath.reset()
                strokePath.moveTo(stroke.points[0].x * width, stroke.points[0].y * height)
                for (i in 1 until stroke.points.size) {
                    strokePath.lineTo(stroke.points[i].x * width, stroke.points[i].y * height)
                }
                canvas.drawPath(strokePath, strokePaint)
            }
        }

        // 3. Text overlays
        if (state.texts.isEmpty()) return
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val bgRect = RectF()
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        val tailPath = Path()
        for (item in state.texts) {
            textPaint.color = item.colorArgb
            textPaint.textSize = (item.sizeFraction * minDim).coerceAtLeast(18f)
            if (item.bgStyle == TextBgStyle.NONE) {
                textPaint.setShadowLayer(textPaint.textSize * 0.14f, 0f, textPaint.textSize * 0.06f, Color.argb(180, 0, 0, 0))
            } else {
                textPaint.clearShadowLayer()
            }
            val cx = item.x * width
            val cy = item.y * height
            val lines = item.text.split("\n")
            val fm = textPaint.fontMetrics
            val lineHeight = fm.descent - fm.ascent
            val totalHeight = lineHeight * lines.size
            val maxLineWidth = lines.maxOf { textPaint.measureText(it) }

            if (item.bgStyle != TextBgStyle.NONE) {
                val padX = textPaint.textSize * 0.55f
                val padY = textPaint.textSize * 0.34f
                bgRect.set(
                    cx - maxLineWidth / 2f - padX,
                    cy - totalHeight / 2f - padY,
                    cx + maxLineWidth / 2f + padX,
                    cy + totalHeight / 2f + padY,
                )
                val corner = textPaint.textSize * 0.45f
                when (item.bgStyle) {
                    TextBgStyle.DARK, TextBgStyle.LIGHT -> {
                        fillPaint.clearShadowLayer()
                        fillPaint.color = if (item.bgStyle == TextBgStyle.DARK) Color.argb(195, 16, 18, 22)
                        else Color.argb(225, 248, 248, 250)
                        canvas.drawRoundRect(bgRect, textPaint.textSize * 0.35f, textPaint.textSize * 0.35f, fillPaint)
                    }
                    TextBgStyle.SPEECH_LEFT, TextBgStyle.SPEECH_RIGHT -> {
                        val tailH = textPaint.textSize * 0.58f
                        val tailW = textPaint.textSize * 0.42f
                        val leftTail = item.bgStyle == TextBgStyle.SPEECH_LEFT
                        val baseX = if (leftTail) bgRect.left + bgRect.width() * 0.28f else bgRect.right - bgRect.width() * 0.28f
                        val tipX = if (leftTail) baseX - tailW * 0.85f else baseX + tailW * 0.85f
                        val tipY = bgRect.bottom + tailH

                        fillPaint.color = Color.argb(245, 255, 255, 255)
                        fillPaint.setShadowLayer(textPaint.textSize * 0.16f, 0f, textPaint.textSize * 0.08f, Color.argb(110, 0, 0, 0))
                        outlinePaint.strokeWidth = (textPaint.textSize * 0.08f).coerceAtLeast(2.5f)
                        outlinePaint.color = Color.argb(235, 24, 24, 28)

                        tailPath.reset()
                        tailPath.moveTo(baseX - tailW / 2f, bgRect.bottom - 2f)
                        tailPath.lineTo(tipX, tipY)
                        tailPath.lineTo(baseX + tailW / 2f, bgRect.bottom - 2f)
                        tailPath.close()
                        // Draw outline on both bubble & tail, then fill cleanly over the seam
                        canvas.drawRoundRect(bgRect, corner, corner, outlinePaint)
                        canvas.drawPath(tailPath, outlinePaint)
                        canvas.drawRoundRect(bgRect, corner, corner, fillPaint)
                        fillPaint.clearShadowLayer()
                        canvas.drawPath(tailPath, fillPaint)
                    }
                    TextBgStyle.THOUGHT -> {
                        fillPaint.clearShadowLayer()
                        fillPaint.color = Color.argb(245, 255, 255, 255)
                        outlinePaint.strokeWidth = (textPaint.textSize * 0.075f).coerceAtLeast(2.5f)
                        outlinePaint.color = Color.argb(230, 24, 24, 28)
                        val pillRadius = minOf(bgRect.width(), bgRect.height()) * 0.48f
                        canvas.drawRoundRect(bgRect, pillRadius, pillRadius, fillPaint)
                        canvas.drawRoundRect(bgRect, pillRadius, pillRadius, outlinePaint)
                        // Trailing thought dots below-left
                        val r1 = textPaint.textSize * 0.19f
                        val r2 = textPaint.textSize * 0.12f
                        val d1x = bgRect.left + bgRect.width() * 0.26f
                        val d1y = bgRect.bottom + r1 * 1.4f
                        val d2x = d1x - r1 * 1.3f
                        val d2y = d1y + r1 * 1.35f
                        canvas.drawCircle(d1x, d1y, r1, fillPaint)
                        canvas.drawCircle(d1x, d1y, r1, outlinePaint)
                        canvas.drawCircle(d2x, d2y, r2, fillPaint)
                        canvas.drawCircle(d2x, d2y, r2, outlinePaint)
                    }
                    TextBgStyle.NONE -> Unit
                }
            }

            var y = cy - totalHeight / 2f - fm.ascent
            for (line in lines) {
                canvas.drawText(line, cx, y, textPaint)
                y += lineHeight
            }
        }
    }

    private const val MESH_W = 32
    private const val MESH_H = 32

    /**
     * Warps [source] using a 32x32 smooth vertex mesh driven by [gestures] (2-finger pinch/stretch
     * and 1-finger push ops) via Android's native Canvas.drawBitmapMesh.
     */
    fun applyMeshWarp(source: Bitmap, gestures: List<WarpGesture>): Bitmap {
        if (gestures.isEmpty() || gestures.all { it.ops.isEmpty() }) return source
        val cols = MESH_W + 1
        val rows = MESH_H + 1
        val verts = FloatArray(cols * rows * 2)
        var idx = 0
        for (y in 0..MESH_H) {
            val ny = y.toFloat() / MESH_H
            for (x in 0..MESH_W) {
                verts[idx++] = x.toFloat() / MESH_W
                verts[idx++] = ny
            }
        }

        for (gesture in gestures) {
            for (op in gesture.ops) {
                when (op) {
                    is WarpOp.PinchStretch -> {
                        val r = op.radius.coerceAtLeast(0.05f)
                        val rSq = r * r
                        val invR = 1f / r
                        for (iy in 1 until MESH_H) {
                            for (ix in 1 until MESH_W) {
                                val i = (iy * cols + ix) * 2
                                val vx = verts[i]
                                val rx = vx - op.cx
                                if (rx <= -r || rx >= r) continue
                                val vy = verts[i + 1]
                                val ry = vy - op.cy
                                if (ry <= -r || ry >= r) continue
                                val dSq = rx * rx + ry * ry
                                if (dSq < rSq && dSq > 1e-10f) {
                                    val t = 1f - sqrt(dSq) * invR
                                    val falloff = t * t * (3f - 2f * t)
                                    val proj = rx * op.ax + ry * op.ay
                                    val scale = op.amount * falloff
                                    val dx = (op.ax * proj * 0.78f + rx * 0.22f) * scale
                                    val dy = (op.ay * proj * 0.78f + ry * 0.22f) * scale
                                    verts[i] = (vx + dx).coerceIn(0.001f, 0.999f)
                                    verts[i + 1] = (vy + dy).coerceIn(0.001f, 0.999f)
                                }
                            }
                        }
                    }
                    is WarpOp.Push -> {
                        val r = op.radius.coerceAtLeast(0.05f)
                        val rSq = r * r
                        val invR = 1f / r
                        for (iy in 1 until MESH_H) {
                            for (ix in 1 until MESH_W) {
                                val i = (iy * cols + ix) * 2
                                val vx = verts[i]
                                val rx = vx - op.x
                                if (rx <= -r || rx >= r) continue
                                val vy = verts[i + 1]
                                val ry = vy - op.y
                                if (ry <= -r || ry >= r) continue
                                val dSq = rx * rx + ry * ry
                                if (dSq < rSq) {
                                    val t = 1f - sqrt(dSq) * invR
                                    val falloff = t * t
                                    verts[i] = (vx + op.dx * falloff).coerceIn(0.001f, 0.999f)
                                    verts[i + 1] = (vy + op.dy * falloff).coerceIn(0.001f, 0.999f)
                                }
                            }
                        }
                    }
                }
            }
        }

        val w = source.width.toFloat()
        val h = source.height.toFloat()
        var p = 0
        while (p < verts.size) {
            verts[p] *= w
            verts[p + 1] *= h
            p += 2
        }

        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        Canvas(out).drawBitmapMesh(source, MESH_W, MESH_H, verts, 0, null, 0, paint)
        return out
    }

    /** Folder where saved PNG cutouts/stickers are stored for quick reuse. */
    fun cutoutsDir(): File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
        "Theka Cutouts",
    )

    /** Lists saved cutouts newest-first. */
    fun listSavedCutouts(): List<File> {
        val dir = cutoutsDir()
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && FileTypes.category(it, false) == FileCategory.IMAGE }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /**
     * Resamples a closed polygon into evenly spaced points around its perimeter
     * so freehand outlines can be smoothly nudged/refined anywhere along the edge.
     */
    fun resamplePolygon(points: List<NormPoint>, targetCount: Int = 120): List<NormPoint> {
        if (points.size < 3) return points
        val closed = points + points.first()
        val cumDist = FloatArray(closed.size)
        var total = 0f
        for (i in 1 until closed.size) {
            total += hypot(closed[i].x - closed[i - 1].x, closed[i].y - closed[i - 1].y)
            cumDist[i] = total
        }
        if (total < 1e-4f) return points
        val out = ArrayList<NormPoint>(targetCount)
        val step = total / targetCount
        var seg = 0
        for (k in 0 until targetCount) {
            val d = k * step
            while (seg < closed.size - 2 && cumDist[seg + 1] < d) seg++
            val segLen = (cumDist[seg + 1] - cumDist[seg]).coerceAtLeast(1e-6f)
            val t = ((d - cumDist[seg]) / segLen).coerceIn(0f, 1f)
            out.add(
                NormPoint(
                    x = closed[seg].x + (closed[seg + 1].x - closed[seg].x) * t,
                    y = closed[seg].y + (closed[seg + 1].y - closed[seg].y) * t,
                )
            )
        }
        return out
    }

    /**
     * Applies a freehand closed-polygon [cutout] mask to [source], producing a 32-bit ARGB bitmap
     * with transparent regions. Optionally trims transparent margins when [trimToBounds] is true.
     */
    fun applyCutoutMask(
        source: Bitmap,
        cutout: CutoutSelection,
        trimToBounds: Boolean = false,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val outCanvas = Canvas(out)
        outCanvas.drawBitmap(source, 0f, 0f, null)

        if (cutout.points.size < 3) return out

        val path = Path().apply {
            moveTo(cutout.points[0].x * w, cutout.points[0].y * h)
            for (i in 1 until cutout.points.size) {
                lineTo(cutout.points[i].x * w, cutout.points[i].y * h)
            }
            close()
        }

        val scaledFeather = (cutout.featherPx * (minOf(w, h) / 550f)).coerceAtLeast(0f)
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
                if (scaledFeather > 0.5f) {
                    maskFilter = BlurMaskFilter(scaledFeather, BlurMaskFilter.Blur.NORMAL)
                }
            }
            Canvas(mask).drawPath(path, maskPaint)

            val xferPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(
                    if (cutout.mode == CutoutMode.CUT_INSIDE) PorterDuff.Mode.DST_OUT else PorterDuff.Mode.DST_IN
                )
            }
            outCanvas.drawBitmap(mask, 0f, 0f, xferPaint)
        } finally {
            mask.recycle()
        }

        if (trimToBounds && cutout.mode == CutoutMode.KEEP_INSIDE) {
            val pad = (scaledFeather * 1.5f + 2f).roundToInt()
            var minX = w
            var minY = h
            var maxX = 0
            var maxY = 0
            for (p in cutout.points) {
                val px = (p.x * w).roundToInt()
                val py = (p.y * h).roundToInt()
                if (px < minX) minX = px
                if (py < minY) minY = py
                if (px > maxX) maxX = px
                if (py > maxY) maxY = py
            }
            val left = (minX - pad).coerceIn(0, w - 1)
            val top = (minY - pad).coerceIn(0, h - 1)
            val right = (maxX + pad).coerceIn(left + 1, w)
            val bottom = (maxY + pad).coerceIn(top + 1, h)
            val cw = (right - left).coerceAtLeast(1)
            val ch = (bottom - top).coerceAtLeast(1)
            if (left > 0 || top > 0 || cw < w || ch < h) {
                val trimmed = Bitmap.createBitmap(out, left, top, cw, ch)
                out.recycle()
                return trimmed
            }
        }
        return out
    }

    /**
     * Produces a Portrait/Bokeh background-blur image: smoothly blurs everything outside [cutout]
     * while keeping the subject inside [cutout] razor-sharp with a feathered edge.
     */
    fun applyBackgroundBlur(source: Bitmap, cutout: CutoutSelection): Bitmap {
        if (cutout.points.size < 3) return source
        val w = source.width
        val h = source.height
        val factor = (cutout.blurStrength * (minOf(w, h) / 700f)).coerceIn(4f, 48f)
        val sw = (w / factor).roundToInt().coerceIn(12, w)
        val sh = (h / factor).roundToInt().coerceIn(12, h)
        val tiny = Bitmap.createScaledBitmap(source, sw, sh, true)
        val blurredTiny = boxBlurBitmap(tiny, radius = 2)
        if (blurredTiny !== tiny) tiny.recycle()

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(blurredTiny, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), bgPaint)
        blurredTiny.recycle()

        val sharpSubject = applyCutoutMask(
            source,
            cutout.copy(mode = CutoutMode.KEEP_INSIDE),
            trimToBounds = false,
        )
        try {
            canvas.drawBitmap(sharpSubject, 0f, 0f, null)
        } finally {
            sharpSubject.recycle()
        }
        return out
    }

    private fun boxBlurBitmap(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1
        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0
                for (k in -radius..radius) {
                    val px = pixels[row + (x + k).coerceIn(0, w - 1)]
                    r += Color.red(px); g += Color.green(px); b += Color.blue(px)
                }
                temp[row + x] = Color.rgb(r / div, g / div, b / div)
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0; var g = 0; var b = 0
                for (k in -radius..radius) {
                    val px = temp[(y + k).coerceIn(0, h - 1) * w + x]
                    r += Color.red(px); g += Color.green(px); b += Color.blue(px)
                }
                pixels[y * w + x] = Color.rgb(r / div, g / div, b / div)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /** Erases pixels to transparency along [BrushMode.ERASER] strokes. */
    fun applyEraserStrokes(source: Bitmap, strokes: List<DrawStroke>): Bitmap {
        val eraserStrokes = strokes.filter { it.mode == BrushMode.ERASER && it.points.isNotEmpty() }
        if (eraserStrokes.isEmpty()) return source
        val w = source.width
        val h = source.height
        val minDim = minOf(w, h).toFloat()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, 0f, 0f, null)
        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (stroke in eraserStrokes) {
            val sw = (stroke.widthFraction * minDim).coerceAtLeast(4f)
            clearPaint.strokeWidth = sw
            clearPaint.maskFilter = if (stroke.softEdge) {
                BlurMaskFilter((sw * 0.45f).coerceAtLeast(3f), BlurMaskFilter.Blur.NORMAL)
            } else {
                null
            }
            if (stroke.points.size == 1) {
                val p = stroke.points[0]
                clearPaint.style = Paint.Style.FILL
                canvas.drawCircle(p.x * w, p.y * h, sw / 2f, clearPaint)
                clearPaint.style = Paint.Style.STROKE
            } else {
                val path = Path().apply {
                    moveTo(stroke.points[0].x * w, stroke.points[0].y * h)
                    for (i in 1 until stroke.points.size) {
                        lineTo(stroke.points[i].x * w, stroke.points[i].y * h)
                    }
                }
                canvas.drawPath(path, clearPaint)
            }
        }
        return out
    }

    /** Renders image/cutout overlays onto [canvas]. */
    fun drawImageOverlays(
        canvas: Canvas,
        width: Int,
        height: Int,
        overlays: List<ImageOverlay>,
        decodedCache: Map<String, Bitmap>? = null,
    ) {
        for (item in overlays) {
            val cached = decodedCache?.get(item.path)
            val bmp = cached ?: runCatching {
                val f = File(item.path)
                if (f.isFile) decodeBitmap(f, maxDim = maxOf(width, height).coerceAtLeast(1024)) else null
            }.getOrNull() ?: continue
            try {
                val targetW = (item.scaleFraction * width).coerceAtLeast(24f)
                val targetH = targetW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (item.opacity * 255f).roundToInt().coerceIn(0, 255)
                }
                canvas.save()
                canvas.translate(item.x * width, item.y * height)
                if (item.rotationDegrees != 0f) canvas.rotate(item.rotationDegrees)
                if (item.flipH) canvas.scale(-1f, 1f)
                canvas.drawBitmap(
                    bmp,
                    null,
                    RectF(-targetW / 2f, -targetH / 2f, targetW / 2f, targetH / 2f),
                    paint,
                )
                canvas.restore()
            } finally {
                if (cached == null) bmp.recycle()
            }
        }
    }

    private fun dilate2D(src: FloatArray, tmp: FloatArray, w: Int, h: Int, radius: Int) {
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var m = 0f
                val x0 = (x - radius).coerceAtLeast(0)
                val x1 = (x + radius).coerceAtMost(w - 1)
                for (ix in x0..x1) {
                    val v = src[row + ix]
                    if (v > m) m = v
                }
                tmp[row + x] = m
            }
        }
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0)
            val y1 = (y + radius).coerceAtMost(h - 1)
            val row = y * w
            for (x in 0 until w) {
                var m = 0f
                for (iy in y0..y1) {
                    val v = tmp[iy * w + x]
                    if (v > m) m = v
                }
                src[row + x] = m
            }
        }
    }

    private fun boxBlur2D(src: FloatArray, tmp: FloatArray, w: Int, h: Int, radius: Int) {
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0)
                val x1 = (x + radius).coerceAtMost(w - 1)
                var sum = 0f
                for (ix in x0..x1) sum += src[row + ix]
                tmp[row + x] = sum / (x1 - x0 + 1)
            }
        }
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0)
            val y1 = (y + radius).coerceAtMost(h - 1)
            val inv = 1f / (y1 - y0 + 1)
            val row = y * w
            for (x in 0 until w) {
                var sum = 0f
                for (iy in y0..y1) sum += tmp[iy * w + x]
                src[row + x] = sum * inv
            }
        }
    }

    /**
     * Cleans photographed documents/pages in-place on [pixels]: estimates local paper lighting
     * via morphological dilation + smoothing on a compact grid, divides out grey shadows & tint,
     * and maps paper cleanly to pure white (#FFFFFF) while preserving sharp text & ink.
     */
    private fun applyDocumentCleanPixels(pixels: IntArray, w: Int, h: Int, state: PhotoEditState) {
        val mode = state.docCleanMode
        if (mode == DocCleanMode.OFF || w < 4 || h < 4) return

        val maxGrid = 128
        val scale = maxGrid.toFloat() / maxOf(w, h).coerceAtLeast(1)
        val gw = (w * scale).roundToInt().coerceIn(8, maxGrid).coerceAtMost(w)
        val gh = (h * scale).roundToInt().coerceIn(8, maxGrid).coerceAtMost(h)
        val gridSize = gw * gh
        val bgR = FloatArray(gridSize)
        val bgG = FloatArray(gridSize)
        val bgB = FloatArray(gridSize)
        val counts = IntArray(gridSize)

        val step = (maxOf(w, h) / 512).coerceAtLeast(1)
        var sy = 0
        while (sy < h) {
            val gy = ((sy * gh) / h).coerceIn(0, gh - 1)
            val rowOff = sy * w
            val gRowOff = gy * gw
            var sx = 0
            while (sx < w) {
                val gx = ((sx * gw) / w).coerceIn(0, gw - 1)
                val px = pixels[rowOff + sx]
                val gi = gRowOff + gx
                bgR[gi] += ((px ushr 16) and 0xFF).toFloat()
                bgG[gi] += ((px ushr 8) and 0xFF).toFloat()
                bgB[gi] += (px and 0xFF).toFloat()
                counts[gi]++
                sx += step
            }
            sy += step
        }
        for (i in 0 until gridSize) {
            val c = counts[i]
            if (c > 0) {
                val inv = 1f / c
                bgR[i] *= inv
                bgG[i] *= inv
                bgB[i] *= inv
            }
        }

        val tmp = FloatArray(gridSize)
        val dilR = (minOf(gw, gh) / 18).coerceIn(3, 6)
        val blurR = (dilR / 2).coerceIn(2, 4)
        dilate2D(bgR, tmp, gw, gh, dilR)
        dilate2D(bgG, tmp, gw, gh, dilR)
        dilate2D(bgB, tmp, gw, gh, dilR)
        repeat(2) {
            boxBlur2D(bgR, tmp, gw, gh, blurR)
            boxBlur2D(bgG, tmp, gw, gh, blurR)
            boxBlur2D(bgB, tmp, gw, gh, blurR)
        }

        val whiten = state.docCleanWhiten.coerceIn(0f, 1f)
        val contrast = state.docCleanContrast.coerceIn(0f, 1f)
        val curveLut = IntArray(1024)
        when (mode) {
            DocCleanMode.COLOUR -> {
                val wp = 0.98f - whiten * 0.21f
                val bp = (0.03f + contrast * 0.22f).coerceAtMost(wp - 0.12f)
                val invSpan = 1f / (wp - bp)
                val gamma = (1.0f + contrast * 0.65f).toDouble()
                for (i in 0..1023) {
                    val t = ((i / 1023f - bp) * invSpan).coerceIn(0f, 1f)
                    val v = Math.pow(t.toDouble(), gamma).toFloat()
                    curveLut[i] = (v * 255f).roundToInt().coerceIn(0, 255)
                }
            }
            DocCleanMode.BW -> {
                val wp = 0.97f - whiten * 0.22f
                val bp = (0.06f + contrast * 0.26f).coerceAtMost(wp - 0.12f)
                val invSpan = 1f / (wp - bp)
                val gamma = (1.15f + contrast * 0.85f).toDouble()
                for (i in 0..1023) {
                    val t = ((i / 1023f - bp) * invSpan).coerceIn(0f, 1f)
                    val v = Math.pow(t.toDouble(), gamma).toFloat()
                    curveLut[i] = (v * 255f).roundToInt().coerceIn(0, 255)
                }
            }
            DocCleanMode.HIGH_CONTRAST -> {
                val wp = 0.95f - whiten * 0.24f
                val bp = (wp - 0.34f + contrast * 0.16f).coerceIn(0.15f, wp - 0.08f)
                val invSpan = 1f / (wp - bp)
                val gamma = (1.10f + contrast * 0.60f).toDouble()
                for (i in 0..1023) {
                    val t = ((i / 1023f - bp) * invSpan).coerceIn(0f, 1f)
                    val s = t * t * (3f - 2f * t)
                    val v = Math.pow(s.toDouble(), gamma).toFloat()
                    curveLut[i] = (v * 255f).roundToInt().coerceIn(0, 255)
                }
            }
            DocCleanMode.OFF -> return
        }

        val x0Arr = IntArray(w)
        val x1Arr = IntArray(w)
        val fxArr = FloatArray(w)
        val scaleX = gw.toFloat() / w.toFloat()
        val maxGx = (gw - 1).toFloat()
        for (x in 0 until w) {
            val gx = ((x + 0.5f) * scaleX - 0.5f).coerceIn(0f, maxGx)
            val ix = gx.toInt()
            x0Arr[x] = ix
            x1Arr[x] = (ix + 1).coerceAtMost(gw - 1)
            fxArr[x] = gx - ix
        }

        val scaleY = gh.toFloat() / h.toFloat()
        val maxGy = (gh - 1).toFloat()
        val isColour = mode == DocCleanMode.COLOUR
        val lumWeight = if (mode == DocCleanMode.BW) 0.78f else 0.72f
        val minWeight = 1f - lumWeight

        for (y in 0 until h) {
            val gy = ((y + 0.5f) * scaleY - 0.5f).coerceIn(0f, maxGy)
            val y0 = gy.toInt()
            val y1 = (y0 + 1).coerceAtMost(gh - 1)
            val fy = gy - y0
            val oneMinusFy = 1f - fy
            val gRow0 = y0 * gw
            val gRow1 = y1 * gw
            val rowOff = y * w

            for (x in 0 until w) {
                val x0 = x0Arr[x]
                val x1 = x1Arr[x]
                val fx = fxArr[x]
                val oneMinusFx = 1f - fx

                val w00 = oneMinusFx * oneMinusFy
                val w10 = fx * oneMinusFy
                val w01 = oneMinusFx * fy
                val w11 = fx * fy

                val i00 = gRow0 + x0
                val i10 = gRow0 + x1
                val i01 = gRow1 + x0
                val i11 = gRow1 + x1

                val lr = (bgR[i00] * w00 + bgR[i10] * w10 + bgR[i01] * w01 + bgR[i11] * w11).coerceAtLeast(42f)
                val lg = (bgG[i00] * w00 + bgG[i10] * w10 + bgG[i01] * w01 + bgG[i11] * w11).coerceAtLeast(42f)
                val lb = (bgB[i00] * w00 + bgB[i10] * w10 + bgB[i01] * w01 + bgB[i11] * w11).coerceAtLeast(42f)

                val px = pixels[rowOff + x]
                val a = (px ushr 24) and 0xFF
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF

                val nr = (r / lr).coerceIn(0f, 1f)
                val ng = (g / lg).coerceIn(0f, 1f)
                val nb = (b / lb).coerceIn(0f, 1f)

                if (isColour) {
                    val or = curveLut[(nr * 1023f).toInt()]
                    val og = curveLut[(ng * 1023f).toInt()]
                    val ob = curveLut[(nb * 1023f).toInt()]
                    pixels[rowOff + x] = (a shl 24) or (or shl 16) or (og shl 8) or ob
                } else {
                    val nLum = 0.299f * nr + 0.587f * ng + 0.114f * nb
                    val nMin = minOf(nr, minOf(ng, nb))
                    val n = (lumWeight * nLum + minWeight * nMin).coerceIn(0f, 1f)
                    val v = curveLut[(n * 1023f).toInt()]
                    pixels[rowOff + x] = (a shl 24) or (v shl 16) or (v shl 8) or v
                }
            }
        }
    }

    /** Standalone document-clean bitmap pass used during full-resolution export before ColorMatrix. */
    fun applyDocumentClean(source: Bitmap, state: PhotoEditState): Bitmap {
        if (state.docCleanMode == DocCleanMode.OFF) return source
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        applyDocumentCleanPixels(pixels, w, h, state)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Applies pixel-level document cleaning, tone & selective colour adjustments:
     * Document Scan/Whiten, Shadows, Highlights, Sharpen (unsharp mask), and Colour Splash.
     */
    fun applyPixelAdjustments(
        source: Bitmap,
        state: PhotoEditState,
        inPlace: Boolean = false,
        includeDocClean: Boolean = true,
    ): Bitmap {
        val doDocClean = includeDocClean && state.docCleanMode != DocCleanMode.OFF
        val doTone = abs(state.shadows) > 0.005f || abs(state.highlights) > 0.005f
        val doSplash = state.splashColorArgb != null
        val doSharpen = state.sharpen > 0.005f
        if (!doDocClean && !doTone && !doSplash && !doSharpen) return source
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        if (doDocClean) {
            applyDocumentCleanPixels(pixels, w, h, state)
        }
        val splashTargetHsv = if (doSplash) {
            FloatArray(3).also { Color.colorToHSV(state.splashColorArgb!!, it) }
        } else null
        val splashTolDeg = (state.splashTolerance * 180f).coerceIn(8f, 95f)
        val splashFeatherDeg = (splashTolDeg * 0.45f).coerceAtLeast(6f)
        val splashMaxDeg = splashTolDeg + splashFeatherDeg
        val invSplashFeather = 1f / splashFeatherDeg

        if (doTone || doSplash) {
            val sh = state.shadows * 82f
            val hi = state.highlights * 82f
            val toneLut = if (doTone) IntArray(256) { i ->
                val lum = i / 255f
                val inv = 1f - lum
                ((sh * inv * inv) + (hi * lum * lum)).roundToInt()
            } else null
            val targetH = splashTargetHsv?.get(0) ?: 0f
            val targetIsLowSat = (splashTargetHsv?.get(1) ?: 1f) < 0.15f
            val splashInvert = state.splashInvert
            for (i in pixels.indices) {
                val px = pixels[i]
                val a = (px ushr 24) and 0xFF
                var r = (px ushr 16) and 0xFF
                var g = (px ushr 8) and 0xFF
                var b = px and 0xFF

                if (toneLut != null) {
                    val delta = toneLut[(77 * r + 150 * g + 29 * b) ushr 8]
                    r = (r + delta).coerceIn(0, 255)
                    g = (g + delta).coerceIn(0, 255)
                    b = (b + delta).coerceIn(0, 255)
                }

                if (doSplash) {
                    val maxI = maxOf(r, g, b)
                    val minI = minOf(r, g, b)
                    val deltaI = maxI - minI
                    val sat = if (maxI == 0) 0f else deltaI.toFloat() / maxI.toFloat()
                    val hue = if (deltaI == 0) {
                        0f
                    } else {
                        val invDelta = 60f / deltaI.toFloat()
                        when (maxI) {
                            r -> {
                                val hDeg = (g - b) * invDelta
                                if (hDeg < 0f) hDeg + 360f else hDeg
                            }
                            g -> (b - r) * invDelta + 120f
                            else -> (r - g) * invDelta + 240f
                        }
                    }
                    val rawDiff = abs(hue - targetH)
                    val hueDiff = minOf(rawDiff, 360f - rawDiff)
                    val satMatch = if (targetIsLowSat) {
                        if (sat < 0.25f) 1f else 0f
                    } else {
                        ((sat - 0.08f) / 0.14f).coerceIn(0f, 1f)
                    }
                    val hueMatch = when {
                        hueDiff <= splashTolDeg -> 1f
                        hueDiff >= splashMaxDeg -> 0f
                        else -> {
                            val t = 1f - (hueDiff - splashTolDeg) * invSplashFeather
                            t * t * (3f - 2f * t)
                        }
                    }
                    var keepFactor = hueMatch * satMatch
                    if (splashInvert) keepFactor = 1f - keepFactor
                    if (keepFactor < 0.999f) {
                        val gray = 0.299f * r + 0.587f * g + 0.114f * b
                        r = (gray + (r - gray) * keepFactor).roundToInt().coerceIn(0, 255)
                        g = (gray + (g - gray) * keepFactor).roundToInt().coerceIn(0, 255)
                        b = (gray + (b - gray) * keepFactor).roundToInt().coerceIn(0, 255)
                    }
                }
                pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        if (state.sharpen > 0.005f && w >= 3 && h >= 3) {
            val amount = state.sharpen * 1.45f
            // 2-row rolling buffer gives bit-for-bit identical unsharp mask while avoiding a full-image copy
            var prevRow = IntArray(w)
            var currRow = IntArray(w)
            System.arraycopy(pixels, 0, prevRow, 0, w)
            for (y in 1 until h - 1) {
                val row = y * w
                System.arraycopy(pixels, row, currRow, 0, w)
                val nextRow = row + w
                for (x in 1 until w - 1) {
                    val c = currRow[x]
                    val l = currRow[x - 1]
                    val ri = currRow[x + 1]
                    val t = prevRow[x]
                    val bt = pixels[nextRow + x]

                    val a = (c ushr 24) and 0xFF
                    val cr = (c ushr 16) and 0xFF
                    val cg = (c ushr 8) and 0xFF
                    val cb = c and 0xFF

                    val avgR = (((l ushr 16) and 0xFF) + ((ri ushr 16) and 0xFF) + ((t ushr 16) and 0xFF) + ((bt ushr 16) and 0xFF)) * 0.25f
                    val avgG = (((l ushr 8) and 0xFF) + ((ri ushr 8) and 0xFF) + ((t ushr 8) and 0xFF) + ((bt ushr 8) and 0xFF)) * 0.25f
                    val avgB = ((l and 0xFF) + (ri and 0xFF) + (t and 0xFF) + (bt and 0xFF)) * 0.25f

                    val nr = (cr + amount * (cr - avgR)).roundToInt().coerceIn(0, 255)
                    val ng = (cg + amount * (cg - avgG)).roundToInt().coerceIn(0, 255)
                    val nb = (cb + amount * (cb - avgB)).roundToInt().coerceIn(0, 255)
                    pixels[row + x] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
                val tmp = prevRow
                prevRow = currRow
                currRow = tmp
            }
        }

        val out = if (inPlace && source.isMutable) source else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Applies Clone / Healing brush strokes with soft radial feathering so spots and blemishes
     * blend smoothly into the surrounding texture.
     */
    fun applyCloneStrokes(source: Bitmap, strokes: List<DrawStroke>): Bitmap {
        val cloneStrokes = strokes.filter { it.mode == BrushMode.CLONE && it.points.isNotEmpty() }
        if (cloneStrokes.isEmpty()) return source
        val w = source.width
        val h = source.height
        val minDim = minOf(w, h).toFloat()
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val copyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }

        for (stroke in cloneStrokes) {
            val radius = (stroke.widthFraction * minDim * 0.85f).coerceIn(6f, minDim * 0.22f)
            val diam = (radius * 2f).roundToInt().coerceAtLeast(8)
            val rInt = diam / 2
            val offX = stroke.cloneOffsetX * w
            val offY = stroke.cloneOffsetY * h

            // Snapshot at start of each stroke so a single drag doesn't self-smear
            val snapshot = out.copy(Bitmap.Config.ARGB_8888, false)
            val patch = Bitmap.createBitmap(diam, diam, Bitmap.Config.ARGB_8888)
            val patchCanvas = Canvas(patch)
            val featherShader = RadialGradient(
                diam / 2f,
                diam / 2f,
                diam / 2f,
                intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
            maskPaint.shader = featherShader

            try {
                val stepDist = (radius * 0.35f).coerceAtLeast(3f)
                val pts = stroke.points
                val srcRect = Rect()
                val dstRect = Rect()
                val maxSrcLeft = (w - diam).coerceAtLeast(0)
                val maxSrcTop = (h - diam).coerceAtLeast(0)
                val halfDiam = diam / 2f
                fun stampClone(dx: Float, dy: Float) {
                    val sx = (dx + offX).roundToInt().coerceIn(0, w - 1)
                    val sy = (dy + offY).roundToInt().coerceIn(0, h - 1)
                    val srcLeft = (sx - rInt).coerceIn(0, maxSrcLeft)
                    val srcTop = (sy - rInt).coerceIn(0, maxSrcTop)
                    val srcRight = (srcLeft + diam).coerceAtMost(w)
                    val srcBottom = (srcTop + diam).coerceAtMost(h)
                    srcRect.set(srcLeft, srcTop, srcRight, srcBottom)
                    dstRect.set(0, 0, srcRect.width(), srcRect.height())

                    patch.eraseColor(Color.TRANSPARENT)
                    patchCanvas.drawBitmap(snapshot, srcRect, dstRect, copyPaint)
                    patchCanvas.drawCircle(halfDiam, halfDiam, halfDiam, maskPaint)
                    canvas.drawBitmap(patch, dx - rInt, dy - rInt, copyPaint)
                }
                for (i in pts.indices) {
                    val x1 = pts[i].x * w
                    val y1 = pts[i].y * h
                    stampClone(x1, y1)
                    if (i + 1 < pts.size) {
                        val x2 = pts[i + 1].x * w
                        val y2 = pts[i + 1].y * h
                        val dist = hypot(x2 - x1, y2 - y1)
                        val steps = (dist / stepDist).toInt().coerceAtMost(240)
                        for (s in 1 until steps) {
                            val t = s.toFloat() / steps
                            stampClone(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t)
                        }
                    }
                }
            } finally {
                patch.recycle()
                snapshot.recycle()
            }
        }
        return out
    }

    /** Estimates the encoded output file size in bytes using a fast scaled preview encode. */
    fun estimateExportBytes(
        previewBitmap: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        format: ExportFormat,
        quality: Int,
    ): Long {
        val previewW = previewBitmap.width.coerceAtLeast(1)
        val previewH = previewBitmap.height.coerceAtLeast(1)
        val sampleMax = minOf(maxOf(targetWidth, targetHeight), 720)
        val scale = (sampleMax.toFloat() / maxOf(previewW, previewH)).coerceAtMost(1f)
        val sw = (previewW * scale).roundToInt().coerceAtLeast(1)
        val sh = (previewH * scale).roundToInt().coerceAtLeast(1)
        val sample = if (sw == previewW && sh == previewH) previewBitmap
        else Bitmap.createScaledBitmap(previewBitmap, sw, sh, true)
        return try {
            val compressFmt = toCompressFormat(format)
            val baos = ByteArrayOutputStream()
            sample.compress(compressFmt, quality.coerceIn(50, 100), baos)
            val sampleBytes = baos.size().toLong()
            val areaRatio = (targetWidth.toDouble() * targetHeight.toDouble()) / (sw.toDouble() * sh.toDouble())
            // Compression scales slightly sub-linearly with pixel area (~0.88 exponent)
            (sampleBytes * Math.pow(areaRatio.coerceAtLeast(0.05), 0.88)).toLong().coerceAtLeast(1024L)
        } finally {
            if (sample !== previewBitmap) sample.recycle()
        }
    }

    private fun toCompressFormat(format: ExportFormat): Bitmap.CompressFormat = when (format) {
        ExportFormat.PNG -> Bitmap.CompressFormat.PNG
        ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
        ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        }
    }

    /** Applies rotation, flip, color adjustments, tone/sharpen/splash, clone, vignette, pixelate, image overlays, draw, text, cutout, and crop to [sourceFile]. */
    fun saveEdited(
        sourceFile: File,
        state: PhotoEditState,
        overwrite: Boolean,
        maxExportDim: Int = 4096,
        saveToCutoutsDir: Boolean = false,
        quality: Int = 92,
        exportFormat: ExportFormat? = null,
    ): File {
        val original = decodeBitmap(sourceFile, maxDim = maxExportDim)
        try {
            val matrix = Matrix()
            if (state.flipH || state.flipV) {
                matrix.postScale(if (state.flipH) -1f else 1f, if (state.flipV) -1f else 1f)
            }
            if (state.rotationDegrees % 360 != 0) {
                matrix.postRotate(state.rotationDegrees.toFloat())
            }
            val transformed = if (!matrix.isIdentity) {
                Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
            } else {
                original
            }

            try {
                val warped = if (state.warpGestures.isNotEmpty()) {
                    applyMeshWarp(transformed, state.warpGestures)
                } else {
                    transformed
                }
                try {
                // Render document clean (before ColorMatrix to match live preview), then ColorMatrix, then tone/sharpen/splash
                val docCleaned = if (state.docCleanMode != DocCleanMode.OFF) {
                    applyDocumentClean(warped, state)
                } else {
                    warped
                }
                val colorAdjusted = try {
                    Bitmap.createBitmap(docCleaned.width, docCleaned.height, Bitmap.Config.ARGB_8888).also { bmp ->
                        val colorCanvas = Canvas(bmp)
                        val colorPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                            colorFilter = ColorMatrixColorFilter(buildColorMatrix(state))
                        }
                        colorCanvas.drawBitmap(docCleaned, 0f, 0f, colorPaint)
                    }
                } finally {
                    if (docCleaned !== warped) docCleaned.recycle()
                }

                val pixelAdjusted = if (state.hasPixelAdjustments) {
                    applyPixelAdjustments(colorAdjusted, state, inPlace = true, includeDocClean = false)
                } else {
                    colorAdjusted
                }

                val composed = if (state.strokes.any { it.mode == BrushMode.CLONE }) {
                    applyCloneStrokes(pixelAdjusted, state.strokes).also {
                        if (it !== pixelAdjusted) pixelAdjusted.recycle()
                    }
                } else {
                    pixelAdjusted
                }

                try {
                    val canvas = Canvas(composed)
                    if (state.strokes.any { it.mode == BrushMode.PIXELATE }) {
                        drawPixelateStrokes(canvas, composed, state.strokes)
                    }
                    if (state.imageOverlays.isNotEmpty()) {
                        drawImageOverlays(canvas, composed.width, composed.height, state.imageOverlays)
                    }
                    drawOverlays(canvas, composed.width, composed.height, state)

                    val hasCutout = state.cutout != null && state.cutout.points.size >= 3
                    val hasEraser = state.strokes.any { it.mode == BrushMode.ERASER && it.points.isNotEmpty() }
                    val hasTransparentOutput = (hasCutout && state.cutout!!.producesTransparency) || hasEraser
                    val cutoutApplied = when {
                        hasCutout && state.cutout!!.mode == CutoutMode.BLUR_BACKGROUND ->
                            applyBackgroundBlur(composed, state.cutout)
                        hasCutout ->
                            applyCutoutMask(composed, state.cutout!!, trimToBounds = state.cutout.trimToBounds)
                        else -> composed
                    }
                    val masked = if (hasEraser) {
                        val erased = applyEraserStrokes(cutoutApplied, state.strokes)
                        if (cutoutApplied !== composed) cutoutApplied.recycle()
                        erased
                    } else {
                        cutoutApplied
                    }

                    try {
                        // Apply rectangular crop rect (when not already trimmed by cutout)
                        val finalBitmap = if (hasCutout && state.cutout!!.producesTransparency && state.cutout.trimToBounds && state.cutout.keepInside) {
                            masked
                        } else {
                            val cropRect = RectF(
                                state.cropLeft.coerceIn(0f, 0.95f),
                                state.cropTop.coerceIn(0f, 0.95f),
                                state.cropRight.coerceIn(0.05f, 1f),
                                state.cropBottom.coerceIn(0.05f, 1f),
                            )
                            val cx = (cropRect.left * masked.width).roundToInt().coerceIn(0, masked.width - 1)
                            val cy = (cropRect.top * masked.height).roundToInt().coerceIn(0, masked.height - 1)
                            val cw = (cropRect.width() * masked.width).roundToInt().coerceIn(1, masked.width - cx)
                            val ch = (cropRect.height() * masked.height).roundToInt().coerceIn(1, masked.height - cy)
                            if (cx == 0 && cy == 0 && cw == masked.width && ch == masked.height) {
                                masked
                            } else {
                                Bitmap.createBitmap(masked, cx, cy, cw, ch)
                            }
                        }

                        try {
                            val ext = FileTypes.extension(sourceFile.name)
                            val chosenFormat = when {
                                hasTransparentOutput && exportFormat == ExportFormat.WEBP -> ExportFormat.WEBP
                                hasTransparentOutput -> ExportFormat.PNG
                                exportFormat != null -> exportFormat
                                ext == "png" -> ExportFormat.PNG
                                ext == "webp" -> ExportFormat.WEBP
                                else -> ExportFormat.JPEG
                            }
                            val format = toCompressFormat(chosenFormat)
                            val outExt = when (chosenFormat) {
                                ExportFormat.PNG -> "png"
                                ExportFormat.JPEG -> "jpg"
                                ExportFormat.WEBP -> "webp"
                            }

                            val actualOverwrite = overwrite && !hasTransparentOutput && !saveToCutoutsDir &&
                                (exportFormat == null || ext == outExt || (ext == "jpeg" && outExt == "jpg"))
                            val target = if (actualOverwrite) {
                                sourceFile
                            } else {
                                val parent = if (saveToCutoutsDir) {
                                    cutoutsDir().apply { mkdirs() }
                                } else {
                                    sourceFile.parentFile ?: throw IOException("No parent folder")
                                }
                                val base = sourceFile.nameWithoutExtension.ifEmpty { "photo" }
                                val suffix = if (hasTransparentOutput) "cutout" else "edited"
                                FileOperations.uniqueTarget(parent, "${base}_$suffix.$outExt")
                            }

                            val tmp = File(target.parentFile, ".${target.name}.tmp")
                            try {
                                tmp.outputStream().use { os ->
                                    if (!finalBitmap.compress(format, quality.coerceIn(50, 100), os)) {
                                        throw IOException("Failed to encode image")
                                    }
                                }
                                if (actualOverwrite && target.exists() && !target.delete()) {
                                    tmp.inputStream().use { input ->
                                        target.outputStream().use { output -> input.copyTo(output) }
                                    }
                                    tmp.delete()
                                } else if (!tmp.renameTo(target)) {
                                    tmp.inputStream().use { input ->
                                        target.outputStream().use { output -> input.copyTo(output) }
                                    }
                                    tmp.delete()
                                }
                            } catch (e: Throwable) {
                                tmp.delete()
                                throw e
                            }
                            return target
                        } finally {
                            if (finalBitmap !== masked) finalBitmap.recycle()
                        }
                    } finally {
                        if (masked !== composed) masked.recycle()
                    }
                } finally {
                    composed.recycle()
                }
                } finally {
                    if (warped !== transformed) warped.recycle()
                }
            } finally {
                if (transformed !== original) transformed.recycle()
            }
        } finally {
            original.recycle()
        }
    }
}
