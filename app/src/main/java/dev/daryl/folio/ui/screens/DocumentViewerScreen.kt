package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import dev.daryl.folio.data.DocumentParser
import dev.daryl.folio.data.ParsedDocument
import dev.daryl.folio.data.SheetData
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.FilePrinter
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.t
import dev.daryl.folio.ui.components.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentViewerScreen(vm: MainViewModel, screen: Screen.DocumentViewer, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val file = screen.item.file
    var doc by remember(file.absolutePath) { mutableStateOf<ParsedDocument?>(null) }
    var loading by remember(file.absolutePath) { mutableStateOf(true) }
    var error by remember(file.absolutePath) { mutableStateOf<String?>(null) }
    var fontScale by remember { mutableFloatStateOf(1f) }
    var editing by remember(file.absolutePath) { mutableStateOf(screen.startEditing) }
    var editText by remember(file.absolutePath) { mutableStateOf("") }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    val canEdit = remember(file.absolutePath) { DocumentParser.isEditable(file) }

    BackHandler {
        if (editing) editing = false else vm.back()
    }

    LaunchedEffect(file.absolutePath, file.lastModified()) {
        loading = true
        error = null
        val res = withContext(Dispatchers.IO) { runCatching { DocumentParser.parse(file) } }
        res.onSuccess { parsed ->
            doc = parsed
            if (parsed is ParsedDocument.RichText) {
                editText = parsed.blocks.joinToString("\n\n") { it.text }
            }
        }.onFailure { error = it.message ?: "Couldn't read document" }
        loading = false
    }

    val stats = remember(doc, editing, editText) {
        when (val d = doc) {
            is ParsedDocument.RichText -> {
                val raw = if (editing) editText else d.blocks.joinToString("\n") { it.text }
                DocumentParser.wordStats(raw)
            }
            else -> null
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (editing) editing = false else vm.back() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                title = {
                    Column {
                        Text(screen.item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, fontWeight = FontWeight.SemiBold)
                        val subtitle = when {
                            stats != null -> "${stats.words} words  •  ${formatSize(screen.item.size)}"
                            doc is ParsedDocument.Spreadsheet -> {
                                val sheets = (doc as ParsedDocument.Spreadsheet).sheets
                                "${sheets.size} sheet${if (sheets.size == 1) "" else "s"}  •  ${formatSize(screen.item.size)}"
                            }
                            else -> formatSize(screen.item.size)
                        }
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    if (stats != null && !editing) {
                        IconButton(onClick = { showStatsDialog = true }) {
                            Icon(Icons.Rounded.Info, "Word count")
                        }
                    }
                    if (canEdit && !loading && error == null) {
                        if (editing) {
                            IconButton(onClick = { showSaveDialog = true }) {
                                Icon(Icons.Rounded.Check, "Save document")
                            }
                        } else {
                            IconButton(onClick = { editing = true }) {
                                Icon(Icons.Rounded.Edit, "Edit document")
                            }
                        }
                    }
                    if (!editing && doc is ParsedDocument.RichText) {
                        IconButton(onClick = { fontScale = (fontScale - 0.15f).coerceAtLeast(0.75f) }) {
                            Icon(Icons.Rounded.TextDecrease, "Smaller text")
                        }
                        IconButton(onClick = { fontScale = (fontScale + 0.15f).coerceAtMost(1.8f) }) {
                            Icon(Icons.Rounded.TextIncrease, "Larger text")
                        }
                    }
                    if (!editing) {
                        IconButton(onClick = { FilePrinter.print(context, file) }) {
                            Icon(Icons.Rounded.Print, "Print")
                        }
                        IconButton(onClick = { FileIntents.open(context, file, chooser = true) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open with")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, error!!, "Couldn't open document")
                editing -> OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = 23.sp),
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                )
                doc is ParsedDocument.Spreadsheet -> SpreadsheetView((doc as ParsedDocument.Spreadsheet).sheets)
                doc is ParsedDocument.RichText -> {
                    val blocks = (doc as ParsedDocument.RichText).blocks
                    if (blocks.isEmpty()) {
                        EmptyState(
                            Icons.Rounded.Description,
                            "No readable text found — tap the top-right icon to open in an external app",
                            "Empty document",
                        )
                    } else {
                        val listState = rememberLazyListState()
                        ZoomableDocContainer(listState = listState) {
                            SelectionContainer {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    items(blocks) { block ->
                                        when {
                                            block.isHeading -> Text(
                                                block.text,
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = (22f * fontScale).sp,
                                                    lineHeight = (28f * fontScale).sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(top = 8.dp),
                                            )
                                            block.isSubheading -> Text(
                                                block.text,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = (18f * fontScale).sp,
                                                    lineHeight = (24f * fontScale).sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                modifier = Modifier.padding(top = 4.dp),
                                            )
                                            block.isBullet -> Row {
                                                Text("•", style = MaterialTheme.typography.bodyLarge.copy(fontSize = (15f * fontScale).sp), color = MaterialTheme.colorScheme.primary)
                                                Spacer(Modifier.width(10.dp))
                                                Text(
                                                    block.text,
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontSize = (15f * fontScale).sp,
                                                        lineHeight = (22f * fontScale).sp,
                                                    ),
                                                )
                                            }
                                            else -> Text(
                                                block.text,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontSize = (15f * fontScale).sp,
                                                    lineHeight = (22f * fontScale).sp,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStatsDialog && stats != null) {
        AlertDialog(
            onDismissRequest = { showStatsDialog = false },
            icon = { Icon(Icons.Rounded.Info, null) },
            title = { Text(t("Word count")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Words: ${stats.words}"), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(t("Characters: ${stats.characters}"), style = MaterialTheme.typography.bodyMedium)
                    Text(t("Paragraphs: ${stats.paragraphs}"), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { showStatsDialog = false }) { Text(t("Close")) } },
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(t("Save document")) },
            text = {
                Text(
                    "Save as a new copy next to the original, or overwrite \"${screen.item.name}\"?\n\n" +
                        "Note: Saving writes clean text paragraphs; complex styling, embedded images, or comments aren't preserved when overwriting."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSaveDialog = false
                    editing = false
                    vm.saveEditedDocument(file, editText, overwrite = false)
                }) { Text(t("Save as copy")) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showSaveDialog = false }) { Text(t("Cancel")) }
                    TextButton(onClick = {
                        showSaveDialog = false
                        editing = false
                        vm.saveEditedDocument(file, editText, overwrite = true)
                    }) { Text(t("Overwrite"), color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }
}

@Composable
private fun SpreadsheetView(sheets: List<SheetData>) {
    if (sheets.isEmpty()) {
        EmptyState(Icons.Rounded.Description, "No cells found in this spreadsheet", "Empty spreadsheet")
        return
    }
    var activeSheet by remember(sheets) { mutableIntStateOf(0) }
    val sheet = sheets[activeSheet.coerceIn(0, sheets.lastIndex)]
    val hScroll = rememberScrollState()
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val headerBg = MaterialTheme.colorScheme.secondaryContainer
    val stripeBg = MaterialTheme.colorScheme.surfaceContainerLow
    val normalBg = MaterialTheme.colorScheme.surface

    Column(Modifier.fillMaxSize()) {
        if (sheets.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(sheets) { idx, s ->
                    FilterChip(
                        selected = idx == activeSheet,
                        onClick = { activeSheet = idx },
                        label = { Text(s.name) },
                    )
                }
            }
        }

        if (sheet.rows.isEmpty()) {
            EmptyState(Icons.Rounded.Description, "This sheet is empty", sheet.name)
        } else {
            val listState = rememberLazyListState()
            ZoomableDocContainer(
                listState = listState,
                hScroll = hScroll,
            ) {
                SelectionContainer {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxSize().horizontalScroll(hScroll),
                    ) {
                        // Column letter header row (A, B, C, ...)
                        item(key = "col_headers") {
                            Row {
                                Box(
                                    Modifier
                                        .width(42.dp)
                                        .background(headerBg)
                                        .border(0.5.dp, borderColor)
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("#", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                                for (c in 0 until sheet.maxCols) {
                                    Box(
                                        Modifier
                                            .width(120.dp)
                                            .background(headerBg)
                                            .border(0.5.dp, borderColor)
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            colIndexToLetters(c),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(sheet.rows, key = { rIdx, _ -> rIdx }) { rIdx, row ->
                            val rowBg = if (rIdx == 0) MaterialTheme.colorScheme.surfaceContainerHigh
                            else if (rIdx % 2 == 1) normalBg else stripeBg
                            Row {
                                Box(
                                    Modifier
                                        .width(42.dp)
                                        .background(headerBg.copy(alpha = 0.6f))
                                        .border(0.5.dp, borderColor)
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${rIdx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                row.forEach { cell ->
                                    Box(
                                        Modifier
                                            .width(120.dp)
                                            .background(rowBg)
                                            .border(0.5.dp, borderColor)
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            cell,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (rIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableDocContainer(
    listState: LazyListState,
    hScroll: androidx.compose.foundation.ScrollState? = null,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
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

    fun applyPan(dx: Float, dy: Float, scale: Float) {
        if (dx != 0f) {
            val maxX = if (scale <= 1f || viewportSize.width <= 0) 0f else (viewportSize.width * (scale - 1f)) / 2f
            val targetX = offsetX + dx
            val clampedX = targetX.coerceIn(-maxX, maxX)
            val overflowX = targetX - clampedX
            offsetX = clampedX
            if (overflowX != 0f && hScroll != null) {
                scope.launch { hScroll.scrollBy(-overflowX / scale) }
            }
        }
        if (dy != 0f) {
            val maxY = if (scale <= 1f || viewportSize.height <= 0) 0f else (viewportSize.height * (scale - 1f)) / 2f
            val targetY = offsetY + dy
            val clampedY = targetY.coerceIn(-maxY, maxY)
            val overflowY = targetY - clampedY
            offsetY = clampedY
            if (overflowY != 0f) {
                scope.launch { listState.scrollBy(-overflowY / scale) }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { viewportSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (zoom > 1.05f) {
                            zoom = 1f; offsetX = 0f; offsetY = 0f
                        } else {
                            val target = 2.0f
                            zoom = target
                            offsetX = clampX((viewportSize.width / 2f - tap.x) * (target - 1f), target)
                            offsetY = clampY((viewportSize.height / 2f - tap.y) * (target - 1f), target)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val z = event.calculateZoom()
                            val pan = event.calculatePan()
                            val newZoom = (zoom * z).coerceIn(1f, 3.5f)
                            zoom = newZoom
                            if (newZoom <= 1.01f) {
                                offsetX = 0f; offsetY = 0f
                            } else {
                                applyPan(pan.x, pan.y, newZoom)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (pressed == 1 && zoom > 1.02f) {
                            val pan = event.calculatePan()
                            if (pan.x != 0f || pan.y != 0f) {
                                applyPan(pan.x, pan.y, zoom)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = offsetX
                    translationY = offsetY
                },
        ) {
            content()
        }
    }
}

private fun colIndexToLetters(index: Int): String {
    var n = index + 1
    val sb = StringBuilder()
    while (n > 0) {
        val rem = (n - 1) % 26
        sb.append(('A'.code + rem).toChar())
        n = (n - 1) / 26
    }
    return sb.reverse().toString()
}
