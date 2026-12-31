package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.HomeSortBy
import dev.daryl.folio.data.HomeTab
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.data.MediaFilter
import dev.daryl.folio.data.MediaFolder
import dev.daryl.folio.data.StorageVolumes
import dev.daryl.folio.data.ViewMode
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.components.FileDialogState
import dev.daryl.folio.ui.components.GridFastScrollbar
import dev.daryl.folio.ui.components.effectiveGridColumns
import dev.daryl.folio.ui.components.formatDate
import dev.daryl.folio.ui.components.pinchToResizeColumns
import dev.daryl.folio.ui.t

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    isHome: Boolean,
    dialogs: FileDialogState,
    snackbar: SnackbarHostState,
    onOpenDrawer: () -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val isDefaultHome = vm.homeTab == HomeTab.GALLERY

    if (!isHome) {
        BackHandler { vm.back() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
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
                isRefreshing = vm.homeLoading,
                onRefresh = vm::refreshHome,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (!vm.homeLoading && vm.mediaFolders.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                        EmptyState(
                            icon = Icons.Rounded.PhotoLibrary,
                            title = t("No photo or video folders found"),
                            message = t("Swipe right or tap ☰ to browse your files"),
                        )
                    }
                } else if (vm.galleryViewMode == ViewMode.LIST) {
                    val nowPlayingPad = if (vm.nowPlaying != null) 96.dp else 0.dp
                    LazyColumn(
                        contentPadding = PaddingValues(top = topInsetDp + 4.dp, bottom = padding.calculateBottomPadding() + 24.dp + nowPlayingPad),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(vm.mediaFolders, key = { it.folder.absolutePath }) { folder ->
                            val isRemovable = remember(folder.folder, vm.volumes) {
                                StorageVolumes.volumeFor(folder.folder, vm.volumes)?.isRemovable == true
                            }
                            MediaFolderRow(
                                folder = folder,
                                isRemovable = isRemovable,
                                onClick = { vm.openFolder(folder.folder, galleryMode = true) },
                                onLongClick = { dialogs.sheetItem = FileItem.from(folder.folder) },
                                onMore = { dialogs.sheetItem = FileItem.from(folder.folder) },
                            )
                        }
                    }
                } else {
                    val gridState = rememberLazyGridState()
                    val effectiveCols = effectiveGridColumns(vm.galleryColumns)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pinchToResizeColumns(
                                columns = vm.galleryColumns,
                                onColumnsChange = vm::updateGalleryColumns,
                            ),
                    ) {
                        val nowPlayingPad = if (vm.nowPlaying != null) 96.dp else 0.dp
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
                            items(vm.mediaFolders, key = { it.folder.absolutePath }) { folder ->
                                val isRemovable = remember(folder.folder, vm.volumes) {
                                    StorageVolumes.volumeFor(folder.folder, vm.volumes)?.isRemovable == true
                                }
                                MediaFolderTile(
                                    folder = folder,
                                    isRemovable = isRemovable,
                                    columns = vm.galleryColumns,
                                    onClick = { vm.openFolder(folder.folder, galleryMode = true) },
                                    onLongClick = { dialogs.sheetItem = FileItem.from(folder.folder) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                        Box(Modifier.fillMaxSize().padding(top = topInsetDp)) {
                            GridFastScrollbar(
                                state = gridState,
                                itemCount = vm.mediaFolders.size,
                                columns = effectiveCols,
                            )
                        }
                    }
                }
            }

            // Translucent QuickPic-style floating top bar + category pills
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        navigationIcon = {
                            if (isHome) {
                                IconButton(onClick = onOpenDrawer) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "Open file tree")
                                }
                            } else {
                                IconButton(onClick = { vm.back() }) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                }
                            }
                        },
                        title = { Text(if (isHome) "Theka" else t("Gallery"), fontWeight = FontWeight.SemiBold) },
                        actions = {
                            if (!isHome) {
                                IconButton(onClick = vm::goHome) {
                                    Icon(Icons.Rounded.Home, contentDescription = "Home")
                                }
                            }
                            IconButton(onClick = vm::openGlobalSearch) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search all files")
                            }
                            IconButton(onClick = vm::toggleGalleryViewMode) {
                                Icon(
                                    if (vm.galleryViewMode == ViewMode.GRID) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                    contentDescription = if (vm.galleryViewMode == ViewMode.GRID) "List view" else "Mosaic view",
                                )
                            }
                            IconButton(onClick = { sortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort folders")
                            }
                            DropdownMenu(sortMenu, onDismissRequest = { sortMenu = false }) {
                                val order = vm.homeSortOrder
                                listOf(
                                    HomeSortBy.DATE to "Date modified",
                                    HomeSortBy.NAME to "Name",
                                    HomeSortBy.COUNT to "Item count",
                                ).forEach { (by, label) ->
                                    DropdownMenuItem(
                                        text = { Text(t(label)) },
                                        leadingIcon = { RadioButton(selected = order.by == by, onClick = null) },
                                        onClick = {
                                            val asc = if (order.by == by) order.ascending else by == HomeSortBy.NAME
                                            vm.updateHomeSort(order.copy(by = by, ascending = asc))
                                            sortMenu = false
                                        },
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(t("Ascending")) },
                                    leadingIcon = { Checkbox(order.ascending, onCheckedChange = null) },
                                    onClick = {
                                        vm.updateHomeSort(order.copy(ascending = !order.ascending))
                                        sortMenu = false
                                    },
                                )
                            }
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Menu") }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(t(if (isDefaultHome) "Default home page" else "Set as home")) },
                                    leadingIcon = { Icon(if (isDefaultHome) Icons.Rounded.Check else Icons.Rounded.Home, null) },
                                    enabled = !isDefaultHome,
                                    onClick = { vm.chooseHomeTab(HomeTab.GALLERY); menu = false },
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Photos & videos only")) },
                                    leadingIcon = { Checkbox(vm.galleryMediaOnly, onCheckedChange = null) },
                                    onClick = { vm.toggleGalleryMediaOnly(); menu = false },
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(t("Settings")) },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                    onClick = { vm.openSettings(); menu = false },
                                )
                            }
                        },
                    )
                    CategoryStrip(vm, Modifier.padding(horizontal = 10.dp))
                }
            }
        }
    }
}

@Composable
internal fun CategoryStrip(
    vm: MainViewModel,
    modifier: Modifier = Modifier,
    activeFilter: MediaFilter? = null,
    activeRecent: Boolean = false,
    onSelectCategory: ((MediaFilter) -> Unit)? = null,
) {
    val chips = listOf(
        Triple("Recent", Icons.Rounded.History, activeRecent) to { vm.openMedia(MediaFilter.MEDIA, recent = true) },
        Triple("Favourites", Icons.Rounded.Favorite, !activeRecent && activeFilter == MediaFilter.FAVORITES) to {
            onSelectCategory?.invoke(MediaFilter.FAVORITES) ?: vm.openMedia(MediaFilter.FAVORITES, recent = false)
        },
        Triple("Images", Icons.Rounded.Image, !activeRecent && activeFilter == MediaFilter.IMAGES) to {
            onSelectCategory?.invoke(MediaFilter.IMAGES) ?: vm.openMedia(MediaFilter.IMAGES, recent = false)
        },
        Triple("Videos", Icons.Rounded.Movie, !activeRecent && activeFilter == MediaFilter.VIDEOS) to {
            onSelectCategory?.invoke(MediaFilter.VIDEOS) ?: vm.openMedia(MediaFilter.VIDEOS, recent = false)
        },
        Triple("Audio", Icons.Rounded.MusicNote, !activeRecent && activeFilter == MediaFilter.AUDIO) to {
            onSelectCategory?.invoke(MediaFilter.AUDIO) ?: vm.openMedia(MediaFilter.AUDIO, recent = false)
        },
        Triple("Docs", Icons.Rounded.Description, !activeRecent && activeFilter == MediaFilter.DOCUMENTS) to {
            onSelectCategory?.invoke(MediaFilter.DOCUMENTS) ?: vm.openMedia(MediaFilter.DOCUMENTS, recent = false)
        },
        Triple("Archives", Icons.Rounded.FolderZip, !activeRecent && activeFilter == MediaFilter.ARCHIVES) to {
            onSelectCategory?.invoke(MediaFilter.ARCHIVES) ?: vm.openMedia(MediaFilter.ARCHIVES, recent = false)
        },
        Triple("APKs", Icons.Rounded.Android, !activeRecent && activeFilter == MediaFilter.APKS) to {
            onSelectCategory?.invoke(MediaFilter.APKS) ?: vm.openMedia(MediaFilter.APKS, recent = false)
        },
    )
    val listState = rememberLazyListState()
    val activeIdx = chips.indexOfFirst { it.first.third }
    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0) {
            listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
        }
    }
    LazyRow(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(chips) { (meta, onClick) ->
            val (label, icon, selected) = meta
            CategoryChip(label, icon, selected, onClick)
        }
    }
}

@Composable
private fun CategoryChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val container = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = container,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon, null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                t(label),
                style = MaterialTheme.typography.labelMedium,
                color = content,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaFolderRow(
    folder: MediaFolder,
    isRemovable: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = LocalThumb(
                    folder.latestFile.file,
                    folder.latestFile.category == FileCategory.VIDEO,
                    folder.latestFile.lastModified,
                    folder.latestFile.size,
                ),
                contentDescription = folder.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    folder.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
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
                "${if (folder.count == 1) "1 item" else "${folder.count} items"}  •  ${formatDate(folder.lastModified)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onMore != null) {
            IconButton(onClick = onMore) {
                Icon(Icons.Rounded.MoreVert, "More", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaFolderTile(
    folder: MediaFolder,
    isRemovable: Boolean,
    columns: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val corner = when (columns) {
        2 -> 18.dp
        3 -> 14.dp
        else -> 11.dp
    }
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        AsyncImage(
            model = LocalThumb(
                folder.latestFile.file,
                folder.latestFile.category == FileCategory.VIDEO,
                folder.latestFile.lastModified,
                folder.latestFile.size,
            ),
            contentDescription = folder.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (folder.latestFile.category == FileCategory.VIDEO) {
            val badgeSize = if (columns >= 4) 20.dp else if (columns == 3) 24.dp else 28.dp
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (columns >= 3) 5.dp else 8.dp)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "Video",
                    tint = Color.White,
                    modifier = Modifier.size(badgeSize * 0.65f),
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
                        if (columns >= 4) "${folder.name} (${folder.count})" else folder.name,
                        fontSize = titleSize,
                        lineHeight = titleSize * 1.2f,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (columns < 4) {
                        Text(
                            if (folder.count == 1) "1 item" else "${folder.count} items",
                            fontSize = countSize,
                            lineHeight = countSize * 1.2f,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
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
    }
}
