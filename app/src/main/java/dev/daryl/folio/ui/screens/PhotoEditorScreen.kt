package dev.daryl.folio.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Rect as AndroidRect
import android.graphics.Shader
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.daryl.folio.data.BlurShape
import dev.daryl.folio.data.BrushMode
import dev.daryl.folio.data.CutoutMode
import dev.daryl.folio.data.CutoutSelection
import dev.daryl.folio.data.DocCleanMode
import dev.daryl.folio.data.DrawStroke
import dev.daryl.folio.data.ExportFormat
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.ImageOverlay
import dev.daryl.folio.data.NormPoint
import dev.daryl.folio.data.PhotoEditState
import dev.daryl.folio.data.PhotoEditorEngine
import dev.daryl.folio.data.PhotoFilter
import dev.daryl.folio.data.TextBgStyle
import dev.daryl.folio.data.TextOverlay
import dev.daryl.folio.data.WarpGesture
import dev.daryl.folio.data.WarpOp
import dev.daryl.folio.data.isShape
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class EditorTab(val label: String, val icon: ImageVector) {
    CROP("Crop", Icons.Rounded.Crop),
    ADJUST("Adjust", Icons.Rounded.Tune),
    FILTERS("Filters", Icons.Rounded.AutoFixHigh),
    SCAN("Scan", Icons.Rounded.DocumentScanner),
    SPLASH("Splash", Icons.Rounded.Colorize),
    CUTOUT("Cutout", Icons.Rounded.ContentCut),
    OVERLAY("Add", Icons.Rounded.AddPhotoAlternate),
    DISTORT("Distort", Icons.Rounded.Waves),
    DRAW("Draw", Icons.Rounded.Brush),
    TEXT("Text", Icons.Rounded.TextFields),
}

private enum class AdjustParam(val label: String, val range: ClosedFloatingPointRange<Float>) {
    BRIGHTNESS("Brightness", -1f..1f),
    CONTRAST("Contrast", -1f..1f),
    SHADOWS("Shadows", -1f..1f),
    HIGHLIGHTS("Highlights", -1f..1f),
    SATURATION("Saturation", -1f..1f),
    WARMTH("Warmth", -1f..1f),
    SHARPEN("Sharpen", 0f..1f),
    VIGNETTE("Vignette", 0f..1f),
}

private enum class EyedropperTarget { DRAW, TEXT }

private enum class DragHandle {
    NONE,
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT,
    LEFT, RIGHT, TOP, BOTTOM,
    MOVE,
}

private val PALETTE = listOf(
    Color.White,
    Color(0xFF141414),
    Color(0xFFEF4444),
    Color(0xFFF59E0B),
    Color(0xFF22C55E),
    Color(0xFF3B82F6),
    Color(0xFFA855F7),
    Color(0xFFEC4899),
)

@Composable
fun PhotoEditorScreen(vm: MainViewModel, screen: Screen.PhotoEditor) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var baseBitmap by remember(screen.item.path) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(screen.item.path) { mutableStateOf<String?>(null) }
    var edit by remember(screen.item.path) { mutableStateOf(vm.editorEditState) }
    var undoStack by remember(screen.item.path) { mutableStateOf(vm.editorUndoStack) }
    var redoStack by remember(screen.item.path) { mutableStateOf(vm.editorRedoStack) }
    var tab by remember(screen.item.path) {
        mutableStateOf(runCatching { EditorTab.valueOf(vm.editorTabName) }.getOrDefault(EditorTab.CROP))
    }
    LaunchedEffect(edit) { vm.updateEditorState(edit) }
    LaunchedEffect(tab) { vm.updateEditorTab(tab.name) }
    LaunchedEffect(undoStack, redoStack) { vm.updateEditorHistory(undoStack, redoStack) }

    fun pushUndo(snapshot: PhotoEditState = edit) {
        if (undoStack.lastOrNull() != snapshot) {
            undoStack = (undoStack + snapshot).takeLast(30)
            redoStack = emptyList()
        }
    }

    fun commitEdit(next: PhotoEditState) {
        if (next != edit) {
            pushUndo(edit)
            edit = next
        }
    }

    fun performUndo() {
        val prev = undoStack.lastOrNull() ?: return
        redoStack = (redoStack + edit).takeLast(30)
        undoStack = undoStack.dropLast(1)
        edit = prev
    }

    fun performRedo() {
        val next = redoStack.lastOrNull() ?: return
        undoStack = (undoStack + edit).takeLast(30)
        redoStack = redoStack.dropLast(1)
        edit = next
    }

    var adjustParam by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }

    // Draw tool state
    var brushMode by remember { mutableStateOf(BrushMode.PEN) }
    var brushColor by remember { mutableStateOf(Color(0xFFEF4444)) }
    var brushSize by remember { mutableFloatStateOf(0.018f) } // fraction of minDim
    var eraserSoftEdge by remember { mutableStateOf(true) }
    var blurShape by remember { mutableStateOf(BlurShape.BRUSH) }
    var cloneSource by remember { mutableStateOf<NormPoint?>(null) }
    var pickingCloneSource by remember { mutableStateOf(true) }
    val activeStrokePoints = remember { mutableStateListOf<NormPoint>() }

    // Eyedropper state (shared by Draw & Text)
    var eyedropperTarget by remember { mutableStateOf<EyedropperTarget?>(null) }
    var pendingTextDraft by remember { mutableStateOf<TextOverlay?>(null) }
    var pendingTextIsEdit by remember { mutableStateOf(false) }

    // Cutout / Draw / Distort shared zoom & pan state
    var cutoutPolygonMode by remember { mutableStateOf(false) }
    val activeCutoutPoints = remember { mutableStateListOf<NormPoint>() }
    var cutoutLoupePoint by remember { mutableStateOf<NormPoint?>(null) }
    var editorZoom by remember { mutableFloatStateOf(1f) }
    var editorPan by remember { mutableStateOf(Offset.Zero) }
    var distortZoomMode by remember { mutableStateOf(false) }
    LaunchedEffect(tab) {
        if (tab != EditorTab.CUTOUT && tab != EditorTab.DRAW && tab != EditorTab.DISTORT) {
            editorZoom = 1f
            editorPan = Offset.Zero
        }
        if (tab != EditorTab.DISTORT) distortZoomMode = false
        if (tab != EditorTab.DRAW && eyedropperTarget == EyedropperTarget.DRAW) {
            eyedropperTarget = null
        }
    }

    // Distort (Mesh warp) tool state
    var distortStrength by remember { mutableFloatStateOf(0.85f) }
    val liveWarpOps = remember { mutableStateListOf<WarpOp>() }
    var distortTick by remember { mutableIntStateOf(0) }

    // Image overlay (Add cutout / image) tool state
    var selectedOverlayId by remember { mutableStateOf<String?>(null) }
    var showOverlayPicker by remember { mutableStateOf(false) }
    val overlayBitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = File(context.cacheDir, "editor_overlays").apply { mkdirs() }
                        val out = File(dir, "ov_${UUID.randomUUID()}.png")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            out.outputStream().use { output -> input.copyTo(output) }
                        }
                        out.takeIf { it.isFile && it.length() > 0 }
                    }.getOrNull()
                }
                if (copied != null) {
                    val added = ImageOverlay(path = copied.absolutePath)
                    commitEdit(edit.copy(imageOverlays = edit.imageOverlays + added))
                    selectedOverlayId = added.id
                }
            }
        }
    }

    LaunchedEffect(edit.imageOverlays) {
        val paths = edit.imageOverlays.map { it.path }.distinct()
        for (p in paths) {
            if (p !in overlayBitmaps) {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching { PhotoEditorEngine.decodeBitmap(File(p), maxDim = 900) }.getOrNull()
                }
                if (decoded != null) overlayBitmaps[p] = decoded
            }
        }
    }

    // Text tool state
    var editingText by remember { mutableStateOf<TextOverlay?>(null) }
    var showAddTextDialog by remember { mutableStateOf(false) }

    // Compare original (hold-to-peek) & Save / Discard dialogs
    var showOriginal by remember { mutableStateOf(false) }
    LaunchedEffect(edit.hasChanges) {
        if (!edit.hasChanges) showOriginal = false
    }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    LaunchedEffect(screen.item.path, screen.item.lastModified) {
        withContext(Dispatchers.IO) {
            runCatching { PhotoEditorEngine.decodeBitmap(screen.item.file, maxDim = 1400) }
        }.onSuccess { baseBitmap = it }
            .onFailure { loadError = it.message ?: "Couldn't load photo" }
    }

    val transformedBitmap = remember(baseBitmap, edit.rotationDegrees, edit.flipH, edit.flipV) {
        val src = baseBitmap ?: return@remember null
        val m = Matrix()
        if (edit.flipH || edit.flipV) m.postScale(if (edit.flipH) -1f else 1f, if (edit.flipV) -1f else 1f)
        if (edit.rotationDegrees % 360 != 0) m.postRotate(edit.rotationDegrees.toFloat())
        if (m.isIdentity) src else Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    // Live warped preview bitmap whenever mesh warp gestures or active distort ops exist
    val warpedBitmap = remember(transformedBitmap, edit.warpGestures, distortTick) {
        val src = transformedBitmap ?: return@remember null
        val all = if (liveWarpOps.isEmpty()) edit.warpGestures
        else edit.warpGestures + WarpGesture(liveWarpOps.toList())
        if (all.isEmpty()) src else PhotoEditorEngine.applyMeshWarp(src, all)
    }

    // Live pixel-adjusted preview bitmap (Document Scan/Whiten, Shadows, Highlights, Sharpen, Colour Splash)
    var pixelAdjustedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(
        warpedBitmap,
        edit.docCleanMode,
        edit.docCleanWhiten,
        edit.docCleanContrast,
        edit.shadows,
        edit.highlights,
        edit.sharpen,
        edit.splashColorArgb,
        edit.splashTolerance,
        edit.splashInvert,
    ) {
        val src = warpedBitmap
        if (src == null || !edit.hasPixelAdjustments) {
            pixelAdjustedBitmap = null
        } else {
            val snap = edit
            pixelAdjustedBitmap = withContext(Dispatchers.Default) {
                PhotoEditorEngine.applyPixelAdjustments(src, snap)
            }
        }
    }

    // Partition strokes by category so drawing Pen/Highlight/Shapes never re-runs Clone/Cutout/Blur bitmaps
    val cloneStrokes = remember(edit.strokes) { edit.strokes.filter { it.mode == BrushMode.CLONE } }
    val eraserStrokes = remember(edit.strokes) { edit.strokes.filter { it.mode == BrushMode.ERASER && it.points.isNotEmpty() } }
    val pixelStrokes = remember(edit.strokes) { edit.strokes.filter { it.mode == BrushMode.PIXELATE } }

    // Live clone/heal preview bitmap whenever clone strokes exist
    val cloneBase = pixelAdjustedBitmap ?: warpedBitmap
    val clonedBitmap = remember(cloneBase, cloneStrokes) {
        val src = cloneBase ?: return@remember null
        if (cloneStrokes.isEmpty()) return@remember src
        PhotoEditorEngine.applyCloneStrokes(src, cloneStrokes)
    }

    // Live cutout / background-blur / eraser preview bitmap whenever a cutout or eraser stroke exists
    val hasEraserStrokes = eraserStrokes.isNotEmpty()
    val cutoutPreviewBitmap = remember(clonedBitmap, edit.cutout, eraserStrokes) {
        val src = clonedBitmap ?: return@remember null
        val c = edit.cutout
        val afterCutout = if (c != null && c.points.size >= 3) {
            if (c.mode == CutoutMode.BLUR_BACKGROUND) {
                PhotoEditorEngine.applyBackgroundBlur(src, c)
            } else {
                PhotoEditorEngine.applyCutoutMask(src, c, trimToBounds = false)
            }
        } else null
        if (eraserStrokes.isNotEmpty()) {
            PhotoEditorEngine.applyEraserStrokes(afterCutout ?: src, eraserStrokes)
        } else {
            afterCutout
        }
    }

    // Live pixelated preview bitmap whenever pixelate strokes exist
    val pixelateOverlayBitmap = remember(clonedBitmap, pixelStrokes) {
        val src = clonedBitmap ?: return@remember null
        if (pixelStrokes.isEmpty()) return@remember null
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        PhotoEditorEngine.drawPixelateStrokes(AndroidCanvas(out), src, pixelStrokes)
        out
    }

    val colorFilter = remember(edit.brightness, edit.contrast, edit.saturation, edit.warmth, edit.filter, showOriginal) {
        if (showOriginal) null
        else ColorFilter.colorMatrix(ColorMatrix(PhotoEditorEngine.buildColorMatrix(edit).array))
    }

    val onRequestClose: () -> Unit = {
        if (edit.hasChanges) showDiscardDialog = true else vm.back()
    }
    BackHandler { onRequestClose() }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(Modifier.fillMaxSize().background(Color(0xFF101214))) {
        // Top bar
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier)
                .padding(horizontal = 4.dp, vertical = if (isLandscape) 2.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onRequestClose) {
                Icon(Icons.Rounded.Close, "Close", tint = Color.White)
            }
            Text(
                t(if (showOriginal) "Original" else "Edit"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.weight(1f).padding(start = 2.dp),
            )
            IconButton(onClick = { performUndo() }, enabled = undoStack.isNotEmpty()) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (undoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
            IconButton(onClick = { performRedo() }, enabled = redoStack.isNotEmpty()) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
            if (edit.hasChanges) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (showOriginal) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    showOriginal = true
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        showOriginal = false
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Compare,
                        contentDescription = "Hold to compare original",
                        tint = if (showOriginal) MaterialTheme.colorScheme.primary else Color.White,
                    )
                }
            }
            IconButton(
                onClick = {
                    commitEdit(PhotoEditState())
                    showOriginal = false
                },
                enabled = edit.hasChanges,
            ) {
                Icon(
                    Icons.Rounded.Refresh, "Reset",
                    tint = if (edit.hasChanges) Color.White else Color.White.copy(alpha = 0.35f),
                )
            }
            TextButton(
                onClick = { showSaveDialog = true },
                enabled = edit.hasChanges,
            ) {
                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(t("Save"))
            }
        }

        // Photo preview + live overlays (vignette, pixelate, draw, text, crop)
        // Full width (no outer horizontal padding) so edge crop handles receive touches even outside the image
        val previewPane: @Composable (Modifier) -> Unit = { paneModifier ->
            Box(
                paneModifier,
                contentAlignment = Alignment.Center,
            ) {
            val bmp = transformedBitmap
            val density = LocalDensity.current
            val insetPx = with(density) { 26.dp.toPx() }
            when {
                loadError != null -> Text(loadError!!, color = Color.White)
                bmp == null -> CircularProgressIndicator()
                else -> {
                    var boxSize by remember { mutableStateOf(IntSize.Zero) }
                    val imgRect = remember(boxSize, bmp.width, bmp.height, insetPx) {
                        fitRect(boxSize, bmp.width, bmp.height, insetPx)
                    }
                    val zoomableTab = tab == EditorTab.CUTOUT || tab == EditorTab.DRAW || tab == EditorTab.DISTORT
                    val activeZoom = if (zoomableTab) editorZoom else 1f
                    val activePan = if (zoomableTab) editorPan else Offset.Zero
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .onSizeChanged { boxSize = it },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Zoomable/pannable photo & layers container (used in Cutout, Draw, and Distort)
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = activeZoom
                                    scaleY = activeZoom
                                    translationX = activePan.x
                                    translationY = activePan.y
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            // 0. Checkerboard backdrop when transparent cutout or eraser strokes are active
                            val showTransparency = (edit.cutout != null && edit.cutout!!.points.size >= 3 && edit.cutout!!.producesTransparency) || hasEraserStrokes
                            if (!showOriginal && cutoutPreviewBitmap != null && showTransparency && imgRect.width > 0f && imgRect.height > 0f) {
                                CheckerboardBackdrop(imgRect)
                            }

                            // 1. Base photo (warped and/or masked cutout preview) with color filter
                            val displayBase = when {
                                showOriginal -> bmp
                                cutoutPreviewBitmap != null -> cutoutPreviewBitmap
                                clonedBitmap != null -> clonedBitmap
                                warpedBitmap != null -> warpedBitmap
                                else -> bmp
                            }
                            Image(
                                bitmap = displayBase.asImageBitmap(),
                                contentDescription = "Preview",
                                contentScale = ContentScale.Fit,
                                colorFilter = colorFilter,
                                modifier = Modifier.fillMaxSize().padding(26.dp),
                            )

                            // 2. Pixelate (privacy blur) strokes
                            if (!showOriginal && pixelateOverlayBitmap != null) {
                                Image(
                                    bitmap = pixelateOverlayBitmap.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    colorFilter = colorFilter,
                                    modifier = Modifier.fillMaxSize().padding(26.dp),
                                )
                            }

                            // 3. Image overlays, vignette, pen/highlighter strokes, and text overlays
                            if (!showOriginal && imgRect.width > 0f && imgRect.height > 0f) {
                                EditorOverlaysCanvas(
                                    imageRect = imgRect,
                                    edit = edit,
                                    overlayBitmaps = overlayBitmaps,
                                    selectedOverlayId = if (tab == EditorTab.OVERLAY) selectedOverlayId else null,
                                    activeStrokePoints = activeStrokePoints,
                                    activeBrushMode = brushMode,
                                    activeBlurShape = blurShape,
                                    activeBrushColor = brushColor,
                                    activeBrushSize = brushSize,
                                    textDragEnabled = tab == EditorTab.TEXT,
                                    overlayEditEnabled = tab == EditorTab.OVERLAY,
                                    onMoveText = { id, nx, ny ->
                                        edit = edit.copy(
                                            texts = edit.texts.map { if (it.id == id) it.copy(x = nx, y = ny) else it }
                                        )
                                    },
                                    onTapText = { item -> editingText = item },
                                    onSelectOverlay = { id -> selectedOverlayId = id },
                                    onTransformOverlay = { id, nx, ny, scaleFrac, rotDeg ->
                                        edit = edit.copy(
                                            imageOverlays = edit.imageOverlays.map {
                                                if (it.id == id) it.copy(
                                                    x = nx,
                                                    y = ny,
                                                    scaleFraction = scaleFrac,
                                                    rotationDegrees = rotDeg,
                                                ) else it
                                            }
                                        )
                                    },
                                )
                            }
                        }

                        // 4. Interactive Draw overlay (1-finger draw/shape/clone + 2-finger pinch-zoom & pan)
                        if (!showOriginal && eyedropperTarget == null && tab == EditorTab.DRAW && imgRect.width > 0f && imgRect.height > 0f) {
                            DrawZoomGestureOverlay(
                                containerSize = boxSize,
                                imageRect = imgRect,
                                zoom = editorZoom,
                                pan = editorPan,
                                onZoomPanChange = { z, p -> editorZoom = z; editorPan = p },
                                activeStrokePoints = activeStrokePoints,
                                activeBrushMode = brushMode,
                                activeBlurShape = blurShape,
                                activeBrushColor = brushColor,
                                activeBrushSize = brushSize,
                                eraserSoftEdge = eraserSoftEdge,
                                cloneSource = cloneSource,
                                pickingCloneSource = pickingCloneSource,
                                onSetCloneSource = { pt ->
                                    cloneSource = pt
                                    pickingCloneSource = false
                                },
                                onAddStroke = { stroke -> commitEdit(edit.copy(strokes = edit.strokes + stroke)) },
                            )
                        }

                        // 4b. Colour Splash tap-to-pick overlay
                        if (!showOriginal && eyedropperTarget == null && tab == EditorTab.SPLASH && imgRect.width > 0f && imgRect.height > 0f) {
                            ColorSamplerOverlay(
                                containerSize = boxSize,
                                imageRect = imgRect,
                                zoom = 1f,
                                pan = Offset.Zero,
                                sampleBitmap = warpedBitmap ?: bmp,
                                bannerText = t("Tap or drag on the photo to pick a colour"),
                                onPickColor = { pickedArgb ->
                                    commitEdit(edit.copy(splashColorArgb = pickedArgb))
                                },
                            )
                        }

                        // 4c. Eyedropper overlay (when picking colour for Draw or Text)
                        if (!showOriginal && eyedropperTarget != null && imgRect.width > 0f && imgRect.height > 0f) {
                            ColorSamplerOverlay(
                                containerSize = boxSize,
                                imageRect = imgRect,
                                zoom = activeZoom,
                                pan = activePan,
                                sampleBitmap = clonedBitmap ?: warpedBitmap ?: bmp,
                                bannerText = t("Tap or drag to pick colour"),
                                onPickColor = { pickedArgb ->
                                    val picked = Color(pickedArgb)
                                    when (eyedropperTarget) {
                                        EyedropperTarget.DRAW -> brushColor = picked
                                        EyedropperTarget.TEXT -> {
                                            val draft = pendingTextDraft?.copy(colorArgb = pickedArgb)
                                            pendingTextDraft = draft
                                            if (pendingTextIsEdit && draft != null) {
                                                editingText = draft
                                            } else {
                                                showAddTextDialog = true
                                            }
                                        }
                                        null -> Unit
                                    }
                                    eyedropperTarget = null
                                },
                            )
                        }

                        // 5. Interactive cutout (zoom + freehand/polygon trace + nudge refine) overlay + floating magnifier loupe
                        if (!showOriginal && tab == EditorTab.CUTOUT && imgRect.width > 0f && imgRect.height > 0f) {
                            CutoutOverlay(
                                containerSize = boxSize,
                                imageRect = imgRect,
                                baseBitmap = warpedBitmap ?: bmp,
                                zoom = editorZoom,
                                pan = editorPan,
                                polygonMode = cutoutPolygonMode,
                                onZoomPanChange = { z, p ->
                                    editorZoom = z
                                    editorPan = p
                                },
                                savedCutout = edit.cutout,
                                activePoints = activeCutoutPoints,
                                loupePoint = cutoutLoupePoint,
                                onLoupeChange = { cutoutLoupePoint = it },
                                onCompletePath = { pts ->
                                    if (pts.size >= 3) {
                                        val resampled = PhotoEditorEngine.resamplePolygon(pts, targetCount = 120)
                                        val prev = edit.cutout
                                        commitEdit(
                                            edit.copy(
                                                cutout = CutoutSelection(
                                                    points = resampled,
                                                    mode = prev?.mode ?: CutoutMode.KEEP_INSIDE,
                                                    featherPx = prev?.featherPx ?: 4f,
                                                    blurStrength = prev?.blurStrength ?: 16f,
                                                    trimToBounds = prev?.trimToBounds ?: true,
                                                )
                                            )
                                        )
                                    }
                                },
                                onStartNudge = { pushUndo(edit) },
                                onUpdatePoints = { updatedPts ->
                                    edit.cutout?.let { c ->
                                        edit = edit.copy(cutout = c.copy(points = updatedPts))
                                    }
                                },
                            )
                        }

                        // 6. Interactive distort (2-finger squeeze/stretch + 1-finger push OR Zoom/Pan mode)
                        if (!showOriginal && tab == EditorTab.DISTORT && imgRect.width > 0f && imgRect.height > 0f) {
                            DistortOverlay(
                                containerSize = boxSize,
                                imageRect = imgRect,
                                zoom = editorZoom,
                                pan = editorPan,
                                zoomMode = distortZoomMode,
                                onZoomPanChange = { z, p -> editorZoom = z; editorPan = p },
                                strength = distortStrength,
                                onLiveOp = { op ->
                                    liveWarpOps.add(op)
                                    distortTick++
                                },
                                onFinishGesture = {
                                    if (liveWarpOps.isNotEmpty()) {
                                        commitEdit(edit.copy(warpGestures = edit.warpGestures + WarpGesture(liveWarpOps.toList())))
                                        liveWarpOps.clear()
                                        distortTick++
                                    }
                                },
                            )
                        }

                        // 6. Interactive crop handles when on Crop tab
                        if (!showOriginal && tab == EditorTab.CROP && imgRect.width > 0f && imgRect.height > 0f) {
                            CropOverlay(
                                imageRect = imgRect,
                                state = edit,
                                onChange = { l, t, r, b ->
                                    edit = edit.copy(cropLeft = l, cropTop = t, cropRight = r, cropBottom = b)
                                },
                            )
                        }
                    }
                }
            }
        }

        }

        // Tool controls panel
        val activeToolControls: @Composable () -> Unit = {
            when (tab) {
                    EditorTab.CROP -> CropControls(
                        bitmap = transformedBitmap,
                        onRotateLeft = {
                            commitEdit(
                                edit.copy(
                                    rotationDegrees = (edit.rotationDegrees + 270) % 360,
                                    cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f,
                                )
                            )
                        },
                        onRotateRight = {
                            commitEdit(
                                edit.copy(
                                    rotationDegrees = (edit.rotationDegrees + 90) % 360,
                                    cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f,
                                )
                            )
                        },
                        onFlipH = { commitEdit(edit.copy(flipH = !edit.flipH)) },
                        onFlipV = { commitEdit(edit.copy(flipV = !edit.flipV)) },
                        onAspectRatio = { ratio ->
                            val bmp = transformedBitmap
                            if (ratio == null || bmp == null) {
                                commitEdit(edit.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f))
                            } else {
                                val imgRatio = bmp.width.toFloat() / bmp.height.toFloat()
                                val (nw, nh) = if (imgRatio > ratio) (ratio / imgRatio) to 1f else 1f to (imgRatio / ratio)
                                val l = (1f - nw) / 2f
                                val t = (1f - nh) / 2f
                                commitEdit(edit.copy(cropLeft = l, cropTop = t, cropRight = l + nw, cropBottom = t + nh))
                            }
                        },
                    )
                    EditorTab.ADJUST -> AdjustControls(
                        selected = adjustParam,
                        onSelect = { adjustParam = it },
                        value = when (adjustParam) {
                            AdjustParam.BRIGHTNESS -> edit.brightness
                            AdjustParam.CONTRAST -> edit.contrast
                            AdjustParam.SHADOWS -> edit.shadows
                            AdjustParam.HIGHLIGHTS -> edit.highlights
                            AdjustParam.SATURATION -> edit.saturation
                            AdjustParam.WARMTH -> edit.warmth
                            AdjustParam.SHARPEN -> edit.sharpen
                            AdjustParam.VIGNETTE -> edit.vignette
                        },
                        onValueChange = { v ->
                            edit = when (adjustParam) {
                                AdjustParam.BRIGHTNESS -> edit.copy(brightness = v)
                                AdjustParam.CONTRAST -> edit.copy(contrast = v)
                                AdjustParam.SHADOWS -> edit.copy(shadows = v)
                                AdjustParam.HIGHLIGHTS -> edit.copy(highlights = v)
                                AdjustParam.SATURATION -> edit.copy(saturation = v)
                                AdjustParam.WARMTH -> edit.copy(warmth = v)
                                AdjustParam.SHARPEN -> edit.copy(sharpen = v)
                                AdjustParam.VIGNETTE -> edit.copy(vignette = v)
                            }
                        },
                    )
                    EditorTab.FILTERS -> FilterControls(
                        selected = edit.filter,
                        onSelect = { commitEdit(edit.copy(filter = it)) },
                    )
                    EditorTab.SCAN -> DocCleanControls(
                        mode = edit.docCleanMode,
                        whiten = edit.docCleanWhiten,
                        contrast = edit.docCleanContrast,
                        onModeChange = { mode -> commitEdit(edit.copy(docCleanMode = mode)) },
                        onWhitenChange = { v -> edit = edit.copy(docCleanWhiten = v) },
                        onContrastChange = { v -> edit = edit.copy(docCleanContrast = v) },
                    )
                    EditorTab.SPLASH -> SplashControls(
                        colorArgb = edit.splashColorArgb,
                        tolerance = edit.splashTolerance,
                        invert = edit.splashInvert,
                        onPickPreset = { argb -> commitEdit(edit.copy(splashColorArgb = argb)) },
                        onTolerance = { tol -> edit = edit.copy(splashTolerance = tol) },
                        onInvertToggle = { commitEdit(edit.copy(splashInvert = !edit.splashInvert)) },
                        onClear = { commitEdit(edit.copy(splashColorArgb = null, splashInvert = false)) },
                    )
                    EditorTab.CUTOUT -> CutoutControls(
                        cutout = edit.cutout,
                        polygonMode = cutoutPolygonMode,
                        pendingPointsCount = activeCutoutPoints.size,
                        onPolygonModeChange = { poly ->
                            cutoutPolygonMode = poly
                            activeCutoutPoints.clear()
                        },
                        onUndoPolygonPoint = {
                            if (activeCutoutPoints.isNotEmpty()) activeCutoutPoints.removeAt(activeCutoutPoints.lastIndex)
                        },
                        onClosePolygon = {
                            if (activeCutoutPoints.size >= 3) {
                                val resampled = PhotoEditorEngine.resamplePolygon(activeCutoutPoints.toList(), targetCount = 120)
                                val prev = edit.cutout
                                commitEdit(
                                    edit.copy(
                                        cutout = CutoutSelection(
                                            points = resampled,
                                            mode = prev?.mode ?: CutoutMode.KEEP_INSIDE,
                                            featherPx = prev?.featherPx ?: 4f,
                                            blurStrength = prev?.blurStrength ?: 16f,
                                            trimToBounds = prev?.trimToBounds ?: true,
                                        )
                                    )
                                )
                                activeCutoutPoints.clear()
                            }
                        },
                        zoom = editorZoom,
                        onResetZoom = { editorZoom = 1f; editorPan = Offset.Zero },
                        onModeChange = { mode ->
                            edit.cutout?.let { commitEdit(edit.copy(cutout = it.copy(mode = mode))) }
                        },
                        onFeather = { f ->
                            edit.cutout?.let { edit = edit.copy(cutout = it.copy(featherPx = f)) }
                        },
                        onBlurStrength = { b ->
                            edit.cutout?.let { edit = edit.copy(cutout = it.copy(blurStrength = b)) }
                        },
                        onTrimToggle = {
                            edit.cutout?.let { commitEdit(edit.copy(cutout = it.copy(trimToBounds = !it.trimToBounds))) }
                        },
                        onClear = {
                            activeCutoutPoints.clear()
                            commitEdit(edit.copy(cutout = null))
                        },
                    )
                    EditorTab.OVERLAY -> OverlayControls(
                        overlays = edit.imageOverlays,
                        selectedId = selectedOverlayId,
                        onAdd = { showOverlayPicker = true },
                        onOpacity = { op ->
                            val id = selectedOverlayId ?: return@OverlayControls
                            edit = edit.copy(
                                imageOverlays = edit.imageOverlays.map {
                                    if (it.id == id) it.copy(opacity = op) else it
                                }
                            )
                        },
                        onFlipH = {
                            val id = selectedOverlayId ?: return@OverlayControls
                            commitEdit(
                                edit.copy(
                                    imageOverlays = edit.imageOverlays.map {
                                        if (it.id == id) it.copy(flipH = !it.flipH) else it
                                    }
                                )
                            )
                        },
                        onRemoveSelected = {
                            val id = selectedOverlayId ?: return@OverlayControls
                            commitEdit(edit.copy(imageOverlays = edit.imageOverlays.filterNot { it.id == id }))
                            selectedOverlayId = edit.imageOverlays.lastOrNull()?.id
                        },
                    )
                    EditorTab.DISTORT -> DistortControls(
                        strength = distortStrength,
                        onStrength = { distortStrength = it },
                        zoomMode = distortZoomMode,
                        onZoomModeToggle = { distortZoomMode = it },
                        zoom = editorZoom,
                        onResetZoom = { editorZoom = 1f; editorPan = Offset.Zero },
                        canUndo = edit.warpGestures.isNotEmpty(),
                        onUndo = {
                            if (edit.warpGestures.isNotEmpty()) {
                                commitEdit(edit.copy(warpGestures = edit.warpGestures.dropLast(1)))
                            }
                        },
                        onReset = {
                            liveWarpOps.clear()
                            commitEdit(edit.copy(warpGestures = emptyList()))
                            distortTick++
                        },
                    )
                    EditorTab.DRAW -> DrawControls(
                        mode = brushMode,
                        onMode = { m ->
                            brushMode = m
                            if (m == BrushMode.CLONE && cloneSource == null) pickingCloneSource = true
                        },
                        color = brushColor,
                        onColor = { brushColor = it },
                        eyedropperActive = eyedropperTarget == EyedropperTarget.DRAW,
                        onToggleEyedropper = {
                            eyedropperTarget = if (eyedropperTarget == EyedropperTarget.DRAW) null else EyedropperTarget.DRAW
                        },
                        size = brushSize,
                        onSize = { brushSize = it },
                        eraserSoftEdge = eraserSoftEdge,
                        onEraserSoftEdge = { eraserSoftEdge = it },
                        blurShape = blurShape,
                        onBlurShape = { blurShape = it },
                        cloneSourceSet = cloneSource != null,
                        pickingCloneSource = pickingCloneSource,
                        onPickingCloneSource = { pickingCloneSource = it },
                        zoom = editorZoom,
                        onResetZoom = { editorZoom = 1f; editorPan = Offset.Zero },
                        canUndo = edit.strokes.isNotEmpty(),
                        onUndo = {
                            if (edit.strokes.isNotEmpty()) commitEdit(edit.copy(strokes = edit.strokes.dropLast(1)))
                        },
                        onClear = { commitEdit(edit.copy(strokes = emptyList())) },
                    )
                    EditorTab.TEXT -> TextControls(
                        hasTexts = edit.texts.isNotEmpty(),
                        onAdd = { showAddTextDialog = true },
                        onClear = { commitEdit(edit.copy(texts = emptyList())) },
                    )
                }
        }

        val toolTabStrip: @Composable () -> Unit = {
            // Mode switcher (scrollable so all tools have generous tap targets)
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = if (isLandscape) 4.dp else 6.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(EditorTab.entries) { t ->
                    val active = t == tab
                    val tint = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f)
                    Column(
                        Modifier
                            .width(if (isLandscape) 56.dp else 60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { tab = t }
                            .padding(vertical = if (isLandscape) 6.dp else 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(t.icon, t(t.label), tint = tint, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.height(3.dp))
                        Text(t(t.label), style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                    }
                }
            }
        }

        if (isLandscape) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                previewPane(Modifier.weight(1.35f).fillMaxHeight())
                VerticalDivider(color = Color.White.copy(alpha = 0.1f))
                Surface(
                    color = Color(0xFF1A1D21),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            activeToolControls()
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        toolTabStrip()
                    }
                }
            }
        } else {
            previewPane(Modifier.weight(1f).fillMaxWidth())
            Surface(color = Color(0xFF1A1D21)) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                    activeToolControls()
                    toolTabStrip()
                }
            }
        }
    }

    if (showAddTextDialog) {
        TextOverlayDialog(
            initial = pendingTextDraft,
            isNew = true,
            onPickFromPhoto = { draft ->
                pendingTextDraft = draft
                pendingTextIsEdit = false
                showAddTextDialog = false
                eyedropperTarget = EyedropperTarget.TEXT
            },
            onConfirm = { overlay ->
                showAddTextDialog = false
                pendingTextDraft = null
                commitEdit(edit.copy(texts = edit.texts + overlay))
            },
            onDelete = null,
            onDismiss = {
                showAddTextDialog = false
                pendingTextDraft = null
            },
        )
    }

    editingText?.let { current ->
        TextOverlayDialog(
            initial = current,
            isNew = false,
            onPickFromPhoto = { draft ->
                pendingTextDraft = draft
                pendingTextIsEdit = true
                editingText = null
                eyedropperTarget = EyedropperTarget.TEXT
            },
            onConfirm = { updated ->
                editingText = null
                pendingTextDraft = null
                commitEdit(edit.copy(texts = edit.texts.map { if (it.id == current.id) updated else it }))
            },
            onDelete = {
                editingText = null
                pendingTextDraft = null
                commitEdit(edit.copy(texts = edit.texts.filterNot { it.id == current.id }))
            },
            onDismiss = {
                editingText = null
                pendingTextDraft = null
            },
        )
    }

    if (showOverlayPicker) {
        OverlayPickerDialog(
            onPickFile = { file ->
                showOverlayPicker = false
                val added = ImageOverlay(path = file.absolutePath)
                commitEdit(edit.copy(imageOverlays = edit.imageOverlays + added))
                selectedOverlayId = added.id
            },
            onBrowseGallery = {
                showOverlayPicker = false
                imagePickerLauncher.launch("image/*")
            },
            onDismiss = { showOverlayPicker = false },
        )
    }

    if (showSaveDialog) {
        val hasCutout = (edit.cutout != null && edit.cutout!!.points.size >= 3 && edit.cutout!!.producesTransparency) || hasEraserStrokes
        val srcExt = FileTypes.extension(screen.item.name)
        val defaultFormat = when {
            hasCutout -> ExportFormat.PNG
            srcExt == "png" -> ExportFormat.PNG
            srcExt == "webp" -> ExportFormat.WEBP
            else -> ExportFormat.JPEG
        }
        var maxDim by remember { mutableIntStateOf(4096) }
        var exportFormat by remember { mutableStateOf(defaultFormat) }
        var quality by remember { mutableIntStateOf(92) }
        var estBytes by remember { mutableStateOf<Long?>(null) }

        val previewForEst = cutoutPreviewBitmap ?: clonedBitmap ?: warpedBitmap ?: transformedBitmap
        val cropWFrac = (edit.cropRight - edit.cropLeft).coerceIn(0.05f, 1f)
        val cropHFrac = (edit.cropBottom - edit.cropTop).coerceIn(0.05f, 1f)
        val origDims = remember(screen.item.path, edit.rotationDegrees) {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(screen.item.file.absolutePath, opts)
            val rot = (edit.rotationDegrees % 180) != 0
            val w = (if (rot) opts.outHeight else opts.outWidth).coerceAtLeast(previewForEst?.width ?: 1000)
            val h = (if (rot) opts.outWidth else opts.outHeight).coerceAtLeast(previewForEst?.height ?: 1000)
            w to h
        }
        val targetDims = remember(origDims, maxDim, cropWFrac, cropHFrac) {
            val (ow, oh) = origDims
            val largest = maxOf(ow, oh)
            val scale = if (largest > maxDim) maxDim.toFloat() / largest else 1f
            val sw = (ow * scale * cropWFrac).roundToInt().coerceAtLeast(1)
            val sh = (oh * scale * cropHFrac).roundToInt().coerceAtLeast(1)
            sw to sh
        }

        LaunchedEffect(previewForEst, targetDims, exportFormat, quality) {
            val bmp = previewForEst ?: return@LaunchedEffect
            estBytes = withContext(Dispatchers.IO) {
                runCatching {
                    PhotoEditorEngine.estimateExportBytes(
                        previewBitmap = bmp,
                        targetWidth = targetDims.first,
                        targetHeight = targetDims.second,
                        format = exportFormat,
                        quality = quality,
                    )
                }.getOrNull()
            }
        }

        val resOptions = listOf(
            "Original" to 4096,
            "2048 px" to 2048,
            "1280 px" to 1280,
            "800 px" to 800,
        )
        val availableFormats = if (hasCutout) listOf(ExportFormat.PNG, ExportFormat.WEBP) else ExportFormat.entries

        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(t(if (hasCutout) "Save transparent cutout" else "Save edited photo")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${t("Resolution")} (${targetDims.first} × ${targetDims.second})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(resOptions) { (label, dim) ->
                            FilterChip(
                                selected = maxDim == dim,
                                onClick = { maxDim = dim },
                                label = { Text(t(label)) },
                            )
                        }
                    }

                    Text(
                        t("Format"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableFormats.forEach { fmt ->
                            FilterChip(
                                selected = exportFormat == fmt,
                                onClick = { exportFormat = fmt },
                                label = { Text(fmt.label) },
                            )
                        }
                    }

                    if (exportFormat != ExportFormat.PNG) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t("Quality"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            Text("$quality%", style = MaterialTheme.typography.labelMedium)
                        }
                        Slider(
                            value = quality.toFloat(),
                            onValueChange = { quality = it.roundToInt().coerceIn(50, 100) },
                            valueRange = 50f..100f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    estBytes?.let { bytes ->
                        Text(
                            "${t("Estimated size")}: ~${formatSize(bytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                if (hasCutout) {
                    TextButton(onClick = {
                        showSaveDialog = false
                        vm.saveEditedPhoto(
                            screen.item, edit,
                            overwrite = false,
                            maxExportDim = maxDim,
                            saveToCutoutsDir = true,
                            quality = quality,
                            exportFormat = exportFormat,
                        )
                    }) { Text(t("Save to Cutouts")) }
                } else {
                    TextButton(onClick = {
                        showSaveDialog = false
                        vm.saveEditedPhoto(
                            screen.item, edit,
                            overwrite = false,
                            maxExportDim = maxDim,
                            quality = quality,
                            exportFormat = exportFormat,
                        )
                    }) { Text(t("Save as copy")) }
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showSaveDialog = false }) { Text(t("Cancel")) }
                    if (hasCutout) {
                        TextButton(onClick = {
                            showSaveDialog = false
                            vm.saveEditedPhoto(
                                screen.item, edit,
                                overwrite = false,
                                maxExportDim = maxDim,
                                saveToCutoutsDir = false,
                                quality = quality,
                                exportFormat = exportFormat,
                            )
                        }) { Text(t("Next to photo")) }
                    } else {
                        TextButton(onClick = {
                            showSaveDialog = false
                            vm.saveEditedPhoto(
                                screen.item, edit,
                                overwrite = true,
                                maxExportDim = maxDim,
                                quality = quality,
                                exportFormat = exportFormat,
                            )
                        }) { Text(t("Overwrite"), color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(t("Discard changes?")) },
            text = { Text(t("Your edits haven't been saved.")) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    vm.back()
                }) { Text(t("Discard"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text(t("Keep editing")) }
            },
        )
    }
}

@Composable
private fun EditorOverlaysCanvas(
    imageRect: Rect,
    edit: PhotoEditState,
    overlayBitmaps: Map<String, Bitmap>,
    selectedOverlayId: String?,
    activeStrokePoints: List<NormPoint>,
    activeBrushMode: BrushMode,
    activeBlurShape: BlurShape,
    activeBrushColor: Color,
    activeBrushSize: Float,
    textDragEnabled: Boolean,
    overlayEditEnabled: Boolean,
    onMoveText: (id: String, x: Float, y: Float) -> Unit,
    onTapText: (TextOverlay) -> Unit,
    onSelectOverlay: (String?) -> Unit,
    onTransformOverlay: (id: String, x: Float, y: Float, scaleFrac: Float, rotDeg: Float) -> Unit,
) {
    var draggingTextId by remember { mutableStateOf<String?>(null) }
    val latestTexts by rememberUpdatedState(edit.texts)
    val latestOverlays by rememberUpdatedState(edit.imageOverlays)
    val latestSelectedOverlayId by rememberUpdatedState(selectedOverlayId)
    val latestOnMoveText by rememberUpdatedState(onMoveText)
    val latestOnTapText by rememberUpdatedState(onTapText)
    val latestOnSelectOverlay by rememberUpdatedState(onSelectOverlay)
    val latestOnTransformOverlay by rememberUpdatedState(onTransformOverlay)

    fun hitTestOverlay(pos: Offset, overlays: List<ImageOverlay>): ImageOverlay? {
        return overlays.asReversed().firstOrNull { item ->
            val bmp = overlayBitmaps[item.path]
            val cx = imageRect.left + item.x * imageRect.width
            val cy = imageRect.top + item.y * imageRect.height
            val halfW = (item.scaleFraction * imageRect.width) / 2f
            val ratio = if (bmp != null && bmp.width > 0) bmp.height.toFloat() / bmp.width else 1f
            val halfH = halfW * ratio
            val r = maxOf(halfW, halfH, 32f)
            hypot(pos.x - cx, pos.y - cy) <= r * 1.15f
        }
    }

    fun hitTestText(pos: Offset, texts: List<TextOverlay>): TextOverlay? {
        val minDim = minOf(imageRect.width, imageRect.height)
        return texts.asReversed().firstOrNull { item ->
            val cx = imageRect.left + item.x * imageRect.width
            val cy = imageRect.top + item.y * imageRect.height
            val estHalfW = maxOf(minDim * 0.16f, item.text.length * item.sizeFraction * minDim * 0.34f)
            val estHalfH = maxOf(minDim * 0.09f, item.sizeFraction * minDim * 1.1f)
            abs(pos.x - cx) <= estHalfW && abs(pos.y - cy) <= estHalfH
        }
    }

    val gestureMod = when {
        overlayEditEnabled -> Modifier.pointerInput(imageRect) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val hit = hitTestOverlay(down.position, latestOverlays)
                val activeId = hit?.id ?: latestSelectedOverlayId
                if (hit != null && hit.id != latestSelectedOverlayId) {
                    latestOnSelectOverlay(hit.id)
                }
                do {
                    val event = awaitPointerEvent()
                    val pan = event.calculatePan()
                    val zoom = event.calculateZoom()
                    val rot = event.calculateRotation()
                    val cur = activeId?.let { target -> latestOverlays.firstOrNull { it.id == target } }
                    if (cur != null && (pan != Offset.Zero || zoom != 1f || rot != 0f)) {
                        val nx = (cur.x + pan.x / imageRect.width).coerceIn(0.02f, 0.98f)
                        val ny = (cur.y + pan.y / imageRect.height).coerceIn(0.02f, 0.98f)
                        val ns = (cur.scaleFraction * zoom).coerceIn(0.08f, 1.8f)
                        val nr = cur.rotationDegrees + rot
                        latestOnTransformOverlay(cur.id, nx, ny, ns, nr)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
        textDragEnabled -> Modifier
            .pointerInput(imageRect) {
                detectTapGestures { tap ->
                    hitTestText(tap, latestTexts)?.let { latestOnTapText(it) }
                }
            }
            .pointerInput(imageRect) {
                detectDragGestures(
                    onDragStart = { start -> draggingTextId = hitTestText(start, latestTexts)?.id },
                    onDragEnd = { draggingTextId = null },
                    onDragCancel = { draggingTextId = null },
                    onDrag = { change, dragAmount ->
                        val id = draggingTextId ?: return@detectDragGestures
                        val cur = latestTexts.firstOrNull { it.id == id } ?: return@detectDragGestures
                        change.consume()
                        val nx = (cur.x + dragAmount.x / imageRect.width).coerceIn(0.05f, 0.95f)
                        val ny = (cur.y + dragAmount.y / imageRect.height).coerceIn(0.05f, 0.95f)
                        latestOnMoveText(id, nx, ny)
                    },
                )
            }
        else -> Modifier
    }

    val selectedRingColor = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize().then(gestureMod)) {
        val minDim = minOf(imageRect.width, imageRect.height)

        // 0. Image / Cutout overlays (rendered using the exact same engine math as export)
        if (edit.imageOverlays.isNotEmpty()) {
            val nc = drawContext.canvas.nativeCanvas
            nc.save()
            nc.translate(imageRect.left, imageRect.top)
            PhotoEditorEngine.drawImageOverlays(
                canvas = nc,
                width = imageRect.width.roundToInt().coerceAtLeast(1),
                height = imageRect.height.roundToInt().coerceAtLeast(1),
                overlays = edit.imageOverlays,
                decodedCache = overlayBitmaps,
            )
            nc.restore()

            // Selection frame for the active image overlay
            val sel = selectedOverlayId?.let { id -> edit.imageOverlays.firstOrNull { it.id == id } }
            if (sel != null) {
                val bmp = overlayBitmaps[sel.path]
                val w = sel.scaleFraction * imageRect.width
                val h = w * (if (bmp != null && bmp.width > 0) bmp.height.toFloat() / bmp.width else 1f)
                val cx = imageRect.left + sel.x * imageRect.width
                val cy = imageRect.top + sel.y * imageRect.height
                drawContext.canvas.save()
                drawContext.canvas.translate(cx, cy)
                drawContext.canvas.rotate(sel.rotationDegrees)
                drawRect(
                    color = selectedRingColor,
                    topLeft = Offset(-w / 2f, -h / 2f),
                    size = Size(w, h),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                    ),
                )
                drawContext.canvas.restore()
            }
        }

        // 1. Live Vignette
        if (edit.vignette > 0.005f) {
            val radius = hypot(imageRect.width / 2f, imageRect.height / 2f)
            drawRect(
                brush = Brush.radialGradient(
                    0f to Color.Transparent,
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = (edit.vignette * 0.85f).coerceIn(0f, 0.88f)),
                    center = Offset(imageRect.left + imageRect.width / 2f, imageRect.top + imageRect.height / 2f),
                    radius = radius,
                ),
                topLeft = Offset(imageRect.left, imageRect.top),
                size = Size(imageRect.width, imageRect.height),
            )
        }

        // 2. Saved Pen & Highlighter strokes + live active stroke
        val activeLiveStroke = if (activeStrokePoints.isNotEmpty()) {
            DrawStroke(
                points = activeStrokePoints.toList(),
                colorArgb = activeBrushColor.toArgb(),
                widthFraction = activeBrushSize,
                mode = activeBrushMode,
                blurShape = activeBlurShape,
            )
        } else null
        fun drawOneStroke(stroke: DrawStroke, isLive: Boolean) {
            if (stroke.points.isEmpty()) return
            val isPixelEraseOrClone = stroke.mode == BrushMode.PIXELATE || stroke.mode == BrushMode.ERASER || stroke.mode == BrushMode.CLONE
            if (isPixelEraseOrClone && !isLive) return

            val w = (stroke.widthFraction * minDim).coerceAtLeast(2f)
            val color = when (stroke.mode) {
                BrushMode.HIGHLIGHTER -> Color(stroke.colorArgb).copy(alpha = 0.42f)
                BrushMode.PIXELATE -> Color.White.copy(alpha = 0.45f)
                BrushMode.ERASER -> Color(0xFFF43F5E).copy(alpha = 0.45f)
                BrushMode.CLONE -> Color(0xFF38BDF8).copy(alpha = 0.45f)
                else -> Color(stroke.colorArgb)
            }
            if (stroke.mode == BrushMode.PIXELATE && stroke.blurShape != BlurShape.BRUSH) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                val fillCol = Color.White.copy(alpha = 0.22f)
                val outlineStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash)
                when (stroke.blurShape) {
                    BlurShape.RECT -> if (stroke.points.size >= 2) {
                        val s0 = Offset(imageRect.left + stroke.points.first().x * imageRect.width, imageRect.top + stroke.points.first().y * imageRect.height)
                        val s1 = Offset(imageRect.left + stroke.points.last().x * imageRect.width, imageRect.top + stroke.points.last().y * imageRect.height)
                        val tl = Offset(minOf(s0.x, s1.x), minOf(s0.y, s1.y))
                        val sz = Size(abs(s1.x - s0.x), abs(s1.y - s0.y))
                        drawRect(fillCol, tl, sz)
                        drawRect(Color.White, tl, sz, style = outlineStroke)
                    }
                    BlurShape.OVAL -> if (stroke.points.size >= 2) {
                        val s0 = Offset(imageRect.left + stroke.points.first().x * imageRect.width, imageRect.top + stroke.points.first().y * imageRect.height)
                        val s1 = Offset(imageRect.left + stroke.points.last().x * imageRect.width, imageRect.top + stroke.points.last().y * imageRect.height)
                        val tl = Offset(minOf(s0.x, s1.x), minOf(s0.y, s1.y))
                        val sz = Size(abs(s1.x - s0.x), abs(s1.y - s0.y))
                        drawOval(fillCol, tl, sz)
                        drawOval(Color.White, tl, sz, style = outlineStroke)
                    }
                    BlurShape.AREA -> if (stroke.points.size >= 2) {
                        val path = Path().apply {
                            val p0 = stroke.points[0]
                            moveTo(imageRect.left + p0.x * imageRect.width, imageRect.top + p0.y * imageRect.height)
                            for (i in 1 until stroke.points.size) {
                                val p = stroke.points[i]
                                lineTo(imageRect.left + p.x * imageRect.width, imageRect.top + p.y * imageRect.height)
                            }
                            if (stroke.points.size >= 3) close()
                        }
                        if (stroke.points.size >= 3) drawPath(path, fillCol)
                        drawPath(path, Color.White, style = outlineStroke)
                    }
                    BlurShape.BRUSH -> Unit
                }
            } else if (stroke.mode.isShape) {
                if (stroke.points.size >= 2) {
                    val p0 = stroke.points.first()
                    val p1 = stroke.points.last()
                    val s0 = Offset(imageRect.left + p0.x * imageRect.width, imageRect.top + p0.y * imageRect.height)
                    val s1 = Offset(imageRect.left + p1.x * imageRect.width, imageRect.top + p1.y * imageRect.height)
                    when (stroke.mode) {
                        BrushMode.LINE -> drawLine(color, s0, s1, strokeWidth = w, cap = StrokeCap.Round)
                        BrushMode.ARROW -> {
                            drawLine(color, s0, s1, strokeWidth = w, cap = StrokeCap.Round)
                            val angle = atan2((s1.y - s0.y).toDouble(), (s1.x - s0.x).toDouble())
                            val headLen = (w * 3.4f).coerceIn(18f, minDim * 0.12f)
                            val wingAngle = Math.toRadians(28.0)
                            val w1 = Offset(
                                s1.x - (headLen * cos(angle - wingAngle)).toFloat(),
                                s1.y - (headLen * sin(angle - wingAngle)).toFloat(),
                            )
                            val w2 = Offset(
                                s1.x - (headLen * cos(angle + wingAngle)).toFloat(),
                                s1.y - (headLen * sin(angle + wingAngle)).toFloat(),
                            )
                            drawLine(color, s1, w1, strokeWidth = w, cap = StrokeCap.Round)
                            drawLine(color, s1, w2, strokeWidth = w, cap = StrokeCap.Round)
                        }
                        BrushMode.RECT -> {
                            val left = minOf(s0.x, s1.x)
                            val top = minOf(s0.y, s1.y)
                            drawRect(
                                color = color,
                                topLeft = Offset(left, top),
                                size = Size(abs(s1.x - s0.x), abs(s1.y - s0.y)),
                                style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        BrushMode.OVAL -> {
                            val left = minOf(s0.x, s1.x)
                            val top = minOf(s0.y, s1.y)
                            drawOval(
                                color = color,
                                topLeft = Offset(left, top),
                                size = Size(abs(s1.x - s0.x), abs(s1.y - s0.y)),
                                style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        else -> Unit
                    }
                }
            } else if (stroke.points.size == 1) {
                val p = stroke.points[0]
                drawCircle(
                    color = color,
                    radius = w / 2f,
                    center = Offset(imageRect.left + p.x * imageRect.width, imageRect.top + p.y * imageRect.height),
                )
            } else {
                val path = Path().apply {
                    val p0 = stroke.points[0]
                    moveTo(imageRect.left + p0.x * imageRect.width, imageRect.top + p0.y * imageRect.height)
                    for (i in 1 until stroke.points.size) {
                        val p = stroke.points[i]
                        lineTo(imageRect.left + p.x * imageRect.width, imageRect.top + p.y * imageRect.height)
                    }
                }
                drawPath(path, color = color, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        for (stroke in edit.strokes) drawOneStroke(stroke, isLive = false)
        if (activeLiveStroke != null) drawOneStroke(activeLiveStroke, isLive = true)

        // 3. Text overlays (rendered using the exact same Android Paint as export for 100% WYSIWYG)
        if (edit.texts.isNotEmpty()) {
            val nc = drawContext.canvas.nativeCanvas
            nc.save()
            nc.translate(imageRect.left, imageRect.top)
            PhotoEditorEngine.drawOverlays(
                canvas = nc,
                width = imageRect.width.roundToInt().coerceAtLeast(1),
                height = imageRect.height.roundToInt().coerceAtLeast(1),
                state = PhotoEditState(texts = edit.texts),
            )
            nc.restore()
        }
    }
}

@Composable
private fun DrawControls(
    mode: BrushMode,
    onMode: (BrushMode) -> Unit,
    color: Color,
    onColor: (Color) -> Unit,
    eyedropperActive: Boolean,
    onToggleEyedropper: () -> Unit,
    size: Float,
    onSize: (Float) -> Unit,
    eraserSoftEdge: Boolean,
    onEraserSoftEdge: (Boolean) -> Unit,
    blurShape: BlurShape,
    onBlurShape: (BlurShape) -> Unit,
    cloneSourceSet: Boolean,
    pickingCloneSource: Boolean,
    onPickingCloneSource: (Boolean) -> Unit,
    zoom: Float,
    onResetZoom: () -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onClear: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(BrushMode.entries) { m ->
                    FilterChip(
                        selected = m == mode,
                        onClick = { onMode(m) },
                        label = { Text(t(m.label)) },
                    )
                }
                if (zoom > 1.05f) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = onResetZoom,
                            label = { Text("1×") },
                        )
                    }
                }
            }
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo, "Undo stroke",
                    tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
            IconButton(onClick = onClear, enabled = canUndo) {
                Icon(
                    Icons.Rounded.DeleteSweep, "Clear strokes",
                    tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
        }
        if (mode != BrushMode.PIXELATE || blurShape == BlurShape.BRUSH) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Size"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = size,
                    onValueChange = onSize,
                    valueRange = 0.006f..0.06f,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (mode == BrushMode.PIXELATE) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(BlurShape.entries) { shape ->
                    FilterChip(
                        selected = shape == blurShape,
                        onClick = { onBlurShape(shape) },
                        label = { Text(t(shape.label)) },
                    )
                }
            }
        } else if (mode == BrushMode.ERASER) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = !eraserSoftEdge,
                    onClick = { onEraserSoftEdge(false) },
                    label = { Text(t("Hard edge")) },
                )
                FilterChip(
                    selected = eraserSoftEdge,
                    onClick = { onEraserSoftEdge(true) },
                    label = { Text(t("Soft edge")) },
                )
            }
        } else if (mode == BrushMode.CLONE) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = pickingCloneSource || !cloneSourceSet,
                    onClick = { onPickingCloneSource(true) },
                    leadingIcon = { Icon(Icons.Rounded.MyLocation, null, Modifier.size(16.dp)) },
                    label = { Text(t("Pick source")) },
                )
                FilterChip(
                    selected = cloneSourceSet && !pickingCloneSource,
                    enabled = cloneSourceSet,
                    onClick = { onPickingCloneSource(false) },
                    label = { Text(t("Heal brush")) },
                )
                Text(
                    t(if (!cloneSourceSet || pickingCloneSource) "Tap photo to set source" else "Brush over spot to heal"),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                )
            }
        } else {
            val isCustomColor = color !in PALETTE
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (eyedropperActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.14f))
                            .border(
                                width = if (eyedropperActive) 2.dp else 1.dp,
                                color = if (eyedropperActive) Color.White else Color.White.copy(alpha = 0.45f),
                                shape = CircleShape,
                            )
                            .clickable { onToggleEyedropper() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Colorize, t("Eyedropper"), tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                if (isCustomColor) {
                    item {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        )
                    }
                }
                items(PALETTE) { swatch ->
                    val selected = swatch == color
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                                shape = CircleShape,
                            )
                            .clickable { onColor(swatch) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TextControls(hasTexts: Boolean, onAdd: () -> Unit, onClear: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onAdd) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Add text"))
            }
            if (hasTexts) {
                TextButton(onClick = onClear) {
                    Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(t("Clear all"))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            t(
                if (hasTexts) "Drag text on the photo to move it • Tap text to edit or remove"
                else "Add captions, labels, or notes anywhere on the photo"
            ),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun TextOverlayDialog(
    initial: TextOverlay?,
    isNew: Boolean,
    onPickFromPhoto: (TextOverlay) -> Unit,
    onConfirm: (TextOverlay) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial?.text ?: "") }
    var color by remember(initial) { mutableStateOf(initial?.let { Color(it.colorArgb) } ?: Color.White) }
    var bgStyle by remember(initial) { mutableStateOf(initial?.bgStyle ?: TextBgStyle.DARK) }
    var sizeFraction by remember(initial) { mutableFloatStateOf(initial?.sizeFraction ?: 0.065f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t(if (isNew) "Add text" else "Edit text")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(t("Type text…")) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Size selector
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("S" to 0.045f, "M" to 0.065f, "L" to 0.095f).forEach { (label, frac) ->
                        FilterChip(
                            selected = abs(sizeFraction - frac) < 0.005f,
                            onClick = { sizeFraction = frac },
                            label = { Text(t(label)) },
                        )
                    }
                }
                // Background / Speech bubble style
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TextBgStyle.entries) { style ->
                        FilterChip(
                            selected = bgStyle == style,
                            onClick = {
                                bgStyle = style
                                // Auto-pick high-contrast text color when switching to/from white bubbles
                                val isLightBg = style == TextBgStyle.LIGHT ||
                                    style == TextBgStyle.SPEECH_LEFT ||
                                    style == TextBgStyle.SPEECH_RIGHT ||
                                    style == TextBgStyle.THOUGHT
                                if (isLightBg && color == Color.White) {
                                    color = Color(0xFF141414)
                                } else if (!isLightBg && color == Color(0xFF141414)) {
                                    color = Color.White
                                }
                            },
                            label = { Text(t(style.label)) },
                        )
                    }
                }
                // Color swatches + Eyedropper
                val isCustomColor = color !in PALETTE
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable {
                                    val draft = (initial ?: TextOverlay(text = text)).copy(
                                        text = text,
                                        colorArgb = color.toArgb(),
                                        bgStyle = bgStyle,
                                        sizeFraction = sizeFraction,
                                    )
                                    onPickFromPhoto(draft)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Colorize,
                                t("Eyedropper"),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (isCustomColor) {
                        item {
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape),
                            )
                        }
                    }
                    items(PALETTE) { swatch ->
                        val selected = swatch == color
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                    shape = CircleShape,
                                )
                                .clickable { color = swatch },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    val result = (initial ?: TextOverlay(text = text.trim())).copy(
                        text = text.trim(),
                        colorArgb = color.toArgb(),
                        bgStyle = bgStyle,
                        sizeFraction = sizeFraction,
                    )
                    onConfirm(result)
                },
            ) { Text(t("Done")) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(t("Remove"), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(t("Cancel")) }
            }
        },
    )
}

@Composable
private fun CropControls(
    bitmap: Bitmap?,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onAspectRatio: (Float?) -> Unit,
) {
    var selectedRatio by remember { mutableIntStateOf(0) }
    val ratios = listOf(
        "Free" to null,
        "1:1" to 1f,
        "4:3" to 4f / 3f,
        "3:2" to 3f / 2f,
        "16:9" to 16f / 9f,
        "9:16" to 9f / 16f,
    )
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(ratios) { idx, (label, ratio) ->
                FilterChip(
                    selected = selectedRatio == idx,
                    onClick = {
                        selectedRatio = idx
                        if (bitmap != null) onAspectRatio(ratio)
                    },
                    label = { Text(t(label)) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = onRotateLeft) {
                Icon(Icons.AutoMirrored.Rounded.RotateLeft, "Rotate left", tint = Color.White)
            }
            IconButton(onClick = onRotateRight) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, "Rotate right", tint = Color.White)
            }
            IconButton(onClick = onFlipH) {
                Icon(Icons.Rounded.Flip, "Flip horizontal", tint = Color.White)
            }
            IconButton(onClick = onFlipV) {
                Icon(
                    Icons.Rounded.Flip, "Flip vertical", tint = Color.White,
                    modifier = Modifier.size(24.dp).rotate(90f),
                )
            }
        }
    }
}

@Composable
private fun AdjustControls(
    selected: AdjustParam,
    onSelect: (AdjustParam) -> Unit,
    value: Float,
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t(selected.label),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.weight(1f),
            )
            Text(
                "${(value * 100).roundToInt()}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = selected.range,
            modifier = Modifier.fillMaxWidth(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AdjustParam.entries) { param ->
                FilterChip(
                    selected = param == selected,
                    onClick = { onSelect(param) },
                    label = { Text(t(param.label)) },
                )
            }
        }
    }
}

@Composable
private fun FilterControls(selected: PhotoFilter, onSelect: (PhotoFilter) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(PhotoFilter.entries) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(t(filter.label)) },
            )
        }
    }
}

@Composable
private fun DocCleanControls(
    mode: DocCleanMode,
    whiten: Float,
    contrast: Float,
    onModeChange: (DocCleanMode) -> Unit,
    onWhitenChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(DocCleanMode.entries) { item ->
                FilterChip(
                    selected = mode == item,
                    onClick = { onModeChange(item) },
                    label = { Text(t(item.label)) },
                )
            }
        }
        if (mode != DocCleanMode.OFF) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("Whiten"),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.width(68.dp),
                )
                Slider(
                    value = whiten,
                    onValueChange = onWhitenChange,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${(whiten * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.width(36.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("Contrast"),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.width(68.dp),
                )
                Slider(
                    value = contrast,
                    onValueChange = onContrastChange,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${(contrast * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.width(36.dp),
                )
            }
        } else {
            Spacer(Modifier.height(6.dp))
            Text(
                t("Whitens grey paper shadows and sharpens text ready for printing"),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun SplashControls(
    colorArgb: Int?,
    tolerance: Float,
    invert: Boolean,
    onPickPreset: (Int) -> Unit,
    onTolerance: (Float) -> Unit,
    onInvertToggle: () -> Unit,
    onClear: () -> Unit,
) {
    val presets = listOf(
        Color(0xFFEF4444),
        Color(0xFFF97316),
        Color(0xFFEAB308),
        Color(0xFF22C55E),
        Color(0xFF3B82F6),
        Color(0xFFA855F7),
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (colorArgb != null) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(colorArgb))
                        .border(2.dp, Color.White, CircleShape),
                )
            }
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(presets) { swatch ->
                    val selected = colorArgb == swatch.toArgb()
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                                shape = CircleShape,
                            )
                            .clickable { onPickPreset(swatch.toArgb()) },
                    )
                }
            }
            if (colorArgb != null) {
                FilterChip(
                    selected = invert,
                    onClick = onInvertToggle,
                    label = { Text(t("Invert")) },
                )
                IconButton(onClick = onClear) {
                    Icon(Icons.Rounded.DeleteSweep, t("Clear"), tint = Color.White)
                }
            }
        }
        if (colorArgb != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Range"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = tolerance,
                    onValueChange = onTolerance,
                    valueRange = 0.06f..0.50f,
                    modifier = Modifier.weight(1f),
                )
                Text("${(tolerance * 200).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        } else {
            Spacer(Modifier.height(6.dp))
            Text(
                t("Tap a colour on the photo to keep it in colour while making the rest B&W"),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun ColorSamplerOverlay(
    containerSize: IntSize,
    imageRect: Rect,
    zoom: Float,
    pan: Offset,
    sampleBitmap: Bitmap,
    bannerText: String,
    onPickColor: (Int) -> Unit,
) {
    val latestZoom by rememberUpdatedState(zoom)
    val latestPan by rememberUpdatedState(pan)
    val latestBitmap by rememberUpdatedState(sampleBitmap)
    val latestOnPick by rememberUpdatedState(onPickColor)
    var fingerPos by remember { mutableStateOf<Offset?>(null) }
    var sampledArgb by remember { mutableStateOf<Int?>(null) }

    val centerX = containerSize.width / 2f
    val centerY = containerSize.height / 2f

    fun sampleAt(pos: Offset): Int? {
        val innerX = (pos.x - centerX - latestPan.x) / latestZoom + centerX
        val innerY = (pos.y - centerY - latestPan.y) / latestZoom + centerY
        if (innerX !in imageRect.left..imageRect.right || innerY !in imageRect.top..imageRect.bottom) return null
        val nx = ((innerX - imageRect.left) / imageRect.width).coerceIn(0f, 1f)
        val ny = ((innerY - imageRect.top) / imageRect.height).coerceIn(0f, 1f)
        val bmp = latestBitmap
        val px = (nx * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
        val py = (ny * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)
        return runCatching { bmp.getPixel(px, py) }.getOrNull()
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(imageRect, containerSize) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fingerPos = down.position
                        sampledArgb = sampleAt(down.position)
                        var lastArgb = sampledArgb
                        do {
                            val event = awaitPointerEvent()
                            val p = event.changes.firstOrNull { it.pressed }
                            if (p != null) {
                                fingerPos = p.position
                                val c = sampleAt(p.position)
                                if (c != null) {
                                    sampledArgb = c
                                    lastArgb = c
                                }
                                if (p.positionChanged()) p.consume()
                            }
                        } while (event.changes.any { it.pressed })
                        fingerPos = null
                        sampledArgb = null
                        lastArgb?.let { latestOnPick(it) }
                    }
                },
        ) {
            val pos = fingerPos
            val argb = sampledArgb
            if (pos != null && argb != null) {
                val loupeCenter = Offset(pos.x, (pos.y - 68.dp.toPx()).coerceAtLeast(36.dp.toPx()))
                val r = 24.dp.toPx()
                drawCircle(Color(argb), radius = r, center = loupeCenter)
                drawCircle(Color.Black.copy(alpha = 0.6f), radius = r + 2.dp.toPx(), center = loupeCenter, style = Stroke(3.dp.toPx()))
                drawCircle(Color.White, radius = r, center = loupeCenter, style = Stroke(2.5.dp.toPx()))
                // Small crosshair at actual touch point
                val ch = 8.dp.toPx()
                drawLine(Color.White, Offset(pos.x - ch, pos.y), Offset(pos.x + ch, pos.y), 2.dp.toPx())
                drawLine(Color.White, Offset(pos.x, pos.y - ch), Offset(pos.x, pos.y + ch), 2.dp.toPx())
            }
        }

        Surface(
            color = Color.Black.copy(alpha = 0.68f),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
        ) {
            Text(
                bannerText,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun CropOverlay(
    imageRect: Rect,
    state: PhotoEditState,
    onChange: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
) {
    var activeHandle by remember { mutableStateOf(DragHandle.NONE) }
    var curLeft by remember { mutableFloatStateOf(state.cropLeft) }
    var curTop by remember { mutableFloatStateOf(state.cropTop) }
    var curRight by remember { mutableFloatStateOf(state.cropRight) }
    var curBottom by remember { mutableFloatStateOf(state.cropBottom) }
    LaunchedEffect(state.cropLeft, state.cropTop, state.cropRight, state.cropBottom) {
        if (activeHandle == DragHandle.NONE) {
            curLeft = state.cropLeft
            curTop = state.cropTop
            curRight = state.cropRight
            curBottom = state.cropBottom
        }
    }
    val activeColor = MaterialTheme.colorScheme.primary

    Canvas(
        Modifier
            .fillMaxSize()
            .systemGestureExclusion()
            .pointerInput(imageRect) {
                val minSpan = 0.12f
                val cornerHit = 44.dp.toPx()
                val edgeHit = 42.dp.toPx()
                detectDragGestures(
                    onDragStart = { start ->
                        val l = imageRect.left + curLeft * imageRect.width
                        val t = imageRect.top + curTop * imageRect.height
                        val r = imageRect.left + curRight * imageRect.width
                        val b = imageRect.top + curBottom * imageRect.height

                        val corners = listOf(
                            DragHandle.TOP_LEFT to hypot(start.x - l, start.y - t),
                            DragHandle.TOP_RIGHT to hypot(start.x - r, start.y - t),
                            DragHandle.BOTTOM_LEFT to hypot(start.x - l, start.y - b),
                            DragHandle.BOTTOM_RIGHT to hypot(start.x - r, start.y - b),
                        )
                        val bestCorner = corners.minBy { it.second }
                        if (bestCorner.second <= cornerHit) {
                            activeHandle = bestCorner.first
                            return@detectDragGestures
                        }

                        val edges = buildList {
                            if (start.y in (t - edgeHit)..(b + edgeHit)) {
                                add(DragHandle.LEFT to abs(start.x - l))
                                add(DragHandle.RIGHT to abs(start.x - r))
                            }
                            if (start.x in (l - edgeHit)..(r + edgeHit)) {
                                add(DragHandle.TOP to abs(start.y - t))
                                add(DragHandle.BOTTOM to abs(start.y - b))
                            }
                        }
                        val bestEdge = edges.minByOrNull { it.second }
                        if (bestEdge != null && bestEdge.second <= edgeHit) {
                            activeHandle = bestEdge.first
                            return@detectDragGestures
                        }

                        activeHandle = if (start.x in l..r && start.y in t..b) DragHandle.MOVE else DragHandle.NONE
                    },
                    onDragEnd = { activeHandle = DragHandle.NONE },
                    onDragCancel = { activeHandle = DragHandle.NONE },
                    onDrag = { change, dragAmount ->
                        if (activeHandle == DragHandle.NONE) return@detectDragGestures
                        change.consume()
                        val dx = dragAmount.x / imageRect.width
                        val dy = dragAmount.y / imageRect.height
                        when (activeHandle) {
                            DragHandle.TOP_LEFT -> {
                                curLeft = (curLeft + dx).coerceIn(0f, curRight - minSpan)
                                curTop = (curTop + dy).coerceIn(0f, curBottom - minSpan)
                            }
                            DragHandle.TOP_RIGHT -> {
                                curRight = (curRight + dx).coerceIn(curLeft + minSpan, 1f)
                                curTop = (curTop + dy).coerceIn(0f, curBottom - minSpan)
                            }
                            DragHandle.BOTTOM_LEFT -> {
                                curLeft = (curLeft + dx).coerceIn(0f, curRight - minSpan)
                                curBottom = (curBottom + dy).coerceIn(curTop + minSpan, 1f)
                            }
                            DragHandle.BOTTOM_RIGHT -> {
                                curRight = (curRight + dx).coerceIn(curLeft + minSpan, 1f)
                                curBottom = (curBottom + dy).coerceIn(curTop + minSpan, 1f)
                            }
                            DragHandle.LEFT -> curLeft = (curLeft + dx).coerceIn(0f, curRight - minSpan)
                            DragHandle.RIGHT -> curRight = (curRight + dx).coerceIn(curLeft + minSpan, 1f)
                            DragHandle.TOP -> curTop = (curTop + dy).coerceIn(0f, curBottom - minSpan)
                            DragHandle.BOTTOM -> curBottom = (curBottom + dy).coerceIn(curTop + minSpan, 1f)
                            DragHandle.MOVE -> {
                                val w = curRight - curLeft
                                val h = curBottom - curTop
                                val nl = (curLeft + dx).coerceIn(0f, 1f - w)
                                val nt = (curTop + dy).coerceIn(0f, 1f - h)
                                curLeft = nl; curTop = nt; curRight = nl + w; curBottom = nt + h
                            }
                            DragHandle.NONE -> Unit
                        }
                        onChange(curLeft, curTop, curRight, curBottom)
                    },
                )
            },
    ) {
        val l = imageRect.left + curLeft * imageRect.width
        val t = imageRect.top + curTop * imageRect.height
        val r = imageRect.left + curRight * imageRect.width
        val b = imageRect.top + curBottom * imageRect.height
        val midX = (l + r) / 2f
        val midY = (t + b) / 2f

        val scrim = Color.Black.copy(alpha = 0.55f)
        drawRect(scrim, Offset(imageRect.left, imageRect.top), Size(imageRect.width, (t - imageRect.top).coerceAtLeast(0f)))
        drawRect(scrim, Offset(imageRect.left, b), Size(imageRect.width, (imageRect.bottom - b).coerceAtLeast(0f)))
        drawRect(scrim, Offset(imageRect.left, t), Size((l - imageRect.left).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))
        drawRect(scrim, Offset(r, t), Size((imageRect.right - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 1.8.dp.toPx()))
        val thirdW = (r - l) / 3f
        val thirdH = (b - t) / 3f
        val guide = Color.White.copy(alpha = 0.35f)
        for (i in 1..2) {
            drawLine(guide, Offset(l + thirdW * i, t), Offset(l + thirdW * i, b), strokeWidth = 1.dp.toPx())
            drawLine(guide, Offset(l, t + thirdH * i), Offset(r, t + thirdH * i), strokeWidth = 1.dp.toPx())
        }

        val handleLen = 22.dp.toPx()
        val sideLen = 24.dp.toPx()
        val stroke = 4.5.dp.toPx()
        fun colorFor(h: DragHandle) = if (activeHandle == h) activeColor else Color.White

        val tlColor = colorFor(DragHandle.TOP_LEFT)
        drawLine(tlColor, Offset(l, t), Offset(l + handleLen, t), stroke)
        drawLine(tlColor, Offset(l, t), Offset(l, t + handleLen), stroke)

        val trColor = colorFor(DragHandle.TOP_RIGHT)
        drawLine(trColor, Offset(r, t), Offset(r - handleLen, t), stroke)
        drawLine(trColor, Offset(r, t), Offset(r, t + handleLen), stroke)

        val blColor = colorFor(DragHandle.BOTTOM_LEFT)
        drawLine(blColor, Offset(l, b), Offset(l + handleLen, b), stroke)
        drawLine(blColor, Offset(l, b), Offset(l, b - handleLen), stroke)

        val brColor = colorFor(DragHandle.BOTTOM_RIGHT)
        drawLine(brColor, Offset(r, b), Offset(r - handleLen, b), stroke)
        drawLine(brColor, Offset(r, b), Offset(r, b - handleLen), stroke)

        drawLine(colorFor(DragHandle.TOP), Offset(midX - sideLen / 2f, t), Offset(midX + sideLen / 2f, t), stroke)
        drawLine(colorFor(DragHandle.BOTTOM), Offset(midX - sideLen / 2f, b), Offset(midX + sideLen / 2f, b), stroke)
        drawLine(colorFor(DragHandle.LEFT), Offset(l, midY - sideLen / 2f), Offset(l, midY + sideLen / 2f), stroke)
        drawLine(colorFor(DragHandle.RIGHT), Offset(r, midY - sideLen / 2f), Offset(r, midY + sideLen / 2f), stroke)
    }
}

private fun fitRect(container: IntSize, imgW: Int, imgH: Int, insetPx: Float = 0f): Rect {
    val availW = (container.width - insetPx * 2f).coerceAtLeast(1f)
    val availH = (container.height - insetPx * 2f).coerceAtLeast(1f)
    if (container.width <= 0 || container.height <= 0 || imgW <= 0 || imgH <= 0) return Rect.Zero
    val scale = minOf(availW / imgW, availH / imgH)
    val w = imgW * scale
    val h = imgH * scale
    val left = (container.width - w) / 2f
    val top = (container.height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

@Composable
private fun CheckerboardBackdrop(imageRect: Rect) {
    val density = LocalDensity.current
    val cellPx = with(density) { 10.dp.toPx().roundToInt().coerceAtLeast(2) }
    val checkerBrush = remember(cellPx) {
        val tileSize = cellPx * 2
        val tile = Bitmap.createBitmap(tileSize, tileSize, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(tile)
        val lightPaint = android.graphics.Paint().apply { color = 0xFF3A3D44.toInt() }
        val darkPaint = android.graphics.Paint().apply { color = 0xFF25282E.toInt() }
        val f = cellPx.toFloat()
        val f2 = tileSize.toFloat()
        c.drawRect(0f, 0f, f, f, lightPaint)
        c.drawRect(f, f, f2, f2, lightPaint)
        c.drawRect(f, 0f, f2, f, darkPaint)
        c.drawRect(0f, f, f, f2, darkPaint)
        ShaderBrush(BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT))
    }
    Canvas(Modifier.fillMaxSize()) {
        translate(left = imageRect.left, top = imageRect.top) {
            drawRect(
                brush = checkerBrush,
                topLeft = Offset.Zero,
                size = Size(imageRect.width, imageRect.height),
            )
        }
    }
}

@Composable
private fun CutoutOverlay(
    containerSize: IntSize,
    imageRect: Rect,
    baseBitmap: Bitmap,
    zoom: Float,
    pan: Offset,
    polygonMode: Boolean,
    onZoomPanChange: (Float, Offset) -> Unit,
    savedCutout: CutoutSelection?,
    activePoints: MutableList<NormPoint>,
    loupePoint: NormPoint?,
    onLoupeChange: (NormPoint?) -> Unit,
    onCompletePath: (List<NormPoint>) -> Unit,
    onStartNudge: () -> Unit,
    onUpdatePoints: (List<NormPoint>) -> Unit,
) {
    val latestZoom by rememberUpdatedState(zoom)
    val latestPan by rememberUpdatedState(pan)
    val latestPolygonMode by rememberUpdatedState(polygonMode)
    val latestCutout by rememberUpdatedState(savedCutout)
    val latestOnZoomPan by rememberUpdatedState(onZoomPanChange)
    val latestOnComplete by rememberUpdatedState(onCompletePath)
    val latestOnStartNudge by rememberUpdatedState(onStartNudge)
    val latestOnUpdate by rememberUpdatedState(onUpdatePoints)
    val latestOnLoupe by rememberUpdatedState(onLoupeChange)

    var nudgeFingerPos by remember { mutableStateOf<Offset?>(null) }

    val centerX = containerSize.width / 2f
    val centerY = containerSize.height / 2f

    fun screenToInner(pos: Offset, z: Float = latestZoom, p: Offset = latestPan): Offset = Offset(
        x = (pos.x - centerX - p.x) / z + centerX,
        y = (pos.y - centerY - p.y) / z + centerY,
    )

    fun innerToScreen(inner: Offset, z: Float = zoom, p: Offset = pan): Offset = Offset(
        x = (inner.x - centerX) * z + centerX + p.x,
        y = (inner.y - centerY) * z + centerY + p.y,
    )

    fun screenToNorm(pos: Offset): NormPoint {
        val inner = screenToInner(pos)
        return NormPoint(
            x = ((inner.x - imageRect.left) / imageRect.width).coerceIn(0f, 1f),
            y = ((inner.y - imageRect.top) / imageRect.height).coerceIn(0f, 1f),
        )
    }

    fun normToScreen(pt: NormPoint): Offset = innerToScreen(
        Offset(
            x = imageRect.left + pt.x * imageRect.width,
            y = imageRect.top + pt.y * imageRect.height,
        )
    )

    fun clampPan(raw: Offset, z: Float): Offset {
        if (z <= 1.01f) return Offset.Zero
        val maxX = (containerSize.width * (z - 1f)) / 2f + imageRect.width * 0.25f
        val maxY = (containerSize.height * (z - 1f)) / 2f + imageRect.height * 0.25f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    val accentColor = MaterialTheme.colorScheme.primary
    val nudgeRadiusPx = 42.dp

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(imageRect, containerSize) {
                    val nudgeRadius = nudgeRadiusPx.toPx()
                    val closeTapRadius = 28.dp.toPx()
                    val tapSlop = 12.dp.toPx()
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        var movedPastSlop = false
                        var multiTouchUsed = false
                        var tracing = false
                        var nudging = false
                        var prevNudgeNorm: NormPoint? = null

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                // 2-finger pinch-to-zoom & pan
                                if (tracing && !latestPolygonMode) {
                                    tracing = false
                                    activePoints.clear()
                                }
                                nudging = false
                                nudgeFingerPos = null
                                latestOnLoupe(null)
                                multiTouchUsed = true

                                val zChange = event.calculateZoom()
                                val pChange = event.calculatePan()
                                if (zChange.isFinite() && pChange.x.isFinite() && pChange.y.isFinite()) {
                                    val newZ = (latestZoom * zChange).coerceIn(1f, 5f)
                                    val newP = if (newZ > 1.01f) clampPan(latestPan + pChange, newZ) else Offset.Zero
                                    if (newZ.isFinite() && newP.x.isFinite() && newP.y.isFinite()) {
                                        latestOnZoomPan(newZ, newP)
                                    }
                                }
                                pressed.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pressed.size == 1 && !multiTouchUsed) {
                                val pos = pressed[0].position
                                if (hypot(pos.x - downPos.x, pos.y - downPos.y) > tapSlop) movedPastSlop = true
                                val existing = latestCutout
                                if (existing == null || existing.points.size < 3) {
                                    if (latestPolygonMode) {
                                        // Polygon mode: tap adds vertices on release (handled below)
                                        if (pressed[0].positionChanged()) pressed[0].consume()
                                    } else {
                                        // Freehand trace mode
                                        val p = screenToNorm(pos)
                                        if (!tracing) {
                                            val inner = screenToInner(pos)
                                            if (inner.x in imageRect.left..imageRect.right && inner.y in imageRect.top..imageRect.bottom) {
                                                tracing = true
                                                activePoints.clear()
                                                activePoints.add(p)
                                                latestOnLoupe(p)
                                            }
                                        } else {
                                            latestOnLoupe(p)
                                            val last = activePoints.lastOrNull()
                                            val minStep = (0.005f / latestZoom).coerceAtLeast(0.0015f)
                                            if (last == null || hypot(p.x - last.x, p.y - last.y) > minStep) {
                                                activePoints.add(p)
                                            }
                                        }
                                        if (pressed[0].positionChanged()) pressed[0].consume()
                                    }
                                } else {
                                    // Refine / Nudge mode: push nearby outline vertices in or out
                                    val curNorm = screenToNorm(pos)
                                    nudgeFingerPos = pos
                                    latestOnLoupe(curNorm)
                                    if (!nudging) {
                                        nudging = true
                                        prevNudgeNorm = curNorm
                                        latestOnStartNudge()
                                    } else {
                                        val prev = prevNudgeNorm ?: curNorm
                                        val dx = curNorm.x - prev.x
                                        val dy = curNorm.y - prev.y
                                        if (hypot(dx, dy) > 0.0008f) {
                                            val rNorm = (nudgeRadius / (minOf(imageRect.width, imageRect.height) * latestZoom))
                                                .coerceIn(0.025f, 0.22f)
                                            var movedAny = false
                                            val updated = existing.points.map { pt ->
                                                val d = hypot(pt.x - prev.x, pt.y - prev.y)
                                                if (d < rNorm) {
                                                    movedAny = true
                                                    val t = 1f - d / rNorm
                                                    val w = t * t * (3f - 2f * t)
                                                    NormPoint(
                                                        x = (pt.x + dx * w).coerceIn(0f, 1f),
                                                        y = (pt.y + dy * w).coerceIn(0f, 1f),
                                                    )
                                                } else pt
                                            }
                                            if (movedAny) latestOnUpdate(updated)
                                            prevNudgeNorm = curNorm
                                        }
                                    }
                                    if (pressed[0].positionChanged()) pressed[0].consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        nudgeFingerPos = null
                        latestOnLoupe(null)
                        val existing = latestCutout
                        if (!multiTouchUsed && latestPolygonMode && (existing == null || existing.points.size < 3) && !movedPastSlop) {
                            val inner = screenToInner(downPos)
                            if (inner.x in imageRect.left..imageRect.right && inner.y in imageRect.top..imageRect.bottom) {
                                // Tap near first point closes the polygon if we already have >= 3 points
                                val firstPt = activePoints.firstOrNull()
                                if (firstPt != null && activePoints.size >= 3) {
                                    val firstScreen = innerToScreen(
                                        Offset(imageRect.left + firstPt.x * imageRect.width, imageRect.top + firstPt.y * imageRect.height),
                                        latestZoom,
                                        latestPan,
                                    )
                                    if (hypot(downPos.x - firstScreen.x, downPos.y - firstScreen.y) <= closeTapRadius) {
                                        latestOnComplete(activePoints.toList())
                                        activePoints.clear()
                                    } else {
                                        activePoints.add(screenToNorm(downPos))
                                    }
                                } else {
                                    activePoints.add(screenToNorm(downPos))
                                }
                            }
                        } else if (tracing && activePoints.size >= 3) {
                            latestOnComplete(activePoints.toList())
                            activePoints.clear()
                        } else if (!latestPolygonMode) {
                            activePoints.clear()
                        }
                    }
                },
        ) {
            val pts = if (activePoints.isNotEmpty()) activePoints.toList() else savedCutout?.points.orEmpty()
            if (pts.size == 1 && activePoints.isNotEmpty()) {
                val p0 = normToScreen(pts[0])
                drawCircle(Color.Black, radius = 7.dp.toPx(), center = p0)
                drawCircle(accentColor, radius = 5.dp.toPx(), center = p0)
            } else if (pts.size >= 2) {
                val path = Path().apply {
                    val p0 = normToScreen(pts[0])
                    moveTo(p0.x, p0.y)
                    for (i in 1 until pts.size) {
                        val p = normToScreen(pts[i])
                        lineTo(p.x, p.y)
                    }
                    if (activePoints.isEmpty()) close()
                }
                if (activePoints.isNotEmpty()) {
                    // Bold high-contrast line while actively tracing or placing polygon points
                    drawPath(
                        path = path,
                        color = Color.Black.copy(alpha = 0.75f),
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = if (polygonMode) null else PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                        ),
                    )
                    if (polygonMode) {
                        pts.forEachIndexed { idx, pt ->
                            val sp = normToScreen(pt)
                            val isStart = idx == 0
                            drawCircle(Color.Black, radius = (if (isStart) 8.dp else 5.5.dp).toPx(), center = sp)
                            drawCircle(
                                if (isStart) accentColor else Color.White,
                                radius = (if (isStart) 5.5.dp else 3.5.dp).toPx(),
                                center = sp,
                            )
                        }
                    } else {
                        val p0 = normToScreen(pts[0])
                        drawCircle(Color.Black, radius = 7.dp.toPx(), center = p0)
                        drawCircle(accentColor, radius = 5.dp.toPx(), center = p0)
                    }
                } else {
                    // Thin subtle outline once closed so Soft Edge feathering stays clearly visible
                    drawPath(
                        path = path,
                        color = accentColor.copy(alpha = 0.85f),
                        style = Stroke(
                            width = 1.4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                        ),
                    )
                }
            }

            // Show tight bounding box when "Trim margins" is active so the user sees what gets cropped
            if (activePoints.isEmpty() && savedCutout != null && savedCutout.keepInside && savedCutout.trimToBounds && savedCutout.points.size >= 3) {
                var minX = 1f; var minY = 1f; var maxX = 0f; var maxY = 0f
                for (p in savedCutout.points) {
                    if (p.x < minX) minX = p.x
                    if (p.y < minY) minY = p.y
                    if (p.x > maxX) maxX = p.x
                    if (p.y > maxY) maxY = p.y
                }
                val tl = normToScreen(NormPoint(minX, minY))
                val br = normToScreen(NormPoint(maxX, maxY))
                drawRect(
                    color = Color(0xFFFBBF24).copy(alpha = 0.85f),
                    topLeft = tl,
                    size = Size((br.x - tl.x).coerceAtLeast(1f), (br.y - tl.y).coerceAtLeast(1f)),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    ),
                )
            }

            // Nudge brush ring while refining the outline
            nudgeFingerPos?.let { fp ->
                val r = nudgeRadiusPx.toPx()
                drawCircle(accentColor.copy(alpha = 0.16f), radius = r, center = fp)
                drawCircle(Color.White.copy(alpha = 0.85f), radius = r, center = fp, style = Stroke(1.6.dp.toPx()))
            }
        }

        // Floating corner magnifier loupe so your fingertip never hides the edge you're tracing/nudging
        if (loupePoint != null) {
            val alignEnd = loupePoint.x < 0.38f && loupePoint.y < 0.38f
            Box(
                Modifier
                    .align(if (alignEnd) Alignment.TopEnd else Alignment.TopStart)
                    .padding(8.dp)
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .border(2.5.dp, Color.White, CircleShape),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val bw = baseBitmap.width
                    val bh = baseBitmap.height
                    val cx = (loupePoint.x * bw).roundToInt()
                    val cy = (loupePoint.y * bh).roundToInt()
                    val halfSpan = (minOf(bw, bh) * (0.09f / zoom.coerceAtLeast(1f))).roundToInt().coerceAtLeast(16)
                    val srcRect = AndroidRect(
                        (cx - halfSpan).coerceIn(0, (bw - 2).coerceAtLeast(0)),
                        (cy - halfSpan).coerceIn(0, (bh - 2).coerceAtLeast(0)),
                        (cx + halfSpan).coerceIn(1, bw),
                        (cy + halfSpan).coerceIn(1, bh),
                    )
                    val dstRect = AndroidRect(0, 0, size.width.roundToInt(), size.height.roundToInt())
                    drawContext.canvas.nativeCanvas.drawBitmap(baseBitmap, srcRect, dstRect, null)
                    val midX = size.width / 2f
                    val midY = size.height / 2f
                    drawLine(Color.Black.copy(alpha = 0.7f), Offset(midX - 14f, midY), Offset(midX + 14f, midY), 3f)
                    drawLine(Color.Black.copy(alpha = 0.7f), Offset(midX, midY - 14f), Offset(midX, midY + 14f), 3f)
                    drawLine(Color.White, Offset(midX - 12f, midY), Offset(midX + 12f, midY), 1.5f)
                    drawLine(Color.White, Offset(midX, midY - 12f), Offset(midX, midY + 12f), 1.5f)
                }
            }
        }
    }
}

@Composable
private fun CutoutControls(
    cutout: CutoutSelection?,
    polygonMode: Boolean,
    pendingPointsCount: Int,
    onPolygonModeChange: (Boolean) -> Unit,
    onUndoPolygonPoint: () -> Unit,
    onClosePolygon: () -> Unit,
    zoom: Float,
    onResetZoom: () -> Unit,
    onModeChange: (CutoutMode) -> Unit,
    onFeather: (Float) -> Unit,
    onBlurStrength: (Float) -> Unit,
    onTrimToggle: () -> Unit,
    onClear: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        if (cutout == null) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    FilterChip(
                        selected = !polygonMode,
                        onClick = { onPolygonModeChange(false) },
                        label = { Text(t("Freehand")) },
                    )
                }
                item {
                    FilterChip(
                        selected = polygonMode,
                        onClick = { onPolygonModeChange(true) },
                        label = { Text(t("Straight lines")) },
                    )
                }
                if (polygonMode && pendingPointsCount > 0) {
                    item {
                        TextButton(onClick = onUndoPolygonPoint) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(t("Undo point"))
                        }
                    }
                }
                if (polygonMode && pendingPointsCount >= 3) {
                    item {
                        FilledTonalButton(onClick = onClosePolygon) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(t("Close shape"))
                        }
                    }
                }
                if (zoom > 1.05f) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = onResetZoom,
                            label = { Text("1×") },
                        )
                    }
                }
            }
            Text(
                t(
                    if (polygonMode) "Tap corners to draw straight lines • Tap the start dot or Close shape to finish"
                    else "Pinch with 2 fingers to zoom & pan • Drag 1 finger to trace outline"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(CutoutMode.entries) { m ->
                    FilterChip(
                        selected = cutout.mode == m,
                        onClick = { onModeChange(m) },
                        label = { Text(t(m.label)) },
                    )
                }
                if (cutout.mode == CutoutMode.KEEP_INSIDE) {
                    item {
                        FilterChip(
                            selected = cutout.trimToBounds,
                            onClick = onTrimToggle,
                            label = { Text(t("Trim margins")) },
                        )
                    }
                }
                if (zoom > 1.05f) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = onResetZoom,
                            label = { Text("1× (${String.format("%.1f", zoom)}×)") },
                        )
                    }
                }
                item {
                    TextButton(onClick = onClear) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(t("Redraw"))
                    }
                }
            }
            if (cutout.mode == CutoutMode.BLUR_BACKGROUND) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Blur"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f), modifier = Modifier.width(68.dp))
                    Slider(
                        value = cutout.blurStrength,
                        onValueChange = onBlurStrength,
                        valueRange = 4f..32f,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${cutout.blurStrength.roundToInt()}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Soft edge"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f), modifier = Modifier.width(68.dp))
                Slider(
                    value = cutout.featherPx,
                    onValueChange = onFeather,
                    valueRange = 0f..40f,
                    modifier = Modifier.weight(1f),
                )
                Text("${cutout.featherPx.roundToInt()} px", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
            Text(
                t("Drag near edge to nudge outline in/out • 2 fingers to zoom & pan"),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
private fun OverlayControls(
    overlays: List<ImageOverlay>,
    selectedId: String?,
    onAdd: () -> Unit,
    onOpacity: (Float) -> Unit,
    onFlipH: () -> Unit,
    onRemoveSelected: () -> Unit,
) {
    val selected = selectedId?.let { id -> overlays.firstOrNull { it.id == id } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = onAdd) {
                Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Add cutout / image"))
            }
            Spacer(Modifier.weight(1f))
            if (selected != null) {
                IconButton(onClick = onFlipH) {
                    Icon(Icons.Rounded.Flip, "Flip overlay", tint = Color.White)
                }
                IconButton(onClick = onRemoveSelected) {
                    Icon(Icons.Rounded.Delete, "Remove overlay", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (selected != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Opacity"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                Spacer(Modifier.width(10.dp))
                Slider(
                    value = selected.opacity,
                    onValueChange = onOpacity,
                    valueRange = 0.1f..1f,
                    modifier = Modifier.weight(1f),
                )
                Text("${(selected.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        } else {
            Text(
                t(
                    if (overlays.isEmpty()) "Place saved cutouts or any image onto this photo"
                    else "Tap an overlay to select • Drag to move • Pinch & twist to resize/rotate"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun OverlayPickerDialog(
    onPickFile: (File) -> Unit,
    onBrowseGallery: () -> Unit,
    onDismiss: () -> Unit,
) {
    var cutouts by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(Unit) {
        cutouts = withContext(Dispatchers.IO) { PhotoEditorEngine.listSavedCutouts() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Add cutout or image")) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (cutouts.isNotEmpty()) {
                    Text(
                        t("Saved cutouts"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    ) {
                        gridItems(cutouts, key = { it.absolutePath }) { file ->
                            Box(
                                Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF2B2E35))
                                    .clickable { onPickFile(file) },
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncImage(
                                    model = file,
                                    contentDescription = file.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                } else {
                    Text(
                        "No saved cutouts yet — create one with the Cutout tool, or pick any image from your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                FilledTonalButton(
                    onClick = onBrowseGallery,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Browse all images…"))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(t("Cancel")) }
        },
    )
}

@Composable
private fun DrawZoomGestureOverlay(
    containerSize: IntSize,
    imageRect: Rect,
    zoom: Float,
    pan: Offset,
    onZoomPanChange: (Float, Offset) -> Unit,
    activeStrokePoints: MutableList<NormPoint>,
    activeBrushMode: BrushMode,
    activeBlurShape: BlurShape,
    activeBrushColor: Color,
    activeBrushSize: Float,
    eraserSoftEdge: Boolean,
    cloneSource: NormPoint?,
    pickingCloneSource: Boolean,
    onSetCloneSource: (NormPoint) -> Unit,
    onAddStroke: (DrawStroke) -> Unit,
) {
    val latestZoom by rememberUpdatedState(zoom)
    val latestPan by rememberUpdatedState(pan)
    val latestOnZoomPan by rememberUpdatedState(onZoomPanChange)
    val latestMode by rememberUpdatedState(activeBrushMode)
    val latestBlurShape by rememberUpdatedState(activeBlurShape)
    val latestColor by rememberUpdatedState(activeBrushColor)
    val latestSize by rememberUpdatedState(activeBrushSize)
    val latestSoftEdge by rememberUpdatedState(eraserSoftEdge)
    val latestCloneSource by rememberUpdatedState(cloneSource)
    val latestPickingClone by rememberUpdatedState(pickingCloneSource)
    val latestOnSetCloneSource by rememberUpdatedState(onSetCloneSource)
    val latestOnAddStroke by rememberUpdatedState(onAddStroke)
    var activeCloneOffset by remember { mutableStateOf<NormPoint?>(null) }

    val centerX = containerSize.width / 2f
    val centerY = containerSize.height / 2f

    fun screenToInner(pos: Offset): Offset = Offset(
        x = (pos.x - centerX - latestPan.x) / latestZoom + centerX,
        y = (pos.y - centerY - latestPan.y) / latestZoom + centerY,
    )

    fun normToScreen(pt: NormPoint): Offset {
        val innerX = imageRect.left + pt.x * imageRect.width
        val innerY = imageRect.top + pt.y * imageRect.height
        return Offset(
            x = (innerX - centerX) * zoom + centerX + pan.x,
            y = (innerY - centerY) * zoom + centerY + pan.y,
        )
    }

    fun screenToNorm(pos: Offset): NormPoint {
        val inner = screenToInner(pos)
        return NormPoint(
            x = ((inner.x - imageRect.left) / imageRect.width).coerceIn(0f, 1f),
            y = ((inner.y - imageRect.top) / imageRect.height).coerceIn(0f, 1f),
        )
    }

    fun clampPan(raw: Offset, z: Float): Offset {
        if (z <= 1.01f) return Offset.Zero
        val maxX = (containerSize.width * (z - 1f)) / 2f + imageRect.width * 0.25f
        val maxY = (containerSize.height * (z - 1f)) / 2f + imageRect.height * 0.25f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    val accentColor = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(imageRect, containerSize) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var multiTouchUsed = false
                    var drawing = false
                    var cloneStrokeOff: NormPoint? = null
                    val settingClone = latestMode == BrushMode.CLONE && (latestPickingClone || latestCloneSource == null)
                    if (settingClone) {
                        val inner = screenToInner(down.position)
                        if (inner.x in imageRect.left..imageRect.right && inner.y in imageRect.top..imageRect.bottom) {
                            latestOnSetCloneSource(screenToNorm(down.position))
                        }
                    }
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            if (drawing) {
                                drawing = false
                                activeStrokePoints.clear()
                                activeCloneOffset = null
                            }
                            multiTouchUsed = true
                            val zChange = event.calculateZoom()
                            val pChange = event.calculatePan()
                            if (zChange.isFinite() && pChange.x.isFinite() && pChange.y.isFinite()) {
                                val newZ = (latestZoom * zChange).coerceIn(1f, 5f)
                                val newP = if (newZ > 1.01f) clampPan(latestPan + pChange, newZ) else Offset.Zero
                                if (newZ.isFinite() && newP.x.isFinite() && newP.y.isFinite()) {
                                    latestOnZoomPan(newZ, newP)
                                }
                            }
                            pressed.forEach { if (it.positionChanged()) it.consume() }
                        } else if (pressed.size == 1 && !multiTouchUsed && !settingClone) {
                            val pos = pressed[0].position
                            val p = screenToNorm(pos)
                            if (!drawing) {
                                val inner = screenToInner(pos)
                                if (inner.x in imageRect.left..imageRect.right && inner.y in imageRect.top..imageRect.bottom) {
                                    drawing = true
                                    activeStrokePoints.clear()
                                    activeStrokePoints.add(p)
                                    if (latestMode == BrushMode.CLONE) {
                                        val src = latestCloneSource
                                        if (src != null) {
                                            cloneStrokeOff = NormPoint(src.x - p.x, src.y - p.y)
                                            activeCloneOffset = cloneStrokeOff
                                        }
                                    }
                                }
                            } else if (latestMode.isShape || (latestMode == BrushMode.PIXELATE && (latestBlurShape == BlurShape.RECT || latestBlurShape == BlurShape.OVAL))) {
                                // Shapes & Box/Circle blur track only [start, current] for crisp live preview
                                if (activeStrokePoints.size == 1) {
                                    activeStrokePoints.add(p)
                                } else {
                                    activeStrokePoints[activeStrokePoints.lastIndex] = p
                                }
                            } else {
                                val last = activeStrokePoints.lastOrNull()
                                val minStep = (0.004f / latestZoom).coerceAtLeast(0.0012f)
                                if (last == null || hypot(p.x - last.x, p.y - last.y) > minStep) {
                                    activeStrokePoints.add(p)
                                }
                            }
                            if (pressed[0].positionChanged()) pressed[0].consume()
                        }
                    } while (event.changes.any { it.pressed })
                    if (drawing && activeStrokePoints.isNotEmpty()) {
                        val isTwoPointBlur = latestMode == BrushMode.PIXELATE && (latestBlurShape == BlurShape.RECT || latestBlurShape == BlurShape.OVAL)
                        val isAreaBlur = latestMode == BrushMode.PIXELATE && latestBlurShape == BlurShape.AREA
                        val validStroke = when {
                            latestMode.isShape || isTwoPointBlur -> activeStrokePoints.size >= 2
                            isAreaBlur -> activeStrokePoints.size >= 3
                            else -> true
                        }
                        if (validStroke) {
                            latestOnAddStroke(
                                DrawStroke(
                                    points = activeStrokePoints.toList(),
                                    colorArgb = latestColor.toArgb(),
                                    widthFraction = latestSize,
                                    mode = latestMode,
                                    softEdge = latestMode == BrushMode.ERASER && latestSoftEdge,
                                    cloneOffsetX = cloneStrokeOff?.x ?: 0f,
                                    cloneOffsetY = cloneStrokeOff?.y ?: 0f,
                                    blurShape = if (latestMode == BrushMode.PIXELATE) latestBlurShape else BlurShape.BRUSH,
                                )
                            )
                        }
                    }
                    activeStrokePoints.clear()
                    activeCloneOffset = null
                }
            }
    ) {
        // Show Clone / Heal source crosshair (and live tracking crosshair while brushing)
        if (activeBrushMode == BrushMode.CLONE && cloneSource != null) {
            val activeEnd = activeStrokePoints.lastOrNull()
            val off = activeCloneOffset
            val displaySrc = if (activeEnd != null && off != null) {
                NormPoint((activeEnd.x + off.x).coerceIn(0f, 1f), (activeEnd.y + off.y).coerceIn(0f, 1f))
            } else {
                cloneSource
            }
            val sp = normToScreen(displaySrc)
            val r = 14.dp.toPx()
            drawCircle(Color.Black.copy(alpha = 0.65f), radius = r + 1.5.dp.toPx(), center = sp, style = Stroke(3.dp.toPx()))
            drawCircle(accentColor, radius = r, center = sp, style = Stroke(2.dp.toPx()))
            drawLine(Color.White, Offset(sp.x - r * 0.65f, sp.y), Offset(sp.x + r * 0.65f, sp.y), 2.dp.toPx())
            drawLine(Color.White, Offset(sp.x, sp.y - r * 0.65f), Offset(sp.x, sp.y + r * 0.65f), 2.dp.toPx())
        }
    }
}

@Composable
private fun DistortOverlay(
    containerSize: IntSize,
    imageRect: Rect,
    zoom: Float,
    pan: Offset,
    zoomMode: Boolean,
    onZoomPanChange: (Float, Offset) -> Unit,
    strength: Float,
    onLiveOp: (WarpOp) -> Unit,
    onFinishGesture: () -> Unit,
) {
    val latestZoom by rememberUpdatedState(zoom)
    val latestPan by rememberUpdatedState(pan)
    val latestZoomMode by rememberUpdatedState(zoomMode)
    val latestOnZoomPan by rememberUpdatedState(onZoomPanChange)
    val latestStrength by rememberUpdatedState(strength)
    val latestOnLiveOp by rememberUpdatedState(onLiveOp)
    val latestOnFinish by rememberUpdatedState(onFinishGesture)
    var fingerPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val accentColor = MaterialTheme.colorScheme.primary

    val centerX = containerSize.width / 2f
    val centerY = containerSize.height / 2f

    fun toNorm(pos: Offset): NormPoint {
        val innerX = (pos.x - centerX - latestPan.x) / latestZoom + centerX
        val innerY = (pos.y - centerY - latestPan.y) / latestZoom + centerY
        return NormPoint(
            x = ((innerX - imageRect.left) / imageRect.width).coerceIn(0f, 1f),
            y = ((innerY - imageRect.top) / imageRect.height).coerceIn(0f, 1f),
        )
    }

    fun clampPan(raw: Offset, z: Float): Offset {
        if (z <= 1.01f) return Offset.Zero
        val maxX = (containerSize.width * (z - 1f)) / 2f + imageRect.width * 0.25f
        val maxY = (containerSize.height * (z - 1f)) / 2f + imageRect.height * 0.25f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(imageRect, containerSize) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var prevSpan = 0f
                    var prevSingle: NormPoint? = null
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (latestZoomMode) {
                            fingerPoints = emptyList()
                            val zChange = event.calculateZoom()
                            val pChange = event.calculatePan()
                            if (zChange.isFinite() && pChange.x.isFinite() && pChange.y.isFinite()) {
                                val newZ = (latestZoom * zChange).coerceIn(1f, 5f)
                                val newP = if (newZ > 1.01f) clampPan(latestPan + pChange, newZ) else Offset.Zero
                                if (newZ.isFinite() && newP.x.isFinite() && newP.y.isFinite()) {
                                    latestOnZoomPan(newZ, newP)
                                }
                            }
                            pressed.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }
                        fingerPoints = pressed.map { it.position }
                        if (pressed.size >= 2) {
                            prevSingle = null
                            val p0 = toNorm(pressed[0].position)
                            val p1 = toNorm(pressed[1].position)
                            val dx = p1.x - p0.x
                            val dy = p1.y - p0.y
                            val span = hypot(dx, dy)
                            if (prevSpan > 0.01f && span > 0.01f) {
                                val deltaRatio = ((span - prevSpan) / prevSpan.coerceAtLeast(0.06f))
                                    .coerceIn(-0.35f, 0.35f)
                                if (abs(deltaRatio) > 0.004f) {
                                    val ax = dx / span
                                    val ay = dy / span
                                    latestOnLiveOp(
                                        WarpOp.PinchStretch(
                                            cx = (p0.x + p1.x) / 2f,
                                            cy = (p0.y + p1.y) / 2f,
                                            radius = (span * 0.95f).coerceIn(0.08f, 0.55f),
                                            ax = ax,
                                            ay = ay,
                                            amount = deltaRatio * latestStrength * 1.35f,
                                        )
                                    )
                                }
                            }
                            prevSpan = span
                            pressed.forEach { if (it.positionChanged()) it.consume() }
                        } else if (pressed.size == 1) {
                            prevSpan = 0f
                            val p = toNorm(pressed[0].position)
                            val prev = prevSingle
                            if (prev != null) {
                                val dx = p.x - prev.x
                                val dy = p.y - prev.y
                                if (hypot(dx, dy) > 0.002f) {
                                    latestOnLiveOp(
                                        WarpOp.Push(
                                            x = prev.x,
                                            y = prev.y,
                                            dx = dx * latestStrength * 0.9f,
                                            dy = dy * latestStrength * 0.9f,
                                            radius = (0.17f / latestZoom).coerceIn(0.05f, 0.22f),
                                        )
                                    )
                                    prevSingle = p
                                }
                            } else {
                                prevSingle = p
                            }
                            if (pressed[0].positionChanged()) pressed[0].consume()
                        } else {
                            prevSpan = 0f
                            prevSingle = null
                        }
                    } while (event.changes.any { it.pressed })
                    fingerPoints = emptyList()
                    if (!latestZoomMode) latestOnFinish()
                }
            },
    ) {
        if (fingerPoints.size >= 2) {
            val a = fingerPoints[0]
            val b = fingerPoints[1]
            drawLine(
                color = accentColor.copy(alpha = 0.8f),
                start = a,
                end = b,
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
            )
            drawCircle(accentColor.copy(alpha = 0.35f), radius = 22.dp.toPx(), center = a)
            drawCircle(Color.White, radius = 22.dp.toPx(), center = a, style = Stroke(2.dp.toPx()))
            drawCircle(accentColor.copy(alpha = 0.35f), radius = 22.dp.toPx(), center = b)
            drawCircle(Color.White, radius = 22.dp.toPx(), center = b, style = Stroke(2.dp.toPx()))
        } else if (fingerPoints.size == 1) {
            val p = fingerPoints[0]
            drawCircle(Color.White.copy(alpha = 0.65f), radius = 28.dp.toPx(), center = p, style = Stroke(1.8.dp.toPx()))
        }
    }
}

@Composable
private fun DistortControls(
    strength: Float,
    onStrength: (Float) -> Unit,
    zoomMode: Boolean,
    onZoomModeToggle: (Boolean) -> Unit,
    zoom: Float,
    onResetZoom: () -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onReset: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !zoomMode,
                onClick = { onZoomModeToggle(false) },
                label = { Text(t("Warp")) },
            )
            FilterChip(
                selected = zoomMode,
                onClick = { onZoomModeToggle(true) },
                label = { Text(t("Zoom / Pan")) },
            )
            if (zoom > 1.05f) {
                FilterChip(
                    selected = false,
                    onClick = onResetZoom,
                    label = { Text("1×") },
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo, "Undo warp",
                    tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
            IconButton(onClick = onReset, enabled = canUndo) {
                Icon(
                    Icons.Rounded.DeleteSweep, "Reset warp",
                    tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Strength"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
            Spacer(Modifier.width(10.dp))
            Slider(
                value = strength,
                onValueChange = onStrength,
                valueRange = 0.25f..1.5f,
                modifier = Modifier.weight(1f),
            )
            Text("${(strength * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}
