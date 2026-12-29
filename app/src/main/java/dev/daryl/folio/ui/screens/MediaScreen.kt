package dev.daryl.folio.ui.screens

import android.os.Environment
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.HomeTab
import dev.daryl.folio.data.MediaFilter
import dev.daryl.folio.data.ViewMode
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.DestinationRequest
import dev.daryl.folio.ui.components.FileDialogState
import dev.daryl.folio.ui.components.FileRow
import dev.daryl.folio.ui.components.FileTile
import dev.daryl.folio.ui.components.GridFastScrollbar
import dev.daryl.folio.ui.components.ListFastScrollbar
import dev.daryl.folio.ui.components.NewDocumentDialog
import dev.daryl.folio.ui.components.SelectionBottomBar
import dev.daryl.folio.ui.components.SelectionTopBar
import dev.daryl.folio.ui.components.effectiveGridColumns
import dev.daryl.folio.ui.components.formatDate
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.components.openItem
import dev.daryl.folio.ui.components.pinchToResizeAtY
import dev.daryl.folio.ui.components.pinchToResizeColumns
import dev.daryl.folio.ui.t
import java.util.Calendar

private data class DayGroup(val title: String, val items: List<FileItem>, val largeTiles: Boolean)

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
    val selectedItems = { vm.mediaItems.filter { it.file in selection } }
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
                val allFav = selection.isNotEmpty() && selection.all { it.absolutePath in vm.favorites }
                SelectionBottomBar(
                    onCopy = { dialogs.destinationRequest = DestinationRequest(selection.toList(), move = false) },
                    onCut = { dialogs.destinationRequest = DestinationRequest(selection.toList(), move = true) },
                    onDelete = { dialogs.deleteItems = selItems },
                    onShare = { FileIntents.share(context, selection.toList()) },
                    onMoveToVault = { vm.moveToVault(selection.toList()) },
                    onCompress = { dialogs.compressItems = selItems },
                    onRename = selItems.singleOrNull()?.let { item -> { dialogs.renameItem = item } },
                    onBatchRename = if (selection.size > 1) { { dialogs.batchRenameItems = selItems } } else null,
                    onFavorite = { vm.toggleFavorites(selection.toList()) },
                    allFavorites = allFav,
                    inFavoritesView = screen.filter == MediaFilter.FAVORITES,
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
                    val groups = if (screen.recent) groupByDay(pageItems)
                    else listOf(DayGroup("", pageItems, largeTiles = false))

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
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = topInsetDp + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp),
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
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(effectiveCols),
                                state = gridState,
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = topInsetDp + 4.dp,
                                    bottom = padding.calculateBottomPadding() + 24.dp,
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
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = topInsetDp + 4.dp,
                                    bottom = padding.calculateBottomPadding() + 24.dp,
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
                                            Icon(Icons.Rounded.NoteAdd, contentDescription = t("New document"))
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
                                items(pageFilters.indices.toList()) { idx ->
                                    val f = pageFilters[idx]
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
        DayGroup(title, list, largeTiles = title == "Today" || title == "Yesterday")
    }
}
