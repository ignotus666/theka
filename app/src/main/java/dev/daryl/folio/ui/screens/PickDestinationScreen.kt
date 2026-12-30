package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.NaturalOrder
import dev.daryl.folio.data.StorageVolumeInfo
import dev.daryl.folio.data.StorageVolumes
import dev.daryl.folio.data.ViewMode
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.GridFastScrollbar
import dev.daryl.folio.ui.components.effectiveGridColumns
import dev.daryl.folio.ui.components.pinchToResizeColumns
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class DestinationPickerMode {
    GALLERY,
    DIRECTORY,
    NEW_FOLDER,
}

private data class DestTreeNode(
    val file: File,
    val depth: Int,
    val isExpanded: Boolean,
    val hasSubfolders: Boolean,
)

private fun formatDestLocation(dir: File, volume: StorageVolumeInfo?): String {
    if (volume == null) return dir.absolutePath
    val rootPath = volume.root.absolutePath
    return when {
        dir.absolutePath == rootPath -> volume.name
        dir.absolutePath.startsWith("$rootPath/") ->
            "${volume.name} / ${dir.absolutePath.removePrefix("$rootPath/").replace("/", " / ")}"
        else -> dir.absolutePath
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDestinationScreen(
    vm: MainViewModel,
    screen: Screen.PickDestination,
    snackbar: SnackbarHostState,
) {
    var mode by remember { mutableStateOf(DestinationPickerMode.GALLERY) }
    var namingTarget by remember { mutableStateOf<Pair<File, String>?>(null) }

    LaunchedEffect(Unit) {
        if (vm.mediaFolders.isEmpty()) vm.refreshHome()
    }

    BackHandler {
        if (mode != DestinationPickerMode.GALLERY) {
            mode = DestinationPickerMode.GALLERY
        } else {
            vm.back()
        }
    }

    when (mode) {
        DestinationPickerMode.GALLERY -> GalleryDestinationView(
            vm = vm,
            screen = screen,
            snackbar = snackbar,
            onChooseDirectory = { mode = DestinationPickerMode.DIRECTORY },
            onNewFolder = { mode = DestinationPickerMode.NEW_FOLDER },
            onPickFolder = { dir -> vm.copyOrMoveTo(screen.files, dir, screen.move) },
            onCancel = { vm.back() },
        )

        DestinationPickerMode.DIRECTORY, DestinationPickerMode.NEW_FOLDER -> DirectoryTreeDestinationView(
            vm = vm,
            screen = screen,
            createOnly = mode == DestinationPickerMode.NEW_FOLDER,
            snackbar = snackbar,
            onBack = { mode = DestinationPickerMode.GALLERY },
            onPickFolder = { dir -> vm.copyOrMoveTo(screen.files, dir, screen.move) },
            onRequestNewFolder = { dir, label -> namingTarget = dir to label },
            onCancel = { vm.back() },
        )
    }

    namingTarget?.let { (parentDir, locationLabel) ->
        NewFolderNameDialog(
            parentDir = parentDir,
            locationLabel = locationLabel,
            onConfirm = { name ->
                namingTarget = null
                vm.createFolderAndCopyOrMove(screen.files, parentDir, name, screen.move)
            },
            onDismiss = { namingTarget = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GalleryDestinationView(
    vm: MainViewModel,
    screen: Screen.PickDestination,
    snackbar: SnackbarHostState,
    onChooseDirectory: () -> Unit,
    onNewFolder: () -> Unit,
    onPickFolder: (File) -> Unit,
    onCancel: () -> Unit,
) {
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val count = screen.files.size
    val titleText = t("${if (screen.move) "Move" else "Copy"} $count item${if (count == 1) "" else "s"} to…")
    val subtitleText = t(if (screen.move) "Tap a folder to move here" else "Tap a folder to copy here")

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
            if (!vm.homeLoading && vm.mediaFolders.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(top = topInsetDp, bottom = 96.dp)) {
                    EmptyState(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = t("No photo or video folders found"),
                        message = t("Use Choose directory or New folder below"),
                    )
                }
            } else if (vm.galleryViewMode == ViewMode.LIST) {
                LazyColumn(
                    contentPadding = PaddingValues(
                        top = topInsetDp + 4.dp,
                        bottom = padding.calculateBottomPadding() + 96.dp,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(vm.mediaFolders, key = { it.folder.absolutePath }) { folder ->
                        val isRemovable = remember(folder.folder, vm.volumes) {
                            StorageVolumes.volumeFor(folder.folder, vm.volumes)?.isRemovable == true
                        }
                        MediaFolderRow(
                            folder = folder,
                            isRemovable = isRemovable,
                            onClick = { onPickFolder(folder.folder) },
                            onLongClick = { onPickFolder(folder.folder) },
                            onMore = null,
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
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(effectiveCols),
                        state = gridState,
                        contentPadding = PaddingValues(
                            start = 10.dp,
                            end = 10.dp,
                            top = topInsetDp + 4.dp,
                            bottom = padding.calculateBottomPadding() + 96.dp,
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
                                onClick = { onPickFolder(folder.folder) },
                                onLongClick = { onPickFolder(folder.folder) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                    Box(Modifier.fillMaxSize().padding(top = topInsetDp, bottom = 88.dp)) {
                        GridFastScrollbar(
                            state = gridState,
                            itemCount = vm.mediaFolders.size,
                            columns = effectiveCols,
                        )
                    }
                }
            }

            // Translucent floating top bar
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, t("Cancel"))
                        }
                    },
                    title = {
                        Column {
                            Text(
                                titleText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                subtitleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = vm::toggleGalleryViewMode) {
                            Icon(
                                if (vm.galleryViewMode == ViewMode.GRID) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = if (vm.galleryViewMode == ViewMode.GRID) "List view" else "Mosaic view",
                            )
                        }
                    },
                )
            }

            // Floating bottom action bar: Choose directory, New folder, Cancel
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(
                        onClick = onChooseDirectory,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("Choose directory"), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onNewFolder,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("New folder"), maxLines = 1)
                    }
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, t("Cancel"))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DirectoryTreeDestinationView(
    vm: MainViewModel,
    screen: Screen.PickDestination,
    createOnly: Boolean,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onPickFolder: (File) -> Unit,
    onRequestNewFolder: (parentDir: File, locationLabel: String) -> Unit,
    onCancel: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val volumes = vm.volumes
    val currentDir = vm.currentDir
    val showHidden = vm.showHidden

    val initialVolume = remember(volumes, currentDir) {
        currentDir?.let { StorageVolumes.volumeFor(it, volumes) } ?: volumes.firstOrNull()
    }
    var selectedVolumePath by remember(volumes) {
        mutableStateOf(initialVolume?.root?.absolutePath)
    }
    val activeVolume = volumes.firstOrNull { it.root.absolutePath == selectedVolumePath }
        ?: volumes.firstOrNull()

    var selectedDir by remember(volumes) {
        val root = initialVolume?.root
        val initial = if (root != null && currentDir != null && currentDir.isDirectory &&
            (currentDir.absolutePath == root.absolutePath ||
                currentDir.absolutePath.startsWith(root.absolutePath + File.separator))
        ) currentDir else root
        mutableStateOf(initial)
    }

    val recentDirs = remember(vm.recentDestinations) {
        vm.recentDestinations.map { File(it) }.filter { it.isDirectory }
    }
    val pinnedDirs = remember(vm.pinnedFolders) {
        vm.pinnedFolders.map { File(it) }.filter { it.isDirectory }
    }

    val childrenCache = remember(selectedVolumePath, showHidden) {
        mutableStateMapOf<String, List<File>>()
    }
    val hasSubfoldersCache = remember(selectedVolumePath, showHidden) {
        mutableStateMapOf<String, Boolean>()
    }
    val expanded = remember(selectedVolumePath) {
        mutableStateMapOf<String, Boolean>()
    }

    suspend fun loadSubfolders(dir: File): List<File> = withContext(Dispatchers.IO) {
        dir.listFiles()
            ?.asSequence()
            ?.filter { it.isDirectory && (showHidden || !it.name.startsWith(".")) }
            ?.sortedWith(compareBy(NaturalOrder) { it.name })
            ?.toList()
            ?: emptyList()
    }

    suspend fun probeChildren(folders: List<File>) = withContext(Dispatchers.IO) {
        folders.forEach { folder ->
            if (!hasSubfoldersCache.containsKey(folder.absolutePath)) {
                val hasSub = folder.listFiles()?.any {
                    it.isDirectory && (showHidden || !it.name.startsWith("."))
                } == true
                hasSubfoldersCache[folder.absolutePath] = hasSub
            }
        }
    }

    suspend fun expandAncestorsOf(target: File, root: File) {
        if (!target.absolutePath.startsWith(root.absolutePath + File.separator)) return
        val ancestors = mutableListOf<File>()
        var p = target.parentFile
        while (p != null && p.absolutePath != root.absolutePath &&
            p.absolutePath.startsWith(root.absolutePath + File.separator)
        ) {
            ancestors.add(0, p)
            p = p.parentFile
        }
        for (anc in ancestors) {
            expanded[anc.absolutePath] = true
            val subs = loadSubfolders(anc)
            childrenCache[anc.absolutePath] = subs
            probeChildren(subs)
        }
    }

    LaunchedEffect(activeVolume?.root?.absolutePath, showHidden) {
        val root = activeVolume?.root ?: return@LaunchedEffect
        val top = loadSubfolders(root)
        childrenCache[root.absolutePath] = top
        probeChildren(top)
        val cur = selectedDir
        if (cur != null && cur.absolutePath.startsWith(root.absolutePath + File.separator)) {
            expandAncestorsOf(cur, root)
        }
    }

    fun selectShortcutFolder(dir: File) {
        val vol = StorageVolumes.volumeFor(dir, volumes)
        if (vol != null && vol.root.absolutePath != selectedVolumePath) {
            selectedVolumePath = vol.root.absolutePath
            selectedDir = dir
        } else {
            selectedDir = dir
            val root = activeVolume?.root
            if (root != null) {
                scope.launch { expandAncestorsOf(dir, root) }
            }
        }
    }

    fun toggleExpand(folder: File) {
        val path = folder.absolutePath
        if (expanded[path] == true) {
            expanded[path] = false
        } else {
            expanded[path] = true
            if (!childrenCache.containsKey(path)) {
                scope.launch {
                    val subs = loadSubfolders(folder)
                    childrenCache[path] = subs
                    probeChildren(subs)
                }
            }
        }
    }

    val visibleNodes by remember(activeVolume, childrenCache, expanded, hasSubfoldersCache) {
        derivedStateOf {
            val root = activeVolume?.root ?: return@derivedStateOf emptyList()
            buildList {
                fun walk(parent: File, depth: Int) {
                    val kids = childrenCache[parent.absolutePath] ?: return
                    for (kid in kids) {
                        val path = kid.absolutePath
                        val isExp = expanded[path] == true
                        val hasSub = hasSubfoldersCache[path] ?: true
                        add(DestTreeNode(kid, depth, isExp, hasSub))
                        if (isExp) walk(kid, depth + 1)
                    }
                }
                walk(root, 0)
            }
        }
    }

    val count = screen.files.size
    val chosen = selectedDir
    val chosenVolume = chosen?.let { StorageVolumes.volumeFor(it, volumes) } ?: activeVolume
    val locationLabel = chosen?.let { formatDestLocation(it, chosenVolume) } ?: ""

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Back"))
                    }
                },
                title = {
                    Column {
                        Text(
                            t(if (createOnly) "Create new folder" else "Choose directory"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (createOnly) t("Choose where to create it")
                            else t("${if (screen.move) "Move" else "Copy"} $count item${if (count == 1) "" else "s"}"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (!createOnly && chosen != null) {
                        IconButton(onClick = { onRequestNewFolder(chosen, locationLabel) }) {
                            Icon(Icons.Rounded.CreateNewFolder, t("New folder"))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(Modifier.fillMaxSize()) {
                // Volume switcher when SD card / USB is present
                if (volumes.size > 1) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        volumes.forEach { volume ->
                            val isVolSelected = volume.root.absolutePath == activeVolume?.root?.absolutePath
                            val icon = when {
                                volume.isUsb -> Icons.Rounded.Usb
                                volume.isRemovable -> Icons.Rounded.SdCard
                                else -> Icons.Rounded.PhoneAndroid
                            }
                            FilterChip(
                                selected = isVolSelected,
                                onClick = {
                                    selectedVolumePath = volume.root.absolutePath
                                    selectedDir = volume.root
                                },
                                leadingIcon = { Icon(icon, null, modifier = Modifier.size(18.dp)) },
                                label = { Text(volume.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }

                // Recent & Pinned quick chips inside Choose directory
                if (!createOnly && (recentDirs.isNotEmpty() || pinnedDirs.isNotEmpty())) {
                    val shortcuts = remember(recentDirs, pinnedDirs) {
                        val seen = HashSet<String>()
                        buildList {
                            recentDirs.forEach { d ->
                                if (seen.add(d.absolutePath)) add(d to true)
                            }
                            pinnedDirs.forEach { d ->
                                if (seen.add(d.absolutePath)) add(d to false)
                            }
                        }
                    }
                    Text(
                        t("Recent & Pinned"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 18.dp, top = 4.dp, bottom = 2.dp),
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        shortcuts.forEach { (dir, isRecent) ->
                            val isChipSel = chosen?.absolutePath == dir.absolutePath
                            FilterChip(
                                selected = isChipSel,
                                onClick = { selectShortcutFolder(dir) },
                                leadingIcon = {
                                    Icon(
                                        if (isRecent) Icons.Rounded.History else Icons.Rounded.PushPin,
                                        null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        dir.name.ifEmpty { dir.absolutePath },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }

                HorizontalDivider(Modifier.padding(top = 4.dp))

                if (activeVolume != null) {
                    val rootSelected = chosen?.absolutePath == activeVolume.root.absolutePath
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (rootSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .clickable { selectedDir = activeVolume.root }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.FolderOpen,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${activeVolume.name} (${t("root")})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (rootSelected) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (rootSelected) {
                            Icon(
                                Icons.Rounded.Check,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 124.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        items(visibleNodes, key = { it.file.absolutePath }) { node ->
                            val isSelected = chosen?.absolutePath == node.file.absolutePath
                            val indent = (node.depth.coerceAtMost(6) * 16).dp
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 1.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                    .clickable {
                                        if (isSelected && node.hasSubfolders) {
                                            toggleExpand(node.file)
                                        } else {
                                            selectedDir = node.file
                                        }
                                    }
                                    .padding(start = 4.dp + indent, end = 12.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (node.hasSubfolders) {
                                    IconButton(
                                        onClick = { toggleExpand(node.file) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            if (node.isExpanded) Icons.Rounded.KeyboardArrowDown
                                            else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = if (node.isExpanded) "Collapse" else "Expand",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    Box(Modifier.size(32.dp))
                                }
                                Icon(
                                    if (node.isExpanded || isSelected) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    node.file.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSelected) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Rounded.Check,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating bottom action card with selected path + Move/Copy/Create here + Cancel
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        locationLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp, start = 2.dp),
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(t("Cancel"))
                        }
                        Spacer(Modifier.weight(1f))
                        if (createOnly) {
                            Button(
                                enabled = chosen != null,
                                onClick = { if (chosen != null) onRequestNewFolder(chosen, locationLabel) },
                            ) {
                                Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(t("Create here"))
                            }
                        } else {
                            FilledTonalButton(
                                enabled = chosen != null,
                                onClick = { if (chosen != null) onRequestNewFolder(chosen, locationLabel) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                            }
                            Button(
                                enabled = chosen != null,
                                onClick = { if (chosen != null) onPickFolder(chosen) },
                            ) {
                                Icon(
                                    if (screen.move) Icons.AutoMirrored.Rounded.DriveFileMove else Icons.Rounded.ContentCopy,
                                    null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(t(if (screen.move) "Move here" else "Copy here"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewFolderNameDialog(
    parentDir: File,
    locationLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val trimmed = name.trim()
    val errorText = when {
        trimmed.isEmpty() -> null
        trimmed.contains('/') || trimmed == "." || trimmed == ".." -> t("Invalid name")
        File(parentDir, trimmed).exists() -> t("Folder already exists")
        else -> null
    }
    val canCreate = trimmed.isNotEmpty() && errorText == null
    val submit = { if (canCreate) onConfirm(trimmed) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.CreateNewFolder, null) },
        title = { Text(t("New folder")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${t("Location")}: $locationLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    isError = errorText != null,
                    placeholder = { Text(t("Folder name")) },
                    supportingText = errorText?.let { err -> { Text(err) } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = canCreate, onClick = submit) { Text(t("Create")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("Cancel")) }
        },
    )
}
