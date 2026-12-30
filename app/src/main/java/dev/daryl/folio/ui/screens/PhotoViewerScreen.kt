package dev.daryl.folio.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.view.HapticFeedbackConstants
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.FilePrinter
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.ConfirmDeleteDialog
import dev.daryl.folio.ui.components.formatDate
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PhotoViewerScreen(
    vm: MainViewModel,
    screen: Screen.PhotoViewer,
    snackbar: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = screen.photos
    if (photos.isEmpty()) {
        vm.back()
        return
    }
    val initialPage = screen.initialIndex.coerceIn(0, photos.lastIndex)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { photos.size })
    LaunchedEffect(screen.photos, screen.initialIndex) {
        val target = screen.initialIndex.coerceIn(0, photos.lastIndex)
        if (pagerState.currentPage != target) pagerState.scrollToPage(target)
    }
    var chromeVisible by remember { mutableStateOf(true) }
    var dismissProgress by remember { mutableFloatStateOf(0f) }
    var moreMenu by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Briefly show top/bottom overlays when opening an image, then auto-hide cleanly
    LaunchedEffect(Unit) {
        delay(2000)
        if (!moreMenu && !showDetails && !confirmDelete) {
            chromeVisible = false
        }
    }

    val currentItem = photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)]
    val isVideo = currentItem.category == FileCategory.VIDEO

    BackHandler { vm.back() }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { _ ->
        val bgAlpha = (1f - dismissProgress * 0.85f).coerceIn(0f, 1f)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = bgAlpha))) {
            HorizontalPager(
                state = pagerState,
                key = { "${photos[it].path}|${photos[it].lastModified}" },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val pageItem = photos[page]
                if (pageItem.category == FileCategory.VIDEO) {
                    VideoPreviewPage(
                        item = pageItem,
                        onTap = { chromeVisible = !chromeVisible },
                        onPlay = { FileIntents.open(context, pageItem.file) },
                        onDismissProgress = { dismissProgress = it },
                        onDismissSwipe = { vm.back() },
                    )
                } else {
                    ZoomablePhoto(
                        item = pageItem,
                        onTap = { chromeVisible = !chromeVisible },
                        onDismissProgress = { dismissProgress = it },
                        onDismissSwipe = { vm.back() },
                    )
                }
            }

            // Top bar
            AnimatedVisibility(
                visible = chromeVisible && dismissProgress < 0.05f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            currentItem.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                        )
                        if (photos.size > 1) {
                            Text(
                                "${pagerState.currentPage + 1} / ${photos.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f),
                            )
                        }
                    }
                    val isFav = currentItem.file.absolutePath in vm.favorites
                    IconButton(onClick = { vm.toggleFavorite(currentItem.file) }) {
                        Icon(
                            if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isFav) "Remove from Favourites" else "Add to Favourites",
                            tint = if (isFav) Color(0xFFF43F5E) else Color.White,
                        )
                    }
                    Box {
                        IconButton(onClick = { moreMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, "More", tint = Color.White)
                        }
                        DropdownMenu(moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(t("Move")) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, null) },
                                onClick = {
                                    moreMenu = false
                                    vm.openDestinationPicker(listOf(currentItem.file), move = true)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(t("Copy")) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                onClick = {
                                    moreMenu = false
                                    vm.openDestinationPicker(listOf(currentItem.file), move = false)
                                },
                            )
                            if (!isVideo) {
                                DropdownMenuItem(
                                    text = { Text(t("Set as wallpaper")) },
                                    leadingIcon = { Icon(Icons.Rounded.Wallpaper, null) },
                                    onClick = {
                                        moreMenu = false
                                        FileIntents.setAsWallpaper(context, currentItem.file)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Google Lens / OCR")) },
                                    leadingIcon = { Icon(Icons.Rounded.DocumentScanner, null) },
                                    onClick = {
                                        moreMenu = false
                                        FileIntents.openWithLens(context, currentItem.file)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Print")) },
                                    leadingIcon = { Icon(Icons.Rounded.Print, null) },
                                    onClick = {
                                        moreMenu = false
                                        FilePrinter.print(context, currentItem.file)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Share without location/EXIF")) },
                                    leadingIcon = { Icon(Icons.Rounded.LocationOff, null) },
                                    onClick = {
                                        moreMenu = false
                                        scope.launch { FileIntents.shareWithoutExif(context, currentItem.file) }
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(t("Open with…")) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                                onClick = {
                                    moreMenu = false
                                    FileIntents.open(context, currentItem.file, chooser = true)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(t(if (isVideo) "Details" else "Details & EXIF")) },
                                leadingIcon = { Icon(Icons.Rounded.Info, null) },
                                onClick = {
                                    moreMenu = false
                                    showDetails = true
                                },
                            )
                        }
                    }
                }
            }

            // Bottom action bar
            AnimatedVisibility(
                visible = chromeVisible && dismissProgress < 0.05f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.68f))
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isVideo) {
                        ViewerAction(Icons.Rounded.PlayArrow, t("Play")) {
                            FileIntents.open(context, currentItem.file)
                        }
                    } else {
                        ViewerAction(Icons.Rounded.Edit, t("Edit")) {
                            vm.openPhotoEditor(currentItem, pagerState.currentPage)
                        }
                    }
                    ViewerAction(Icons.Rounded.Share, t("Share")) {
                        FileIntents.share(context, listOf(currentItem.file))
                    }
                    ViewerAction(Icons.Rounded.Info, t("Info")) {
                        showDetails = true
                    }
                    ViewerAction(Icons.Rounded.Delete, t("Delete")) {
                        confirmDelete = true
                    }
                }
            }
        }
    }

    if (showDetails) {
        PhotoExifDialog(currentItem) { showDetails = false }
    }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            items = listOf(currentItem),
            onMoveToTrash = {
                confirmDelete = false
                vm.deletePhotoFromViewer(currentItem, permanent = false)
            },
            onDeletePermanently = {
                confirmDelete = false
                vm.deletePhotoFromViewer(currentItem, permanent = true)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun PhotoExifDialog(item: FileItem, onDismiss: () -> Unit) {
    val exif by produceState<List<Pair<String, String>>>(emptyList(), item.path) {
        value = withContext(Dispatchers.IO) { FileIntents.readExifSummary(item.file) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, null) },
        title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExifRow(t("Size"), formatSize(item.size))
                ExifRow(t("Modified"), formatDate(item.lastModified))
                ExifRow(t("Location"), item.file.parent ?: "/")
                exif.forEach { (k, v) -> ExifRow(k, v) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Close")) } },
    )
}

@Composable
private fun ExifRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun VideoPreviewPage(
    item: FileItem,
    onTap: () -> Unit,
    onPlay: () -> Unit,
    onDismissProgress: (Float) -> Unit,
    onDismissSwipe: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dismissAnim = remember(item.path, item.lastModified) { Animatable(0f) }
    val frame by produceState<Bitmap?>(null, item.path, item.lastModified) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(item.file.absolutePath)
                    r.getFrameAtTime(-1)
                } finally {
                    runCatching { r.release() }
                }
            }.getOrNull()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(item.path, item.lastModified) {
                detectTapGestures(onTap = { onTap() })
            }
            .pointerInput(item.path, item.lastModified) {
                val dismissThreshold = 120.dp.toPx()
                val exitTarget = 420.dp.toPx()
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var verticalDismissing = false
                    var lastDy = 0f
                    do {
                        val event = awaitPointerEvent()
                        val panChange = event.calculatePan()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount == 1) {
                            if (!verticalDismissing && panChange.y > 10f && panChange.y > abs(panChange.x) * 1.4f) {
                                verticalDismissing = true
                            }
                            if (verticalDismissing) {
                                lastDy = panChange.y
                                val nextY = (dismissAnim.value + panChange.y).coerceAtLeast(0f)
                                scope.launch { dismissAnim.snapTo(nextY) }
                                onDismissProgress((nextY / (dismissThreshold * 2.2f)).coerceIn(0f, 1f))
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (verticalDismissing) {
                        if (dismissAnim.value > dismissThreshold || lastDy > 18f) {
                            scope.launch {
                                onDismissProgress(1f)
                                dismissAnim.animateTo(
                                    exitTarget,
                                    tween(durationMillis = 150, easing = FastOutSlowInEasing),
                                )
                                onDismissSwipe()
                            }
                        } else {
                            scope.launch {
                                dismissAnim.animateTo(
                                    0f,
                                    spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                                )
                                onDismissProgress(0f)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val dismissDragY = dismissAnim.value
        val dismissScale = (1f - (dismissDragY / 1100f)).coerceIn(0.72f, 1f)
        val dismissAlpha = (1f - (dismissDragY / 700f)).coerceIn(0f, 1f)
        val previewModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = dismissScale
                scaleY = dismissScale
                translationY = dismissDragY
                alpha = dismissAlpha
            }
        val bmp = frame
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = previewModifier,
            )
        } else {
            AsyncImage(
                model = LocalThumb(item.file, isVideo = true, item.lastModified, item.size),
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = previewModifier,
            )
        }
        Surface(
            onClick = onPlay,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(76.dp)
                .graphicsLayer {
                    scaleX = dismissScale
                    scaleY = dismissScale
                    translationY = dismissDragY
                    alpha = dismissAlpha
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "Play video",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
    }
}

@Composable
private fun ZoomablePhoto(
    item: FileItem,
    onTap: () -> Unit,
    onDismissProgress: (Float) -> Unit,
    onDismissSwipe: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val maxZoom = 8f
    val midZoom = kotlin.math.sqrt(maxZoom) // ~2.83x: equal proportional zoom steps (1x -> 2.83x -> 8x)
    val scaleAnim = remember(item.path, item.lastModified) { Animatable(1f) }
    val offsetXAnim = remember(item.path, item.lastModified) { Animatable(0f) }
    val offsetYAnim = remember(item.path, item.lastModified) { Animatable(0f) }
    var rotation by remember(item.path, item.lastModified) { mutableFloatStateOf(0f) }
    var isRotating by remember(item.path, item.lastModified) { mutableStateOf(false) }
    val dismissAnim = remember(item.path, item.lastModified) { Animatable(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val animatedRotation by animateFloatAsState(
        targetValue = rotation,
        label = "photoRotation",
    )
    val displayRotation = if (isRotating) rotation else animatedRotation

    fun clampOffset(raw: Offset, s: Float): Offset {
        if (s <= 1f) return Offset.Zero
        val maxX = (containerSize.width * (s - 1f)) / 2f
        val maxY = (containerSize.height * (s - 1f)) / 2f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    val request = remember(item.path, item.lastModified) {
        ImageRequest.Builder(context)
            .data(item.file)
            .memoryCacheKey("${item.path}|${item.lastModified}|viewer")
            .size(3200)
            .build()
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(item.path, item.lastModified) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapOffset ->
                        val curScale = scaleAnim.value
                        val targetScale = when {
                            curScale < midZoom * 0.85f -> midZoom
                            curScale < maxZoom * 0.85f -> maxZoom
                            else -> 1f
                        }
                        val targetOffset = if (targetScale <= 1.01f) {
                            Offset.Zero
                        } else {
                            val cx = containerSize.width / 2f
                            val cy = containerSize.height / 2f
                            // Keep the tapped point centered smoothly across zoom stages
                            val ratio = targetScale / curScale.coerceAtLeast(1f)
                            val raw = Offset(
                                x = offsetXAnim.value * ratio + (cx - tapOffset.x) * (ratio - 1f),
                                y = offsetYAnim.value * ratio + (cy - tapOffset.y) * (ratio - 1f),
                            )
                            clampOffset(raw, targetScale)
                        }
                        val spec = tween<Float>(durationMillis = 260, easing = FastOutSlowInEasing)
                        scope.launch { scaleAnim.animateTo(targetScale, spec) }
                        scope.launch { offsetXAnim.animateTo(targetOffset.x, spec) }
                        scope.launch { offsetYAnim.animateTo(targetOffset.y, spec) }
                    },
                )
            }
            .pointerInput(item.path, item.lastModified) {
                // Handles pinch-zoom (up to 8x), 2-finger twist-to-rotate, pan when zoomed, AND smooth swipe-down-to-dismiss at 1x zoom
                val dismissThreshold = 120.dp.toPx()
                val exitTarget = 420.dp.toPx()
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var verticalDismissing = false
                    var lastDy = 0f
                    var twistAccum = 0f
                    var zoomAccum = 1f
                    var engagedTwist = false
                    var zoomLocked = false
                    do {
                        val event = awaitPointerEvent()
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val rotChange = event.calculateRotation()
                        val pointerCount = event.changes.count { it.pressed }
                        val curScale = scaleAnim.value
                        if (pointerCount > 1 || curScale > 1.01f) {
                            if (verticalDismissing) {
                                verticalDismissing = false
                                scope.launch { dismissAnim.snapTo(0f) }
                                onDismissProgress(0f)
                            }
                            if (zoomChange.isFinite() && panChange.x.isFinite() && panChange.y.isFinite()) {
                                val newScale = (curScale * zoomChange).coerceIn(1f, maxZoom)
                                val newOffset = if (newScale > 1.01f) {
                                    clampOffset(Offset(offsetXAnim.value + panChange.x, offsetYAnim.value + panChange.y), newScale)
                                } else {
                                    Offset.Zero
                                }
                                scope.launch {
                                    scaleAnim.snapTo(newScale)
                                    offsetXAnim.snapTo(newOffset.x)
                                    offsetYAnim.snapTo(newOffset.y)
                                }
                            }
                            if (pointerCount >= 2 && zoomChange.isFinite()) {
                                zoomAccum *= zoomChange
                                if (!engagedTwist && abs(zoomAccum - 1f) > 0.14f) {
                                    zoomLocked = true
                                }
                                if (!zoomLocked && rotChange.isFinite() && rotChange != 0f) {
                                    twistAccum += rotChange
                                    if (!engagedTwist && abs(twistAccum) > 26f) {
                                        engagedTwist = true
                                        isRotating = true
                                        view.performHapticFeedback(
                                            HapticFeedbackConstants.CONTEXT_CLICK,
                                            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
                                        )
                                    } else if (engagedTwist) {
                                        rotation += rotChange
                                    }
                                }
                            }
                            if (pointerCount > 1 || scaleAnim.value > 1.01f) {
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else if (pointerCount == 1) {
                            if (!verticalDismissing && panChange.y > 10f && panChange.y > abs(panChange.x) * 1.4f) {
                                verticalDismissing = true
                            }
                            if (verticalDismissing) {
                                lastDy = panChange.y
                                val nextY = (dismissAnim.value + panChange.y).coerceAtLeast(0f)
                                scope.launch { dismissAnim.snapTo(nextY) }
                                onDismissProgress((nextY / (dismissThreshold * 2.2f)).coerceIn(0f, 1f))
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (engagedTwist) {
                        val snapped = (rotation / 90f).roundToInt() * 90f
                        if (snapped != rotation) {
                            view.performHapticFeedback(
                                HapticFeedbackConstants.CONTEXT_CLICK,
                                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
                            )
                        }
                        rotation = snapped
                        isRotating = false
                    }
                    if (verticalDismissing) {
                        if (dismissAnim.value > dismissThreshold || lastDy > 18f) {
                            scope.launch {
                                onDismissProgress(1f)
                                dismissAnim.animateTo(
                                    exitTarget,
                                    tween(durationMillis = 150, easing = FastOutSlowInEasing),
                                )
                                onDismissSwipe()
                            }
                        } else {
                            scope.launch {
                                dismissAnim.animateTo(
                                    0f,
                                    spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                                )
                                onDismissProgress(0f)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val scale = scaleAnim.value
        val offset = Offset(offsetXAnim.value, offsetYAnim.value)
        val dismissDragY = dismissAnim.value
        val dismissScale = (1f - (dismissDragY / 1100f)).coerceIn(0.72f, 1f)
        val dismissAlpha = (1f - (dismissDragY / 700f)).coerceIn(0f, 1f)
        val ext = remember(item.name) { FileTypes.extension(item.name) }
        val animatedDrawable by produceState<Drawable?>(null, item.path, item.lastModified) {
            value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && (ext == "gif" || ext == "webp")) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(item.file))
                        if (d is AnimatedImageDrawable) d else null
                    }.getOrNull()
                }
            } else null
        }
        val transformMod = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale * dismissScale
                scaleY = scale * dismissScale
                rotationZ = displayRotation
                translationX = offset.x
                translationY = offset.y + dismissDragY
                alpha = dismissAlpha
            }
        val anim = animatedDrawable
        if (anim != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && anim is AnimatedImageDrawable) {
            DisposableEffect(anim) {
                onDispose { anim.stop() }
            }
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setImageDrawable(anim)
                        anim.start()
                    }
                },
                update = { iv ->
                    if (iv.drawable !== anim) {
                        iv.setImageDrawable(anim)
                    }
                    if (!anim.isRunning) anim.start()
                },
                modifier = transformMod,
            )
        } else {
            AsyncImage(
                model = request,
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = transformMod,
            )
        }
    }
}

@Composable
private fun ViewerAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
