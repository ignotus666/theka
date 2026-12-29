package dev.daryl.folio.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.FilePrinter
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.ListFastScrollbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(vm: MainViewModel, screen: Screen.PdfViewer, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = screen.item.file
    var pfd by remember(file.absolutePath) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var renderer by remember(file.absolutePath) { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember(file.absolutePath) { mutableIntStateOf(0) }
    var error by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    val renderMutex = remember(file.absolutePath) { Mutex() }
    val listState = rememberLazyListState()

    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampX(raw: Float, scale: Float): Float {
        if (scale <= 1f || viewportSize.width <= 0) return 0f
        val max = (viewportSize.width * (scale - 1f)) / 2f
        return raw.coerceIn(-max, max)
    }

    fun clampY(raw: Float, scale: Float): Float {
        if (scale <= 1f || viewportSize.height <= 0) return 0f
        val max = (viewportSize.height * (scale - 1f)) / 2f
        return raw.coerceIn(-max, max)
    }

    fun applyVerticalPan(deltaY: Float, scale: Float) {
        if (deltaY == 0f) return
        val maxY = if (scale <= 1f || viewportSize.height <= 0) 0f else (viewportSize.height * (scale - 1f)) / 2f
        val targetY = offsetY + deltaY
        val clamped = targetY.coerceIn(-maxY, maxY)
        val overflow = targetY - clamped
        offsetY = clamped
        if (overflow != 0f) {
            scope.launch { listState.scrollBy(-overflow / scale) }
        }
    }

    BackHandler { vm.back() }

    LaunchedEffect(file.absolutePath) {
        withContext(Dispatchers.IO) {
            runCatching {
                val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val r = PdfRenderer(fd)
                fd to r
            }
        }.onSuccess { (fd, r) ->
            pfd = fd
            renderer = r
            pageCount = r.pageCount
        }.onFailure { e ->
            error = e.message ?: "Couldn't open PDF (it may be password-protected)"
        }
    }

    DisposableEffect(file.absolutePath) {
        onDispose {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }

    val currentPage by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, pageCount.coerceAtLeast(1)) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                title = {
                    Column {
                        Text(screen.item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, fontWeight = FontWeight.SemiBold)
                        if (pageCount > 0) {
                            Text(
                                "Page $currentPage of $pageCount" + if (zoom > 1.05f) "  •  ${(zoom * 100).toInt()}%" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { FilePrinter.print(context, file) }) {
                        Icon(Icons.Rounded.Print, "Print")
                    }
                    IconButton(onClick = { FileIntents.share(context, listOf(file)) }) {
                        Icon(Icons.Rounded.Share, "Share")
                    }
                    IconButton(onClick = { FileIntents.open(context, file, chooser = true) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open with")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .clipToBounds()
                .onSizeChanged { viewportSize = it },
        ) {
            val r = renderer
            when {
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, error!!, "Couldn't open PDF")
                r == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = { tap ->
                                        if (zoom > 1.05f) {
                                            zoom = 1f
                                            offsetX = 0f
                                            offsetY = 0f
                                        } else {
                                            val target = 2.2f
                                            val cx = viewportSize.width / 2f
                                            val cy = viewportSize.height / 2f
                                            zoom = target
                                            offsetX = clampX((cx - tap.x) * (target - 1f), target)
                                            offsetY = clampY((cy - tap.y) * (target - 1f), target)
                                        }
                                    },
                                )
                            }
                            .pointerInput(Unit) {
                                // Initial-pass pinch-to-zoom + full 2D pan (horizontal + vertical + page scroll)
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val pressed = event.changes.count { it.pressed }
                                        if (pressed >= 2) {
                                            val z = event.calculateZoom()
                                            val pan = event.calculatePan()
                                            val newZoom = (zoom * z).coerceIn(1f, 4f)
                                            zoom = newZoom
                                            offsetX = clampX(offsetX + pan.x, newZoom)
                                            if (newZoom <= 1.01f) {
                                                offsetY = 0f
                                            } else {
                                                applyVerticalPan(pan.y, newZoom)
                                            }
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        } else if (pressed == 1 && zoom > 1.02f) {
                                            val pan = event.calculatePan()
                                            if (pan.x != 0f || pan.y != 0f) {
                                                offsetX = clampX(offsetX + pan.x, zoom)
                                                applyVerticalPan(pan.y, zoom)
                                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            },
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = offsetX
                                    translationY = offsetY
                                },
                        ) {
                            items(pageCount, key = { it }) { pageIndex ->
                                PdfPageCard(r, renderMutex, pageIndex)
                            }
                        }
                    }
                    if (zoom <= 1.05f) {
                        ListFastScrollbar(
                            state = listState,
                            itemCount = pageCount,
                            bubbleText = { idx -> "p.${idx + 1}" },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(renderer: PdfRenderer, mutex: Mutex, index: Int) {
    val pageData by produceState<Pair<Bitmap, Float>?>(null, renderer, index) {
        value = withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    renderer.openPage(index).use { page ->
                        val ratio = page.width.toFloat() / page.height.toFloat().coerceAtLeast(1f)
                        val targetW = 1440
                        val targetH = (targetW / ratio).toInt().coerceIn(1, 3000)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp to ratio
                    }
                }.getOrNull()
            }
        }
    }

    val ratio = pageData?.second ?: 0.707f
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(10.dp)),
    ) {
        val bmp = pageData?.first
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page ${index + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}
