package dev.daryl.folio.ui.screens

import android.os.Environment
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.daryl.folio.audio.SavedPlaylist
import dev.daryl.folio.data.AudioAlbumFolder
import dev.daryl.folio.data.AudioLibrary
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.HomeTab
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.data.MediaFilter
import dev.daryl.folio.data.StorageVolumes
import dev.daryl.folio.data.ViewMode
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.CategoryBadge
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
import dev.daryl.folio.ui.components.formatDate
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.components.openItem
import dev.daryl.folio.ui.components.pinchToResizeAtY
import dev.daryl.folio.ui.components.pinchToResizeColumns
import dev.daryl.folio.ui.t
import java.io.File
import java.util.Calendar

private data class DayGroup(val title: String, val items: List<FileItem>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaScreen(
    vm: MainViewModel,
    screen: Screen.Media,
    isHome: Boolean,
    dialogs: FileDialogState,
    snackbar: SnackbarHostState,
    onOpenDrawer: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selection = vm.selection
    val selectionMode = selection.isNotEmpty()
    val selectedItems = {
        if (!screen.recent && screen.filter == MediaFilter.AUDIO) {
            val lib = vm.audioLibrary
            val albumItems = lib?.albums
                ?.filter { it.folder in selection }
                ?.map { FileItem.from(it.folder, countChildren = false).copy(childCount = it.trackCount) }
                ?: emptyList()
            val trackItems = lib?.looseTracks?.filter { it.file in selection } ?: emptyList()
            albumItems + trackItems
        } else {
            vm.mediaItems.filter { it.file in selection }
        }
    }
    var menu by remember { mutableStateOf(false) }
    var newDocDialog by remember { mutableStateOf(false) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val isDefaultHome = vm.homeTab == HomeTab.RECENT

    val pageFilters = remember(screen.recent) {
        if (screen.recent) {
            MediaFilter.entries.filter { it != MediaFilter.FAVORITES }
        } else {
            listOf(
                MediaFilter.FAVORITES,
                MediaFilter.IMAGES,
                MediaFilter.VIDEOS,
                MediaFilter.AUDIO,
                MediaFilter.DOCUMENTS,
                MediaFilter.ARCHIVES,
                MediaFilter.APKS,
            )
        }
    }
    val initialPage = pageFilters.indexOf(screen.filter).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pageFilters.size })
    var lastSettledFilter by remember(screen.recent) { mutableStateOf(screen.filter) }

    // Sync ViewModel ONLY when pager settles (prevents snap-back race during fast swipes)
    LaunchedEffect(pagerState.settledPage, screen.recent) {
        val targetFilter = pageFilters.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
        lastSettledFilter = targetFilter
        if (targetFilter != screen.filter) {
            vm.setMediaFilter(targetFilter)
        }
        pageFilters.getOrNull(pagerState.settledPage - 1)?.let { vm.preloadMedia(it, screen.recent) }
        pageFilters.getOrNull(pagerState.settledPage + 1)?.let { vm.preloadMedia(it, screen.recent) }
    }
    // Only animate pager when screen.filter was changed externally (not from the pager itself)
    LaunchedEffect(screen.filter, screen.recent) {
        if (screen.filter != lastSettledFilter) {
            val idx = pageFilters.indexOf(screen.filter)
            if (idx >= 0 && idx != pagerState.currentPage) {
                lastSettledFilter = screen.filter
                pagerState.animateScrollToPage(idx)
            }
        }
    }

    if (!isHome || selectionMode) {
        BackHandler { vm.back() }
    }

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
                val canPlaySelection = selItems.isNotEmpty() &&
                    ((!screen.recent && screen.filter == MediaFilter.AUDIO) ||
                        selItems.all { !it.isDirectory && it.category == FileCategory.AUDIO })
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
                    inFavoritesView = screen.filter == MediaFilter.FAVORITES,
                    onPlay = if (canPlaySelection) {
                        { vm.playAudioTargets(context, selItems.map { it.file }, titleHint = selItems.singleOrNull()?.name) }
                    } else null,
                    onPlayNext = if (canPlaySelection) {
                        { vm.playNextAudioTargets(selItems.map { it.file }, titleHint = selItems.singleOrNull()?.name) }
                    } else null,
                    onAddToPlaylist = if (canPlaySelection) {
                        { vm.addToPlaylist(selItems.map { it.file }, titleHint = selItems.singleOrNull()?.name) }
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
        val topInsetDp = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else 148.dp
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(layoutDir),
                    end = padding.calculateEndPadding(layoutDir),
                ),
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = !selectionMode,
                modifier = Modifier.fillMaxSize(),
            ) { pageIdx ->
            val activeFilter = pageFilters[pageIdx]
            if (!screen.recent && activeFilter == MediaFilter.AUDIO) {
                val lib = vm.audioLibrary
                Box(Modifier.fillMaxSize()) {
                    when {
                        lib == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        lib.isEmpty -> Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                            EmptyState(
                                Icons.Rounded.History,
                                t("No audio found"),
                                t("Nothing here"),
                            )
                        }
                        else -> AudioLibraryPage(
                            vm = vm,
                            library = lib,
                            selection = selection,
                            selectionMode = selectionMode,
                            topInsetDp = topInsetDp,
                            bottomPadding = padding.calculateBottomPadding(),
                            headerMeasured = headerHeightPx > 0,
                            dialogs = dialogs,
                        )
                    }
                }
                return@HorizontalPager
            }
            val pageItems = vm.cachedMediaFor(activeFilter, screen.recent)
                ?: if (activeFilter == screen.filter) vm.mediaItems else emptyList()
            val pageLoading = (vm.cachedMediaFor(activeFilter, screen.recent) == null) &&
                (activeFilter == screen.filter && vm.mediaLoading || pageItems.isEmpty())
            Box(Modifier.fillMaxSize()) {
            when {
                pageLoading && pageItems.isEmpty() ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                pageItems.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                    EmptyState(
                        Icons.Rounded.History,
                        when {
                            activeFilter == MediaFilter.FAVORITES -> t("Tap the heart on any photo or file to save it here")
                            screen.recent -> t("Nothing changed in the last 30 days")
                            else -> t("No ${activeFilter.label.lowercase()} found")
                        },
                        if (activeFilter == MediaFilter.FAVORITES) t("No Favourites yet") else t("Nothing here"),
                    )
                }
                else -> {
                    val groups = remember(pageItems, screen.recent) {
                        if (screen.recent) groupByDay(pageItems)
                        else listOf(DayGroup("", pageItems))
                    }

                    val totalEntries = groups.sumOf { (if (it.title.isNotEmpty()) 1 else 0) + it.items.size }
                    val topKey = groups.firstOrNull()?.title to pageItems.firstOrNull()?.path
                    if (vm.recentViewMode == ViewMode.LIST) {
                        val listState = rememberLazyListState()
                        var userScrolled by remember(activeFilter, screen.recent) { mutableStateOf(false) }
                        LaunchedEffect(listState.isScrollInProgress) {
                            if (listState.isScrollInProgress) userScrolled = true
                        }
                        LaunchedEffect(topKey, headerHeightPx > 0) {
                            if (!userScrolled) listState.scrollToItem(0, 0)
                        }
                        val nowPlayingPad = if (vm.hasActiveAudioBar && !selectionMode) 96.dp else 0.dp
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = topInsetDp + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp + nowPlayingPad),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            groups.forEach { group ->
                                if (group.title.isNotEmpty()) item(key = "h_${group.title}") {
                                    Text(
                                        t(group.title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 6.dp),
                                    )
                                }
                                items(group.items, key = { it.path }) { item ->
                                    FileRow(
                                        item = item,
                                        selected = item.file in selection,
                                        selectionMode = selectionMode,
                                        onClick = {
                                            if (selectionMode) vm.toggleSelection(item.file)
                                            else openItem(item, vm, dialogs, context)
                                        },
                                        onLongClick = { vm.toggleSelection(item.file) },
                                        onMore = { dialogs.sheetItem = item },
                                        subtitle = "${formatSize(item.size)}  •  ${formatDate(item.lastModified)}  •  ${item.file.parentFile?.name ?: ""}",
                                        thumbSize = 58.dp,
                                    )
                                }
                            }
                        }
                        Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                            ListFastScrollbar(state = listState, itemCount = totalEntries)
                        }
                    } else if (!screen.recent) {
                        val gridState = rememberLazyGridState()
                        var userScrolled by remember(activeFilter, screen.recent) { mutableStateOf(false) }
                        LaunchedEffect(gridState.isScrollInProgress) {
                            if (gridState.isScrollInProgress) userScrolled = true
                        }
                        LaunchedEffect(topKey, headerHeightPx > 0) {
                            if (!userScrolled) gridState.scrollToItem(0, 0)
                        }
                        val categoryKey = "cat_${activeFilter.name}"
                        val portraitCols = vm.recentColumnsFor(categoryKey)
                        val effectiveCols = effectiveGridColumns(portraitCols)
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pinchToResizeColumns(
                                    columns = portraitCols,
                                    onColumnsChange = { vm.updateRecentSectionColumns(categoryKey, it) },
                                ),
                        ) {
                            val nowPlayingPad = if (vm.hasActiveAudioBar && !selectionMode) 96.dp else 0.dp
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(effectiveCols),
                                state = gridState,
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = topInsetDp + 4.dp,
                                    bottom = padding.calculateBottomPadding() + 24.dp + nowPlayingPad,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(pageItems, key = { it.path }) { item ->
                                    FileTile(
                                        item = item,
                                        selected = item.file in selection,
                                        selectionMode = selectionMode,
                                        onClick = {
                                            if (selectionMode) vm.toggleSelection(item.file)
                                            else openItem(item, vm, dialogs, context)
                                        },
                                        onLongClick = { vm.toggleSelection(item.file) },
                                        modifier = Modifier.animateItem(),
                                        columns = portraitCols,
                                    )
                                }
                            }
                            Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                                GridFastScrollbar(
                                    state = gridState,
                                    itemCount = pageItems.size,
                                    columns = effectiveCols,
                                )
                            }
                        }
                    } else {
                        val listState = rememberLazyListState()
                        var userScrolled by remember(activeFilter, screen.recent) { mutableStateOf(false) }
                        LaunchedEffect(listState.isScrollInProgress) {
                            if (listState.isScrollInProgress) userScrolled = true
                        }
                        LaunchedEffect(topKey, headerHeightPx > 0) {
                            if (!userScrolled) listState.scrollToItem(0, 0)
                        }
                        val groupEffectiveCols = groups.associate { g ->
                            val sec = g.title.ifEmpty { "All" }
                            sec to effectiveGridColumns(vm.recentColumnsFor(sec))
                        }
                        val chunkedGroups = remember(groups, groupEffectiveCols) {
                            groups.map { g ->
                                val sec = g.title.ifEmpty { "All" }
                                val eff = groupEffectiveCols[sec] ?: 3
                                Triple(g, eff, g.items.chunked(eff))
                            }
                        }
                        val keyToSection = remember(chunkedGroups) {
                            buildMap {
                                chunkedGroups.forEach { (g, _, rows) ->
                                    val sec = g.title.ifEmpty { "All" }
                                    if (g.title.isNotEmpty()) put("h_${g.title}", sec)
                                    rows.forEachIndexed { rIdx, _ -> put("r_${sec}_$rIdx", sec) }
                                }
                            }
                        }
                        val totalRows = chunkedGroups.sumOf { (g, _, rows) ->
                            (if (g.title.isNotEmpty()) 1 else 0) + rows.size
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pinchToResizeAtY { pinchY, expand ->
                                    val layoutInfo = listState.layoutInfo
                                    // LazyListItemInfo.offset is relative to content start AFTER contentPadding.top
                                    val contentY = pinchY - layoutInfo.beforeContentPadding
                                    val visible = layoutInfo.visibleItemsInfo
                                    val hit = visible.firstOrNull { info ->
                                        contentY >= info.offset && contentY <= info.offset + info.size
                                    } ?: visible.minByOrNull { info ->
                                        kotlin.math.abs((info.offset + info.size / 2f) - contentY)
                                    }
                                    val sec = hit?.key?.toString()?.let { keyToSection[it] } ?: return@pinchToResizeAtY false
                                    val current = vm.recentColumnsFor(sec)
                                    val next = (if (expand) current - 1 else current + 1).coerceIn(2, 4)
                                    if (next != current) {
                                        vm.updateRecentSectionColumns(sec, next)
                                        true
                                    } else false
                                },
                        ) {
                            val nowPlayingPad = if (vm.hasActiveAudioBar && !selectionMode) 96.dp else 0.dp
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = topInsetDp + 4.dp,
                                    bottom = padding.calculateBottomPadding() + 24.dp + nowPlayingPad,
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                chunkedGroups.forEach { (group, effectiveCols, rows) ->
                                    val sec = group.title.ifEmpty { "All" }
                                    val portraitCols = vm.recentColumnsFor(sec)
                                    if (group.title.isNotEmpty()) {
                                        item(key = "h_${group.title}") {
                                            Text(
                                                t(group.title),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp),
                                            )
                                        }
                                    }
                                    items(
                                        count = rows.size,
                                        key = { rIdx -> "r_${sec}_$rIdx" },
                                    ) { rIdx ->
                                        val rowItems = rows[rIdx]
                                        Row(
                                            Modifier.fillMaxWidth().animateItem(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowItems.forEach { item ->
                                                Box(Modifier.weight(1f)) {
                                                    FileTile(
                                                        item = item,
                                                        selected = item.file in selection,
                                                        selectionMode = selectionMode,
                                                        onClick = {
                                                            if (selectionMode) vm.toggleSelection(item.file)
                                                            else openItem(item, vm, dialogs, context)
                                                        },
                                                        onLongClick = { vm.toggleSelection(item.file) },
                                                        columns = portraitCols,
                                                    )
                                                }
                                            }
                                            repeat(effectiveCols - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                            Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                                ListFastScrollbar(state = listState, itemCount = totalRows)
                            }
                        }
                    }
                }
            }
            }
            }

            // Translucent QuickPic-style floating top bar + pills
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                Column {
                    AnimatedContent(
                        targetState = selectionMode,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "mediaTopBar",
                    ) { selecting ->
                        if (selecting) {
                            SelectionTopBar(
                                count = selection.size,
                                onClose = vm::clearSelection,
                                onToggleSelectAll = vm::toggleSelectAll,
                            )
                        } else {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                                navigationIcon = {
                                    if (isHome) {
                                        IconButton(onClick = onOpenDrawer) {
                                            Icon(Icons.Rounded.Menu, contentDescription = "Open file tree")
                                        }
                                    } else {
                                        IconButton(onClick = { vm.back() }) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                                        }
                                    }
                                },
                                title = {
                                    Text(
                                        when {
                                            isHome -> "Theka"
                                            screen.recent -> t("Recent files")
                                            else -> t(screen.filter.label)
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                },
                                actions = {
                                    val activePageFilter = pageFilters.getOrNull(pagerState.currentPage) ?: screen.filter
                                    if (activePageFilter == MediaFilter.DOCUMENTS) {
                                        IconButton(onClick = { newDocDialog = true }) {
                                            Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = t("New document"))
                                        }
                                    }
                                    if (!isHome) {
                                        IconButton(onClick = vm::goHome) {
                                            Icon(Icons.Rounded.Home, contentDescription = "Home")
                                        }
                                    }
                                    IconButton(onClick = vm::openGlobalSearch) {
                                        Icon(Icons.Rounded.Search, contentDescription = "Search all files")
                                    }
                                    IconButton(onClick = vm::toggleRecentViewMode) {
                                        Icon(
                                            if (vm.recentViewMode == ViewMode.GRID) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                            contentDescription = if (vm.recentViewMode == ViewMode.GRID) "List view" else "Mosaic view",
                                        )
                                    }
                                    if (screen.recent) {
                                        IconButton(onClick = { menu = true }) {
                                            Icon(Icons.Rounded.MoreVert, "Menu")
                                        }
                                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                            DropdownMenuItem(
                                                text = { Text(t(if (isDefaultHome) "Default home page" else "Set as home")) },
                                                leadingIcon = { Icon(if (isDefaultHome) Icons.Rounded.Check else Icons.Rounded.Home, null) },
                                                enabled = !isDefaultHome,
                                                onClick = { vm.chooseHomeTab(HomeTab.RECENT); menu = false },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(t("Settings")) },
                                                leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                                onClick = { vm.openSettings(); menu = false },
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                    if (!selectionMode) {
                        val currentPageFilter = pageFilters.getOrNull(pagerState.currentPage) ?: screen.filter
                        if (screen.recent) {
                            val recentPillsState = rememberLazyListState()
                            val activeChipIdx = pagerState.currentPage + if (isHome) 1 else 0
                            LaunchedEffect(activeChipIdx) {
                                recentPillsState.animateScrollToItem((activeChipIdx - 1).coerceAtLeast(0))
                            }
                            LazyRow(
                                state = recentPillsState,
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 8.dp),
                            ) {
                                if (isHome) {
                                    item {
                                        Surface(
                                            onClick = vm::openGallery,
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                        ) {
                                            Row(
                                                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    Icons.Rounded.PhotoLibrary, null,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    t("Gallery"),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                )
                                            }
                                        }
                                    }
                                }
                                itemsIndexed(pageFilters) { idx, f ->
                                    FilterChip(
                                        selected = f == currentPageFilter,
                                        onClick = { scope.launch { pagerState.animateScrollToPage(idx) } },
                                        label = { Text(t(f.label)) },
                                    )
                                }
                            }
                        } else {
                            CategoryStrip(
                                vm = vm,
                                modifier = Modifier.padding(horizontal = 10.dp),
                                activeFilter = currentPageFilter,
                                activeRecent = false,
                                onSelectCategory = { f ->
                                    val idx = pageFilters.indexOf(f)
                                    if (idx >= 0) scope.launch { pagerState.animateScrollToPage(idx) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (newDocDialog) {
        val docsDir = remember {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        }
        NewDocumentDialog(
            folderLabel = docsDir.name,
            onConfirm = { name, ext ->
                newDocDialog = false
                vm.createDocument(name, ext, targetDir = docsDir)
            },
            onDismiss = { newDocDialog = false },
        )
    }
}

@Composable
private fun AudioLibraryPage(
    vm: MainViewModel,
    library: AudioLibrary,
    selection: Set<File>,
    selectionMode: Boolean,
    topInsetDp: Dp,
    bottomPadding: Dp,
    headerMeasured: Boolean,
    dialogs: FileDialogState,
) {
    val context = LocalContext.current
    val showSectionHeaders = library.albums.isNotEmpty() && library.looseTracks.isNotEmpty()
    val savedPlaylists = vm.savedPlaylists
    val showResumeBanner = vm.useBuiltInAudioPlayer && !vm.hasActiveAudioBar && vm.hasSavedAudioSession
    var renamePlaylistTarget by remember { mutableStateOf<SavedPlaylist?>(null) }
    val topKey = library.albums.firstOrNull()?.folder?.absolutePath ?: library.looseTracks.firstOrNull()?.path

    if (vm.recentViewMode == ViewMode.LIST) {
        val listState = rememberLazyListState()
        var userScrolled by remember { mutableStateOf(false) }
        LaunchedEffect(listState.isScrollInProgress) {
            if (listState.isScrollInProgress) userScrolled = true
        }
        LaunchedEffect(topKey, headerMeasured) {
            if (!userScrolled) listState.scrollToItem(0, 0)
        }
        val totalEntries = library.albums.size + library.looseTracks.size +
            (if (showSectionHeaders) 2 else 0) +
            (if (savedPlaylists.isNotEmpty()) 1 else 0) +
            (if (showResumeBanner) 1 else 0)
        val nowPlayingPad = if (vm.hasActiveAudioBar && !selectionMode) 96.dp else 0.dp
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = topInsetDp + 4.dp, bottom = bottomPadding + 24.dp + nowPlayingPad),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (showResumeBanner) {
                item(key = "resume_banner") {
                    ResumeAudioSessionCard(
                        onResume = vm::resumeSavedAudioSession,
                        onOpenEq = { vm.openAudioPlayer(2) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            if (savedPlaylists.isNotEmpty()) {
                item(key = "saved_playlists_strip") {
                    SavedPlaylistsStrip(
                        playlists = savedPlaylists,
                        onPlay = { vm.loadSavedPlaylist(context, it, autoPlay = true) },
                        onQueue = { vm.loadSavedPlaylist(context, it, autoPlay = false) },
                        onRename = { renamePlaylistTarget = it },
                        onDelete = vm::deleteSavedPlaylist,
                    )
                }
            }
            if (showSectionHeaders || savedPlaylists.isNotEmpty()) {
                if (library.albums.isNotEmpty()) {
                    item(key = "h_albums") {
                        Text(
                            t("Albums"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                }
            }
            items(library.albums, key = { "alb_${it.folder.absolutePath}" }) { album ->
                val isRemovable = remember(album.folder, vm.volumes) {
                    StorageVolumes.volumeFor(album.folder, vm.volumes)?.isRemovable == true
                }
                AudioAlbumRow(
                    album = album,
                    isRemovable = isRemovable,
                    selected = album.folder in selection,
                    selectionMode = selectionMode,
                    onClick = {
                        if (selectionMode) vm.toggleSelection(album.folder)
                        else vm.openFolder(album.folder, galleryMode = false)
                    },
                    onLongClick = { vm.toggleSelection(album.folder) },
                    onPlay = { vm.playAudioTargets(context, listOf(album.folder), titleHint = album.name) },
                    onMore = {
                        dialogs.sheetItem = FileItem.from(album.folder, countChildren = false)
                            .copy(childCount = album.trackCount)
                    },
                )
            }
            if (showSectionHeaders) {
                item(key = "h_tracks") {
                    Text(
                        t("Tracks"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
            }
            items(library.looseTracks, key = { it.path }) { item ->
                FileRow(
                    item = item,
                    selected = item.file in selection,
                    selectionMode = selectionMode,
                    onClick = {
                        if (selectionMode) vm.toggleSelection(item.file)
                        else openItem(item, vm, dialogs, context)
                    },
                    onLongClick = { vm.toggleSelection(item.file) },
                    onMore = { dialogs.sheetItem = item },
                    subtitle = "${formatSize(item.size)}  •  ${formatDate(item.lastModified)}  •  ${item.file.parentFile?.name ?: ""}",
                    thumbSize = 58.dp,
                )
            }
        }
        Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
            ListFastScrollbar(state = listState, itemCount = totalEntries)
        }
    } else {
        val gridState = rememberLazyGridState()
        var userScrolled by remember { mutableStateOf(false) }
        LaunchedEffect(gridState.isScrollInProgress) {
            if (gridState.isScrollInProgress) userScrolled = true
        }
        LaunchedEffect(topKey, headerMeasured) {
            if (!userScrolled) gridState.scrollToItem(0, 0)
        }
        val categoryKey = "cat_AUDIO"
        val portraitCols = vm.recentColumnsFor(categoryKey)
        val effectiveCols = effectiveGridColumns(portraitCols)
        val totalGridItems = library.albums.size + library.looseTracks.size
        Box(
            Modifier
                .fillMaxSize()
                .pinchToResizeColumns(
                    columns = portraitCols,
                    onColumnsChange = { vm.updateRecentSectionColumns(categoryKey, it) },
                ),
        ) {
            val nowPlayingPad = if (vm.hasActiveAudioBar && !selectionMode) 96.dp else 0.dp
            LazyVerticalGrid(
                columns = GridCells.Fixed(effectiveCols),
                state = gridState,
                contentPadding = PaddingValues(
                    start = 10.dp,
                    end = 10.dp,
                    top = topInsetDp + 4.dp,
                    bottom = bottomPadding + 24.dp + nowPlayingPad,
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (showResumeBanner) {
                    item(key = "resume_banner", span = { GridItemSpan(maxLineSpan) }) {
                        ResumeAudioSessionCard(
                            onResume = vm::resumeSavedAudioSession,
                            onOpenEq = { vm.openAudioPlayer(2) },
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                }
                if (savedPlaylists.isNotEmpty()) {
                    item(key = "saved_playlists_strip", span = { GridItemSpan(maxLineSpan) }) {
                        SavedPlaylistsStrip(
                            playlists = savedPlaylists,
                            onPlay = { vm.loadSavedPlaylist(context, it, autoPlay = true) },
                            onQueue = { vm.loadSavedPlaylist(context, it, autoPlay = false) },
                            onRename = { renamePlaylistTarget = it },
                            onDelete = vm::deleteSavedPlaylist,
                        )
                    }
                }
                if ((showSectionHeaders || savedPlaylists.isNotEmpty()) && library.albums.isNotEmpty()) {
                    item(key = "h_albums", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            t("Albums"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp),
                        )
                    }
                }
                items(library.albums, key = { "alb_${it.folder.absolutePath}" }) { album ->
                    val isRemovable = remember(album.folder, vm.volumes) {
                        StorageVolumes.volumeFor(album.folder, vm.volumes)?.isRemovable == true
                    }
                    AudioAlbumTile(
                        album = album,
                        isRemovable = isRemovable,
                        selected = album.folder in selection,
                        selectionMode = selectionMode,
                        columns = portraitCols,
                        onClick = {
                            if (selectionMode) vm.toggleSelection(album.folder)
                            else vm.openFolder(album.folder, galleryMode = false)
                        },
                        onLongClick = { vm.toggleSelection(album.folder) },
                        onPlay = { vm.playAudioTargets(context, listOf(album.folder), titleHint = album.name) },
                        modifier = Modifier.animateItem(),
                    )
                }
                if (showSectionHeaders) {
                    item(key = "h_tracks", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            t("Tracks"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 2.dp),
                        )
                    }
                }
                items(library.looseTracks, key = { it.path }) { item ->
                    FileTile(
                        item = item,
                        selected = item.file in selection,
                        selectionMode = selectionMode,
                        onClick = {
                            if (selectionMode) vm.toggleSelection(item.file)
                            else openItem(item, vm, dialogs, context)
                        },
                        onLongClick = { vm.toggleSelection(item.file) },
                        modifier = Modifier.animateItem(),
                        columns = portraitCols,
                    )
                }
            }
            Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                GridFastScrollbar(
                    state = gridState,
                    itemCount = totalGridItems,
                    columns = effectiveCols,
                )
            }
        }
    }

    renamePlaylistTarget?.let { target ->
        TextInputDialog(
            title = t("Rename playlist"),
            initial = target.name,
            confirmLabel = t("Rename"),
            icon = Icons.Rounded.DriveFileRenameOutline,
            onConfirm = { newName ->
                renamePlaylistTarget = null
                vm.renameSavedPlaylist(target, newName)
            },
            onDismiss = { renamePlaylistTarget = null },
        )
    }
}

@Composable
private fun ResumeAudioSessionCard(
    onResume: () -> Unit,
    onOpenEq: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onResume,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t("Resume last session"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    t("Continue where you left off"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                )
            }
            IconButton(onClick = onOpenEq) {
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = t("Equaliser"),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun SavedPlaylistsStrip(
    playlists: List<SavedPlaylist>,
    onPlay: (SavedPlaylist) -> Unit,
    onQueue: (SavedPlaylist) -> Unit,
    onRename: (SavedPlaylist) -> Unit,
    onDelete: (SavedPlaylist) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(
            t("Playlists"),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 6.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(playlists, key = { it.file.absolutePath }) { pl ->
                var menu by remember { mutableStateOf(false) }
                Surface(
                    onClick = { onPlay(pl) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.width(184.dp),
                ) {
                    Row(
                        Modifier.padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            if (pl.coverThumb != null) {
                                AsyncImage(
                                    model = pl.coverThumb,
                                    contentDescription = pl.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                pl.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                t(if (pl.trackCount == 1) "1 track" else "${pl.trackCount} tracks"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.MoreVert, t("More"), modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(t("Play")) },
                                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                                    onClick = { menu = false; onPlay(pl) },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Add to playlist")) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                                    onClick = { menu = false; onQueue(pl) },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Rename")) },
                                    leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                    onClick = { menu = false; onRename(pl) },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Delete"), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; onDelete(pl) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun albumThumbModel(album: AudioAlbumFolder): LocalThumb? = when {
    album.coverImage != null -> LocalThumb(album.coverImage, isVideo = false, isAudioArt = false)
    album.embeddedArtTrack != null -> LocalThumb(album.embeddedArtTrack, isVideo = false, isAudioArt = true)
    else -> null
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioAlbumTile(
    album: AudioAlbumFolder,
    isRemovable: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    columns: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val corner = if (columns >= 4) 10.dp else if (columns == 3) 14.dp else 18.dp
    val shape = RoundedCornerShape(corner)
    val thumb = remember(album.coverImage, album.embeddedArtTrack) { albumThumbModel(album) }
    val trackText = t(if (album.trackCount == 1) "1 track" else "${album.trackCount} tracks")

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, shape)
                else Modifier,
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CategoryBadge(FileCategory.AUDIO, size = if (columns >= 4) 36.dp else 56.dp)
        }
        if (thumb != null) {
            AsyncImage(
                model = thumb,
                contentDescription = album.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 1-tap Play album button in top-left (always clear of scrollbar & top-right selection checkbox)
        if (!selectionMode) {
            val playSize = when (columns) { 2 -> 36.dp; 3 -> 30.dp; else -> 26.dp }
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(if (columns >= 3) 5.dp else 8.dp)
                    .size(playSize)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = t("Play all"),
                    tint = Color.White,
                    modifier = Modifier.size(playSize * 0.62f),
                )
            }
        }

        val padH = when (columns) { 2 -> 12.dp; 3 -> 8.dp; else -> 6.dp }
        val padV = when (columns) { 2 -> 9.dp; 3 -> 5.dp; else -> 4.dp }
        val titleSize = when (columns) { 2 -> 14.sp; 3 -> 11.sp; else -> 10.sp }
        val countSize = when (columns) { 2 -> 11.sp; else -> 9.5.sp }

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.76f))
                .padding(horizontal = padH, vertical = padV),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (columns >= 4) "${album.name} (${album.trackCount})" else album.name,
                        fontSize = titleSize,
                        lineHeight = titleSize * 1.2f,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (columns < 4) {
                        Text(
                            if (album.parentHint != null && columns == 2) "${album.parentHint} • $trackText" else trackText,
                            fontSize = countSize,
                            lineHeight = countSize * 1.2f,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isRemovable && columns < 4) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.SdCard,
                        contentDescription = "SD card",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(if (columns == 3) 14.dp else 18.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = selectionMode,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioAlbumRow(
    album: AudioAlbumFolder,
    isRemovable: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    onMore: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        label = "albumRowBg",
    )
    val thumb = remember(album.coverImage, album.embeddedArtTrack) { albumThumbModel(album) }
    val trackText = t(if (album.trackCount == 1) "1 track" else "${album.trackCount} tracks")
    val subtitle = buildString {
        append(trackText)
        if (album.parentHint != null) append("  •  ${album.parentHint}")
        append("  •  ${formatDate(album.lastModified)}")
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            CategoryBadge(FileCategory.AUDIO, size = 58.dp)
            if (thumb != null) {
                AsyncImage(
                    model = thumb,
                    contentDescription = album.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    album.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isRemovable) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.SdCard,
                        contentDescription = "SD card",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AnimatedContent(
            targetState = selectionMode,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.85f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.85f)) },
            label = "albumRowTrailing",
        ) { selecting ->
            if (selecting) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPlay) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = t("Play all"),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = onMore) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun groupByDay(items: List<FileItem>): List<DayGroup> {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val today = cal.timeInMillis
    val yesterday = today - DateUtils.DAY_IN_MILLIS
    val week = today - 6 * DateUtils.DAY_IN_MILLIS
    return items.groupBy {
        when {
            it.lastModified >= today -> "Today"
            it.lastModified >= yesterday -> "Yesterday"
            it.lastModified >= week -> "This week"
            else -> "Earlier"
        }
    }.map { (title, list) ->
        DayGroup(title, list)
    }
}
