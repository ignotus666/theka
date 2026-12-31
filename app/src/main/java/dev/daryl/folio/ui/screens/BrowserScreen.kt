package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.SortBy
import dev.daryl.folio.data.ViewMode
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.FileDialogState
import dev.daryl.folio.ui.components.FileRow
import dev.daryl.folio.ui.components.FileTile
import dev.daryl.folio.ui.components.GridFastScrollbar
import dev.daryl.folio.ui.components.ListFastScrollbar
import dev.daryl.folio.ui.components.NewDocumentDialog
import dev.daryl.folio.ui.components.SelectionBottomBar
import dev.daryl.folio.ui.components.SelectionTopBar
import dev.daryl.folio.ui.components.TextInputDialog
import dev.daryl.folio.ui.components.effectiveGridColumns
import dev.daryl.folio.ui.components.openItem
import dev.daryl.folio.ui.components.pinchToResizeColumns
import dev.daryl.folio.ui.t
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: MainViewModel, screen: Screen.Browser, dialogs: FileDialogState, snackbar: SnackbarHostState) {
    val dir = vm.currentDir ?: return
    val context = LocalContext.current
    val items = vm.items
    val selection = vm.selection
    val selectionMode = selection.isNotEmpty()
    var newFolderDialog by remember { mutableStateOf(false) }
    var newDocDialog by remember { mutableStateOf(false) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    BackHandler { vm.back() }

    val onClick: (FileItem) -> Unit = { item ->
        if (selectionMode) vm.toggleSelection(item.file) else openItem(item, vm, dialogs, context)
    }
    val onLongClick: (FileItem) -> Unit = { vm.toggleSelection(it.file) }
    val selectedItems = { items.filter { it.file in selection } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            AnimatedVisibility(
                visible = selectionMode,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                val selItems = selectedItems()
                val selImages = selItems.filter { it.category == FileCategory.IMAGE }
                val selFiles = selection.filter { it.isFile }
                val allFav = selection.isNotEmpty() && selection.all { it.absolutePath in vm.favorites }
                val canPlaySelection = selItems.isNotEmpty() && selItems.all { !it.isDirectory && it.category == FileCategory.AUDIO }
                SelectionBottomBar(
                    onCopy = { vm.openDestinationPicker(selection.toList(), move = false) },
                    onCut = { vm.openDestinationPicker(selection.toList(), move = true) },
                    onDelete = { dialogs.deleteItems = selItems },
                    onShare = { FileIntents.share(context, selection.toList()) },
                    onMoveToVault = { vm.moveToVault(selection.toList()) },
                    onCompress = { dialogs.compressItems = selItems },
                    onRename = selItems.singleOrNull()?.let { item -> { dialogs.renameItem = item } },
                    onBatchRename = if (selection.size > 1) { { dialogs.batchRenameItems = selItems } } else null,
                    onFavorite = { vm.toggleFavorites(selection.toList()) },
                    allFavorites = allFav,
                    onPlay = if (canPlaySelection) {
                        { vm.playAudioTargets(context, selItems.map { it.file }, titleHint = dir.name) }
                    } else null,
                    onPlayNext = if (canPlaySelection) {
                        { vm.playNextAudioTargets(selItems.map { it.file }, titleHint = dir.name) }
                    } else null,
                    onAddToPlaylist = if (canPlaySelection) {
                        { vm.addToPlaylist(selItems.map { it.file }, titleHint = dir.name) }
                    } else null,
                    onWifiSend = if (selFiles.isNotEmpty()) { { vm.openWifiTransfer(selFiles) } } else null,
                    onBluetoothSend = if (selFiles.isNotEmpty()) { { vm.openBluetoothTransfer(selFiles) } } else null,
                    onCollage = if (selImages.size in 2..6) { { vm.openCollage(selImages) } } else null,
                    onDetails = { dialogs.detailsItems = selItems },
                )
            }
        },
    ) { padding ->
        val layoutDir = LocalLayoutDirection.current
        val topInsetDp = with(density) { headerHeightPx.toDp() }
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(layoutDir),
                    end = padding.calculateEndPadding(layoutDir),
                ),
        ) {
            PullToRefreshBox(
                isRefreshing = vm.loading,
                onRefresh = vm::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    vm.error != null -> Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                        EmptyState(Icons.Rounded.ErrorOutline, vm.error ?: "", t("Couldn't open folder"))
                    }
                    !vm.loading && items.isEmpty() && vm.query.isNotBlank() -> Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                        EmptyState(Icons.Rounded.SearchOff, t("Nothing matches \"${vm.query}\""), t("No results"))
                    }
                    !vm.loading && items.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                        EmptyState(Icons.Rounded.FolderOpen, t("Tap + to create a folder"), t("This folder is empty"))
                    }
                    else -> key(dir.absolutePath, vm.viewMode) {
                        if (vm.viewMode == ViewMode.LIST) {
                            val state = rememberLazyListState(vm.scrollFor(dir))
                            DisposableEffect(Unit) { onDispose { vm.saveScroll(dir, state.firstVisibleItemIndex) } }
                            Box(Modifier.fillMaxSize()) {
                                val nowPlayingPad = if (vm.hasActiveAudioBar && !selectionMode) 96.dp else 0.dp
                                LazyColumn(
                                    state = state,
                                    contentPadding = PaddingValues(top = topInsetDp + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp + nowPlayingPad),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    items(items, key = { it.path }) { item ->
                                        FileRow(
                                            item = item,
                                            selected = item.file in selection,
                                            selectionMode = selectionMode,
                                            onClick = { onClick(item) },
                                            onLongClick = { onLongClick(item) },
                                            onMore = { dialogs.sheetItem = item },
                                            modifier = Modifier.animateItem(),
                                        )
                                    }
                                }
                                Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                                    ListFastScrollbar(
                                        state = state,
                                        itemCount = items.size,
                                        bubbleText = { idx ->
                                            val it = items.getOrNull(idx)
                                            if (it != null && vm.sortOrder.by == SortBy.NAME) {
                                                it.name.firstOrNull()?.uppercase() ?: ""
                                            } else ""
                                        },
                                    )
                                }
                            }
                        } else {
                            val state = rememberLazyGridState(vm.scrollFor(dir))
                            val portraitCols = vm.gridColumnsFor(dir)
                            val effectiveCols = effectiveGridColumns(portraitCols)
                            DisposableEffect(Unit) { onDispose { vm.saveScroll(dir, state.firstVisibleItemIndex) } }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .pinchToResizeColumns(
                                        columns = portraitCols,
                                        onColumnsChange = { vm.updateFolderGridColumns(dir, it) },
                                    ),
                            ) {
                                val nowPlayingPad = if (vm.hasActiveAudioBar && !selectionMode) 96.dp else 0.dp
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(effectiveCols),
                                    state = state,
                                    contentPadding = PaddingValues(
                                        start = 8.dp,
                                        end = 8.dp,
                                        top = topInsetDp + 6.dp,
                                        bottom = padding.calculateBottomPadding() + 24.dp + nowPlayingPad,
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    items(items, key = { it.path }) { item ->
                                        FileTile(
                                            item = item,
                                            selected = item.file in selection,
                                            selectionMode = selectionMode,
                                            onClick = { onClick(item) },
                                            onLongClick = { onLongClick(item) },
                                            modifier = Modifier.animateItem(),
                                            columns = portraitCols,
                                        )
                                    }
                                }
                                Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                                    GridFastScrollbar(
                                        state = state,
                                        itemCount = items.size,
                                        columns = effectiveCols,
                                        bubbleText = { idx ->
                                            val it = items.getOrNull(idx)
                                            if (it != null && vm.sortOrder.by == SortBy.NAME) {
                                                it.name.firstOrNull()?.uppercase() ?: ""
                                            } else ""
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Translucent QuickPic-style floating top bar + pills / breadcrumbs
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                Column {
                    AnimatedContent(
                        targetState = when {
                            selectionMode -> 2
                            vm.searchActive -> 1
                            else -> 0
                        },
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "topbar",
                    ) { mode ->
                        when (mode) {
                            2 -> SelectionTopBar(
                                count = selection.size,
                                onClose = vm::clearSelection,
                                onToggleSelectAll = vm::toggleSelectAll,
                            )
                            1 -> SearchTopBar(
                                query = vm.query,
                                onQuery = { vm.query = it },
                                onClose = { vm.back() },
                            )
                            else -> {
                                val audioTracks = remember(items) {
                                    items.filter { !it.isDirectory && it.category == FileCategory.AUDIO }
                                }
                                BrowserTopBar(
                                    vm = vm,
                                    screen = screen,
                                    dir = dir,
                                    onPlayAll = if (audioTracks.size >= 2) {
                                        { vm.playAudioTargets(context, audioTracks.map { it.file }, titleHint = dir.name) }
                                    } else null,
                                    onAddAllToPlaylist = if (audioTracks.isNotEmpty()) {
                                        { vm.addToPlaylist(audioTracks.map { it.file }, titleHint = dir.name) }
                                    } else null,
                                    onNewFolder = { newFolderDialog = true },
                                    onNewDoc = { newDocDialog = true },
                                )
                            }
                        }
                    }
                    if (screen.galleryMode) {
                        CategoryStrip(vm, Modifier.padding(horizontal = 10.dp))
                    } else {
                        Breadcrumbs(screen.root, screen.rootName, dir, onNavigate = vm::navigateTo)
                    }
                }
            }
        }
    }

    if (newFolderDialog) {
        TextInputDialog(
            title = t("New folder"),
            initial = "",
            confirmLabel = t("Create"),
            icon = Icons.Rounded.CreateNewFolder,
            onConfirm = { newFolderDialog = false; vm.createFolder(it) },
            onDismiss = { newFolderDialog = false },
        )
    }

    if (newDocDialog) {
        NewDocumentDialog(
            folderLabel = if (dir.absolutePath == screen.root.absolutePath) screen.rootName else dir.name,
            onConfirm = { name, ext ->
                newDocDialog = false
                vm.createDocument(name, ext, targetDir = dir)
            },
            onDismiss = { newDocDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserTopBar(
    vm: MainViewModel,
    screen: Screen.Browser,
    dir: File,
    onPlayAll: (() -> Unit)?,
    onAddAllToPlaylist: (() -> Unit)?,
    onNewFolder: () -> Unit,
    onNewDoc: () -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    val atRoot = dir.absolutePath == screen.root.absolutePath
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        navigationIcon = {
            IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        },
        title = {
            Column {
                Text(
                    if (atRoot) screen.rootName else dir.name,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                )
                val n = vm.items.size
                if (!vm.loading) Text(
                    t(if (n == 1) "1 item" else "$n items"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        actions = {
            if (onPlayAll != null) {
                IconButton(onClick = onPlayAll) {
                    Icon(Icons.Rounded.PlayArrow, t("Play all"), tint = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = vm::goHome) { Icon(Icons.Rounded.Home, "Home") }
            IconButton(onClick = { vm.searchActive = true }) { Icon(Icons.Rounded.Search, "Search") }
            IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
            DropdownMenu(sortMenu, onDismissRequest = { sortMenu = false }) {
                val order = vm.sortOrderFor(dir, screen.galleryMode)
                listOf(SortBy.NAME to "Name", SortBy.DATE to "Date modified", SortBy.SIZE to "Size", SortBy.TYPE to "Type")
                    .forEach { (by, label) ->
                        DropdownMenuItem(
                            text = { Text(t(label)) },
                            leadingIcon = { RadioButton(selected = order.by == by, onClick = null) },
                            onClick = {
                                // Sensible default direction: newest / largest first
                                val asc = if (order.by == by) order.ascending else by == SortBy.NAME || by == SortBy.TYPE
                                vm.updateFolderSort(dir, order.copy(by = by, ascending = asc))
                                sortMenu = false
                            },
                        )
                    }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(t("Ascending")) },
                    leadingIcon = { Checkbox(order.ascending, onCheckedChange = null) },
                    onClick = { vm.updateFolderSort(dir, order.copy(ascending = !order.ascending)); sortMenu = false },
                )
            }
            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
            DropdownMenu(moreMenu, onDismissRequest = { moreMenu = false }) {
                if (onAddAllToPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text(t("Add to playlist")) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                        onClick = { onAddAllToPlaylist(); moreMenu = false },
                    )
                }
                DropdownMenuItem(
                    text = { Text(t(if (vm.viewMode == ViewMode.LIST) "Grid view" else "List view")) },
                    leadingIcon = {
                        Icon(if (vm.viewMode == ViewMode.LIST) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList, null)
                    },
                    onClick = { vm.toggleViewMode(); moreMenu = false },
                )
                val isPinned = dir.absolutePath in vm.pinnedFolders
                DropdownMenuItem(
                    text = { Text(t(if (isPinned) "Unpin folder" else "Pin to drawer")) },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                    onClick = { vm.togglePinFolder(dir.absolutePath); moreMenu = false },
                )
                DropdownMenuItem(
                    text = { Text(t("New folder")) },
                    leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                    onClick = { onNewFolder(); moreMenu = false },
                )
                DropdownMenuItem(
                    text = { Text(t("New document")) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.NoteAdd, null) },
                    onClick = { onNewDoc(); moreMenu = false },
                )
                DropdownMenuItem(
                    text = { Text(t("Select all")) },
                    leadingIcon = { Icon(Icons.Rounded.SelectAll, null) },
                    onClick = { vm.selectAll(); moreMenu = false },
                )
                if (screen.galleryMode) {
                    DropdownMenuItem(
                        text = { Text(t("Photos & videos only")) },
                        leadingIcon = { Checkbox(vm.galleryMediaOnly, onCheckedChange = null) },
                        onClick = { vm.toggleGalleryMediaOnly(); moreMenu = false },
                    )
                }
                DropdownMenuItem(
                    text = { Text(t("Show hidden files")) },
                    leadingIcon = { Checkbox(vm.showHidden, onCheckedChange = null) },
                    onClick = { vm.toggleHidden(); moreMenu = false },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(t("Settings")) },
                    leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                    onClick = { vm.openSettings(); moreMenu = false },
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Close search") } },
        title = {
            TextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text("Search this folder") },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        actions = {
            if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, "Clear") }
        },
    )
}

@Composable
private fun Breadcrumbs(root: File, rootName: String, dir: File, onNavigate: (File) -> Unit) {
    val crumbs = remember(root, dir) {
        val list = mutableListOf<File>()
        var f: File? = dir
        while (f != null && f.absolutePath.startsWith(root.absolutePath)) {
            list.add(0, f)
            if (f.absolutePath == root.absolutePath) break
            f = f.parentFile
        }
        list
    }
    val state = rememberLazyListState()
    LaunchedEffect(crumbs.size) { if (crumbs.isNotEmpty()) state.animateScrollToItem(crumbs.lastIndex) }
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
    ) {
        itemsIndexed(crumbs, key = { _, f -> f.absolutePath }) { index, f ->
            val last = index == crumbs.lastIndex
            if (index > 0) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                    tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp)
                )
            }
            Surface(
                onClick = { if (!last) onNavigate(f) },
                shape = RoundedCornerShape(10.dp),
                color = if (last) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            ) {
                Text(
                    if (index == 0) rootName else f.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (last) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, message: String, title: String) {
    // Scrollable so pull-to-refresh still works on an empty folder
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                Box(
                    Modifier.size(96.dp).clip(RoundedCornerShape(32.dp)).padding(0.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                        }
                    }
                }
                Spacer(Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.size(6.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
