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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.daryl.folio.data.CategoryFolder
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.FolderMediaCategory
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.data.MediaQueries
import dev.daryl.folio.data.NaturalOrder
import dev.daryl.folio.data.StorageVolumeInfo
import dev.daryl.folio.data.StorageVolumes
import dev.daryl.folio.ui.I18n
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private enum class FolderFilterTab { ALL, SHOWN, EXCLUDED }
private enum class FolderRulePickerMode { EXCLUDE, INCLUDE }

private data class IndexedFolder(
    val categoryFolder: CategoryFolder,
    val dirKey: String,
    val volumeRoot: File?,
    val volumeRootKey: String,
    val relativeSegments: List<String>,
    val isRemovable: Boolean,
)

private data class FolderTreeNode(
    val folder: File,
    val dirKey: String,
    val displayName: String,
    val relativePath: String,
    val isRemovable: Boolean,
    val direct: IndexedFolder?,
    val children: List<FolderTreeNode>,
    val leaves: List<IndexedFolder>,
    val coverFile: FileItem?,
    val totalCount: Int,
    val directCount: Int,
    val categoryCounts: Map<FolderMediaCategory, Int>,
    val lastModified: Long,
) {
    val hasSubfolders: Boolean get() = children.isNotEmpty()
    val subfolderCount: Int get() = if (direct != null) leaves.size - 1 else leaves.size
    val primaryCategory: FolderMediaCategory
        get() = categoryCounts.maxByOrNull { it.value }?.key ?: FolderMediaCategory.PHOTOS_VIDEOS
}

private data class EvaluatedNode(
    val node: FolderTreeNode,
    val isChecked: Boolean,
    val allShown: Boolean,
    val allExcluded: Boolean,
    val shownLeafCount: Int,
    val excludedLeafCount: Int,
    val excludedByParentName: String?,
    val isExplicitlyIncluded: Boolean,
)

private fun categoryIcon(category: FolderMediaCategory) = when (category) {
    FolderMediaCategory.PHOTOS_VIDEOS -> Icons.Rounded.PhotoLibrary
    FolderMediaCategory.AUDIO -> Icons.Rounded.MusicNote
    FolderMediaCategory.DOCUMENTS -> Icons.Rounded.Description
    FolderMediaCategory.ARCHIVES -> Icons.Rounded.FolderZip
    FolderMediaCategory.APKS -> Icons.Rounded.Android
}

private data class ResolvedRule(
    val rawPath: String,
    val dirKey: String,
    val displayName: String,
    val displayPath: String,
    val isInclude: Boolean,
)

private data class PickerTreeNode(
    val file: File,
    val depth: Int,
    val isExpanded: Boolean,
    val hasSubfolders: Boolean,
)

private fun formatFolderLocation(dir: File, volumes: List<StorageVolumeInfo>): String {
    val vol = StorageVolumes.volumeFor(dir, volumes)
    if (vol == null) return dir.absolutePath
    val rootPath = vol.root.absolutePath
    return when {
        dir.absolutePath == rootPath -> vol.name
        dir.absolutePath.startsWith("$rootPath/") ->
            "${vol.name} / ${dir.absolutePath.removePrefix("$rootPath/").replace("/", " / ")}"
        else -> dir.absolutePath
    }
}

private fun formatParentLocation(dir: File, volumes: List<StorageVolumeInfo>): String {
    val parent = dir.parentFile ?: return dir.absolutePath
    val vol = StorageVolumes.volumeFor(parent, volumes) ?: return parent.absolutePath
    val rootPath = vol.root.absolutePath
    if (parent.absolutePath == rootPath) return vol.name
    if (!parent.absolutePath.startsWith("$rootPath/")) return parent.absolutePath
    val parts = parent.absolutePath.removePrefix("$rootPath/").split("/").filter { it.isNotEmpty() }
    val prefix = if (vol.isRemovable) "${vol.name} / " else ""
    return when {
        parts.isEmpty() -> vol.name
        parts.size <= 3 -> prefix + parts.joinToString(" / ")
        else -> "$prefix${parts.first()} / … / ${parts.takeLast(2).joinToString(" / ")}"
    }
}

private fun buildFolderTree(
    indexedFolders: List<IndexedFolder>,
    selectedCategory: FolderMediaCategory?,
    volumes: List<StorageVolumeInfo>,
): List<FolderTreeNode> {
    val filtered = if (selectedCategory == null) {
        indexedFolders
    } else {
        indexedFolders.filter { (it.categoryFolder.categoryCounts[selectedCategory] ?: 0) > 0 }
    }
    if (filtered.isEmpty()) return emptyList()

    class TrieNode(
        val folder: File,
        val dirKey: String,
        val name: String,
        val isRemovable: Boolean,
        var direct: IndexedFolder? = null,
        val children: LinkedHashMap<String, TrieNode> = LinkedHashMap(),
    )

    val result = ArrayList<FolderTreeNode>()

    fun materialize(start: TrieNode, rootKey: String): FolderTreeNode {
        // Collapse single-child intermediate pass-through folders (e.g. Android/media/com.whatsapp/WhatsApp/Media)
        var cur = start
        var compacted = false
        while (cur.direct == null && cur.children.size == 1) {
            cur = cur.children.values.first()
            compacted = true
        }

        val builtChildren = cur.children.values
            .map { materialize(it, rootKey) }
            .sortedByDescending { it.lastModified }

        val leaves = ArrayList<IndexedFolder>()
        cur.direct?.let { leaves.add(it) }
        for (child in builtChildren) leaves.addAll(child.leaves)

        val catCounts = HashMap<FolderMediaCategory, Int>(4)
        var totalCount = 0
        var bestLm = 0L
        var bestCover: FileItem? = null
        var bestCoverLm = -1L

        for (leaf in leaves) {
            val cf = leaf.categoryFolder
            if (cf.lastModified > bestLm) bestLm = cf.lastModified
            for ((cat, cnt) in cf.categoryCounts) {
                catCounts[cat] = (catCounts[cat] ?: 0) + cnt
            }
            totalCount += selectedCategory?.let { cf.categoryCounts[it] ?: 0 } ?: cf.totalCount
            val cov = cf.coverFile
            if (cov != null && cov.lastModified > bestCoverLm) {
                bestCover = cov
                bestCoverLm = cov.lastModified
            }
        }

        val directCount = cur.direct?.categoryFolder?.let { cf ->
            selectedCategory?.let { cf.categoryCounts[it] ?: 0 } ?: cf.totalCount
        } ?: 0

        // Prefix generic compacted folder names like "Media" or "Files" with their parent (e.g. "WhatsApp / Media")
        val parentFile = cur.folder.parentFile
        val parentKey = parentFile?.absolutePath?.trimEnd('/')?.lowercase(Locale.ROOT)
        val isGenericName = cur.name.equals("media", ignoreCase = true) ||
            cur.name.equals("files", ignoreCase = true)
        val (displayName, displayPath) = if (
            compacted && isGenericName && parentFile != null &&
            parentKey != null && parentKey != rootKey && parentFile.name.isNotEmpty()
        ) {
            "${parentFile.name} / ${cur.name}" to formatParentLocation(parentFile, volumes)
        } else {
            cur.name to formatParentLocation(cur.folder, volumes)
        }

        return FolderTreeNode(
            folder = cur.folder,
            dirKey = cur.dirKey,
            displayName = displayName,
            relativePath = displayPath,
            isRemovable = cur.isRemovable,
            direct = cur.direct,
            children = builtChildren,
            leaves = leaves,
            coverFile = bestCover,
            totalCount = totalCount,
            directCount = directCount,
            categoryCounts = catCounts,
            lastModified = bestLm,
        )
    }

    val byVolume = filtered.groupBy { it.volumeRootKey }
    for ((rootKey, group) in byVolume) {
        val sample = group.first()
        val volRoot = sample.volumeRoot
        val topChildren = LinkedHashMap<String, TrieNode>()

        for (idx in group) {
            if (volRoot == null || idx.relativeSegments.isEmpty()) {
                val cf = idx.categoryFolder
                val count = selectedCategory?.let { cf.categoryCounts[it] ?: 0 } ?: cf.totalCount
                result += FolderTreeNode(
                    folder = cf.folder,
                    dirKey = idx.dirKey,
                    displayName = cf.name,
                    relativePath = formatParentLocation(cf.folder, volumes),
                    isRemovable = idx.isRemovable,
                    direct = idx,
                    children = emptyList(),
                    leaves = listOf(idx),
                    coverFile = cf.coverFile,
                    totalCount = count,
                    directCount = count,
                    categoryCounts = cf.categoryCounts,
                    lastModified = cf.lastModified,
                )
                continue
            }

            var curFile = volRoot
            var curKey = rootKey
            var curMap = topChildren
            var lastNode: TrieNode? = null
            for (seg in idx.relativeSegments) {
                curFile = File(curFile, seg)
                val segLower = seg.lowercase(Locale.ROOT)
                curKey = if (curKey == "/") "/$segLower" else "$curKey/$segLower"
                val node = curMap.getOrPut(segLower) {
                    TrieNode(curFile, curKey, seg, idx.isRemovable)
                }
                curMap = node.children
                lastNode = node
            }
            if (lastNode != null) {
                lastNode.direct = idx
            }
        }

        for (topChild in topChildren.values) {
            result += materialize(topChild, rootKey)
        }
    }

    return result.sortedByDescending { it.lastModified }
}

private fun flattenTreeNodes(roots: List<FolderTreeNode>): List<FolderTreeNode> {
    val out = ArrayList<FolderTreeNode>()
    fun walk(nodes: List<FolderTreeNode>) {
        for (n in nodes) {
            out += n
            if (n.children.isNotEmpty()) walk(n.children)
        }
    }
    walk(roots)
    return out
}

private fun evaluateNode(
    node: FolderTreeNode,
    excludedKeys: Set<String>,
    includedKeys: Set<String>,
    excludedRules: List<ResolvedRule>,
): EvaluatedNode {
    val selfExcluded = MediaQueries.isExcludedByRules(node.dirKey, excludedKeys, includedKeys)
    var shownLeaves = 0
    for (leaf in node.leaves) {
        if (!MediaQueries.isExcludedByRules(leaf.dirKey, excludedKeys, includedKeys)) {
            shownLeaves++
        }
    }
    val excludedLeaves = node.leaves.size - shownLeaves
    val allShown = excludedLeaves == 0
    val allExcluded = shownLeaves == 0
    val isChecked = when {
        allShown -> true
        allExcluded -> false
        else -> !selfExcluded
    }
    val directExc = node.dirKey in excludedKeys
    val parentRule = if (selfExcluded && !directExc) {
        excludedRules
            .filter { it.dirKey != node.dirKey && MediaQueries.matchesRule(node.dirKey, it.dirKey) }
            .maxByOrNull { it.dirKey.length }
    } else null

    return EvaluatedNode(
        node = node,
        isChecked = isChecked,
        allShown = allShown,
        allExcluded = allExcluded,
        shownLeafCount = shownLeaves,
        excludedLeafCount = excludedLeaves,
        excludedByParentName = parentRule?.displayName,
        isExplicitlyIncluded = node.dirKey in includedKeys,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageFoldersScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    var pickerMode by remember { mutableStateOf<FolderRulePickerMode?>(null) }
    var filterTab by remember { mutableStateOf(FolderFilterTab.ALL) }
    var selectedCategory by remember { mutableStateOf<FolderMediaCategory?>(null) }
    var drillPath by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }

    var indexedFolders by remember { mutableStateOf<List<IndexedFolder>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var excludedRules by remember { mutableStateOf<List<ResolvedRule>>(emptyList()) }
    var includedRules by remember { mutableStateOf<List<ResolvedRule>>(emptyList()) }

    // Reload detected folders across all categories when included folders or visibility toggles change
    LaunchedEffect(vm.includedGalleryFolders, vm.showHidden, vm.volumes) {
        loading = true
        val folders = vm.loadAllManageableFolders()
        val vols = vm.volumes
        indexedFolders = withContext(Dispatchers.IO) {
            val canonVolRoots = vols.associateWith { vol ->
                val canonRoot = MediaQueries.canonicalDir(vol.root)
                canonRoot to MediaQueries.dirKey(canonRoot)
            }
            folders.map { cf ->
                val dirKey = MediaQueries.dirKey(cf.folder)
                val vol = StorageVolumes.volumeFor(cf.folder, vols)
                val (volRoot, volRootKey) = vol?.let { canonVolRoots[it] } ?: (null to "")
                val relSegments = if (volRoot != null) {
                    val rootPath = volRoot.absolutePath.trimEnd('/')
                    val folderPath = cf.folder.absolutePath.trimEnd('/')
                    when {
                        folderPath == rootPath -> emptyList()
                        folderPath.startsWith("$rootPath/") ->
                            folderPath.removePrefix("$rootPath/").split("/").filter { it.isNotEmpty() }
                        else -> emptyList()
                    }
                } else emptyList()
                IndexedFolder(
                    categoryFolder = cf,
                    dirKey = dirKey,
                    volumeRoot = volRoot,
                    volumeRootKey = volRootKey,
                    relativeSegments = relSegments,
                    isRemovable = vol?.isRemovable == true,
                )
            }
        }
        loading = false
    }

    // Resolve saved rule paths on IO so checklist switch toggles update instantaneously without main-thread I/O
    LaunchedEffect(vm.hiddenGalleryFolders, vm.includedGalleryFolders, vm.volumes) {
        val vols = vm.volumes
        val (exc, inc) = withContext(Dispatchers.IO) {
            val excList = vm.hiddenGalleryFolders.map { raw ->
                val file = MediaQueries.canonicalDir(File(raw))
                ResolvedRule(
                    rawPath = raw,
                    dirKey = MediaQueries.dirKey(file),
                    displayName = file.name.ifEmpty { raw },
                    displayPath = formatFolderLocation(file, vols),
                    isInclude = false,
                )
            }.sortedWith(compareBy(NaturalOrder) { it.displayName })

            val incList = vm.includedGalleryFolders.map { raw ->
                val file = MediaQueries.canonicalDir(File(raw))
                ResolvedRule(
                    rawPath = raw,
                    dirKey = MediaQueries.dirKey(file),
                    displayName = file.name.ifEmpty { raw },
                    displayPath = formatFolderLocation(file, vols),
                    isInclude = true,
                )
            }.sortedWith(compareBy(NaturalOrder) { it.displayName })

            excList to incList
        }
        excludedRules = exc
        includedRules = inc
    }

    val excludedKeySet by remember(excludedRules) {
        derivedStateOf { excludedRules.mapTo(HashSet(excludedRules.size)) { it.dirKey } }
    }
    val includedKeySet by remember(includedRules) {
        derivedStateOf { includedRules.mapTo(HashSet(includedRules.size)) { it.dirKey } }
    }

    // Full unfiltered tree (for stable Folder rules filtering and category counts)
    val allCategoriesTree by remember(indexedFolders, vm.volumes) {
        derivedStateOf { buildFolderTree(indexedFolders, null, vm.volumes) }
    }

    val categoryTopCounts by remember(indexedFolders, vm.volumes) {
        derivedStateOf {
            FolderMediaCategory.entries.associateWith { cat ->
                buildFolderTree(indexedFolders, cat, vm.volumes).size
            }
        }
    }

    val activeTreeRoots by remember(indexedFolders, selectedCategory, vm.volumes) {
        derivedStateOf {
            if (selectedCategory == null) allCategoriesTree
            else buildFolderTree(indexedFolders, selectedCategory, vm.volumes)
        }
    }

    // Resolve drill-down trail from drillPath against activeTreeRoots
    val drillTrail by remember(activeTreeRoots, drillPath) {
        derivedStateOf {
            val trail = ArrayList<FolderTreeNode>(drillPath.size)
            var currentList = activeTreeRoots
            for (key in drillPath) {
                val match = currentList.firstOrNull { it.dirKey == key } ?: break
                trail += match
                currentList = match.children
            }
            trail
        }
    }

    val currentParentNode = drillTrail.lastOrNull()
    val currentParentEvaluated by remember(currentParentNode, excludedRules, includedRules) {
        derivedStateOf {
            currentParentNode?.let { evaluateNode(it, excludedKeySet, includedKeySet, excludedRules) }
        }
    }

    // Show excluded rules not represented in the detected tree (e.g. empty/non-category folders) plus all explicit include rules
    val customRules by remember(allCategoriesTree, excludedRules, includedRules) {
        derivedStateOf {
            val allTreeKeys = flattenTreeNodes(allCategoriesTree).mapTo(HashSet()) { it.dirKey }
            val extraExcluded = excludedRules.filter { rule -> rule.dirKey !in allTreeKeys }
            extraExcluded + includedRules
        }
    }

    val isSearching = searchQuery.isNotBlank()

    val currentLevelEvaluated by remember(
        activeTreeRoots,
        currentParentNode,
        isSearching,
        searchQuery,
        excludedRules,
        includedRules,
    ) {
        derivedStateOf {
            val excKeys = excludedKeySet
            val incKeys = includedKeySet
            val sourceNodes = if (isSearching) {
                val q = searchQuery.trim().lowercase(Locale.ROOT)
                flattenTreeNodes(activeTreeRoots).filter { node ->
                    node.displayName.lowercase(Locale.ROOT).contains(q) ||
                        node.folder.absolutePath.lowercase(Locale.ROOT).contains(q)
                }
            } else {
                currentParentNode?.children ?: activeTreeRoots
            }
            sourceNodes.map { evaluateNode(it, excKeys, incKeys, excludedRules) }
        }
    }

    val shownCount by remember(currentLevelEvaluated) {
        derivedStateOf { currentLevelEvaluated.count { !it.allExcluded } }
    }
    val excludedCount by remember(currentLevelEvaluated) {
        derivedStateOf { currentLevelEvaluated.count { !it.allShown } }
    }

    val visibleNodes by remember(currentLevelEvaluated, filterTab) {
        derivedStateOf {
            currentLevelEvaluated.filter { eval ->
                when (filterTab) {
                    FolderFilterTab.ALL -> true
                    FolderFilterTab.SHOWN -> !eval.allExcluded
                    FolderFilterTab.EXCLUDED -> !eval.allShown
                }
            }
        }
    }

    fun openNodeInTree(target: FolderTreeNode) {
        if (!target.hasSubfolders) return
        if (isSearching) {
            // Find path from activeTreeRoots to target
            fun findPath(nodes: List<FolderTreeNode>, acc: List<String>): List<String>? {
                for (n in nodes) {
                    val next = acc + n.dirKey
                    if (n.dirKey == target.dirKey) return next
                    if (n.children.isNotEmpty()) {
                        findPath(n.children, next)?.let { return it }
                    }
                }
                return null
            }
            val found = findPath(activeTreeRoots, emptyList())
            if (found != null) {
                searchQuery = ""
                searchActive = false
                drillPath = found
            }
        } else {
            drillPath = drillTrail.map { it.dirKey } + target.dirKey
        }
    }

    val activePicker = pickerMode
    if (activePicker != null) {
        FolderRulePickerScreen(
            vm = vm,
            mode = activePicker,
            excludedKeys = excludedKeySet,
            includedKeys = includedKeySet,
            snackbar = snackbar,
            onBack = { pickerMode = null },
            onPick = { dir ->
                pickerMode = null
                if (activePicker == FolderRulePickerMode.EXCLUDE) {
                    vm.addExcludedFolder(dir)
                } else {
                    vm.addIncludedFolder(dir)
                }
            },
        )
        return
    }

    fun handleBack() {
        when {
            searchActive -> {
                searchActive = false
                searchQuery = ""
            }
            drillTrail.isNotEmpty() -> {
                drillPath = drillTrail.dropLast(1).map { it.dirKey }
            }
            else -> vm.back()
        }
    }

    BackHandler { handleBack() }

    val hasAnyRules = vm.hiddenGalleryFolders.isNotEmpty() || vm.includedGalleryFolders.isNotEmpty()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { handleBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Back"))
                    }
                },
                title = {
                    Text(
                        currentParentNode?.displayName ?: t("Manage folders"),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = {
                        searchActive = !searchActive
                        if (!searchActive) searchQuery = ""
                    }) {
                        Icon(
                            if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = t("Search"),
                        )
                    }
                    if (hasAnyRules) {
                        TextButton(onClick = { showResetConfirm = true }) {
                            Text(t("Reset"))
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 28.dp,
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (searchActive) {
                item(key = "search_box") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text(t("Filter folders…")) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(20.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, t("Clear"), Modifier.size(18.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (drillTrail.isEmpty() && !isSearching) {
                // Explanation banner
                item(key = "info_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 1.dp).size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                t("Excluded folders are hidden from Gallery, Recent and category tabs, but remain accessible in the file tree drawer. Included folders also scan hidden or .nomedia directories."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Quick action buttons: + Exclude folder / + Include folder
                item(key = "action_buttons") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { pickerMode = FolderRulePickerMode.EXCLUDE },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(t("Exclude folder"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = { pickerMode = FolderRulePickerMode.INCLUDE },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Visibility, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(t("Include folder"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Custom rules (non-detected exclusions & explicit include rules)
                if (customRules.isNotEmpty()) {
                    item(key = "custom_rules_header") {
                        Text(
                            t("Folder rules"),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    item(key = "custom_rules_card") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(vertical = 4.dp)) {
                                customRules.forEachIndexed { index, rule ->
                                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp))
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (rule.isInclude) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.errorContainer,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                if (rule.isInclude) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                                contentDescription = null,
                                                tint = if (rule.isInclude) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    rule.displayName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                RulePill(
                                                    text = t(if (rule.isInclude) "Included" else "Excluded"),
                                                    isInclude = rule.isInclude,
                                                )
                                            }
                                            Text(
                                                rule.displayPath,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (rule.isInclude) vm.removeIncludedRule(rule.rawPath)
                                                else vm.removeExcludedRule(rule.rawPath)
                                            },
                                        ) {
                                            Icon(
                                                Icons.Rounded.Close,
                                                contentDescription = t("Remove"),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Breadcrumb bar + master parent toggle when drilled inside a parent folder
            if (drillTrail.isNotEmpty() && !isSearching) {
                item(key = "breadcrumbs") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            t("All folders"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { drillPath = emptyList() }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                        drillTrail.forEachIndexed { idx, crumb ->
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            val isLast = idx == drillTrail.lastIndex
                            Text(
                                crumb.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isLast) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isLast) {
                                        drillPath = drillTrail.take(idx + 1).map { it.dirKey }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                currentParentEvaluated?.let { parentEval ->
                    item(key = "parent_master_card") {
                        FolderNodeRow(
                            eval = parentEval,
                            selectedCategory = selectedCategory,
                            isParentHeader = true,
                            onOpen = null,
                            onToggle = { include ->
                                vm.setChecklistFolderIncluded(parentEval.node.folder, include)
                            },
                        )
                    }
                }
            }

            // Detected folders checklist section header & filter chips
            item(key = "checklist_header") {
                Column(Modifier.padding(top = 4.dp)) {
                    Text(
                        if (drillTrail.isEmpty() || isSearching) t("Detected folders") else t("Subfolders"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                    )
                    if (drillTrail.isEmpty()) {
                        // Category filter row (Photos & Videos, Audio, Docs, Archives, APKs)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = {
                                    selectedCategory = null
                                    drillPath = emptyList()
                                },
                                label = { Text(t("All categories")) },
                            )
                            FolderMediaCategory.entries.forEach { cat ->
                                val count = categoryTopCounts[cat] ?: 0
                                if (count > 0 || selectedCategory == cat) {
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = {
                                            selectedCategory = if (selectedCategory == cat) null else cat
                                            drillPath = emptyList()
                                        },
                                        leadingIcon = {
                                            Icon(categoryIcon(cat), null, Modifier.size(16.dp))
                                        },
                                        label = { Text("${t(cat.label)} ($count)") },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    // Status filter row (All / Shown / Excluded)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = filterTab == FolderFilterTab.ALL,
                            onClick = { filterTab = FolderFilterTab.ALL },
                            label = { Text(t("All (${currentLevelEvaluated.size})")) },
                        )
                        FilterChip(
                            selected = filterTab == FolderFilterTab.SHOWN,
                            onClick = { filterTab = FolderFilterTab.SHOWN },
                            label = { Text(t("Shown ($shownCount)")) },
                        )
                        FilterChip(
                            selected = filterTab == FolderFilterTab.EXCLUDED,
                            onClick = { filterTab = FolderFilterTab.EXCLUDED },
                            label = { Text(t("Excluded ($excludedCount)")) },
                        )
                    }
                }
            }

            if (loading && indexedFolders.isEmpty()) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (visibleNodes.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                when {
                                    isSearching -> t("No results")
                                    filterTab == FolderFilterTab.EXCLUDED -> t("No excluded folders")
                                    filterTab == FolderFilterTab.SHOWN -> t("No shown folders")
                                    else -> t("No folders found")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(visibleNodes, key = { it.node.dirKey }) { eval ->
                    FolderNodeRow(
                        eval = eval,
                        selectedCategory = selectedCategory,
                        isParentHeader = false,
                        onOpen = if (eval.node.hasSubfolders) ({ openNodeInTree(eval.node) }) else null,
                        onToggle = { include ->
                            vm.setChecklistFolderIncluded(eval.node.folder, include)
                        },
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(t("Reset folder filters?")) },
            text = { Text(t("All excluded and included folder rules will be cleared.")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        vm.resetFolderFilters()
                    },
                ) { Text(t("Reset")) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text(t("Cancel")) }
            },
        )
    }
}

@Composable
private fun RulePill(text: String, isInclude: Boolean) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isInclude) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (isInclude) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onErrorContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun FolderNodeRow(
    eval: EvaluatedNode,
    selectedCategory: FolderMediaCategory?,
    isParentHeader: Boolean,
    onOpen: (() -> Unit)?,
    onToggle: (Boolean) -> Unit,
) {
    val node = eval.node
    val countText = t(if (node.totalCount == 1) "1 item" else "${node.totalCount} items")
    val cover = node.coverFile?.takeIf { selectedCategory == null || selectedCategory == FolderMediaCategory.PHOTOS_VIDEOS }
    val iconCategory = selectedCategory ?: node.primaryCategory
    val spanish = I18n.isSpanish(LocalConfiguration.current.locales.get(0))

    val metaLine = remember(node, selectedCategory, isParentHeader, countText, spanish) {
        val parts = ArrayList<String>(3)
        if (isParentHeader && node.directCount > 0) {
            val directStr = if (node.directCount == 1) "1 direct file" else "${node.directCount} direct files"
            parts += I18n.tr(spanish, directStr)
        }
        if (node.hasSubfolders) {
            val subCount = node.subfolderCount
            val subStr = if (subCount == 1) "1 subfolder" else "$subCount subfolders"
            parts += I18n.tr(spanish, subStr)
        }
        parts += countText
        if (selectedCategory == null) {
            val cats = node.categoryCounts.entries
                .filter { it.value > 0 }
                .sortedByDescending { it.value }
                .joinToString(", ") { I18n.tr(spanish, it.key.label) }
            if (cats.isNotEmpty()) parts += cats
        }
        parts.joinToString(" • ")
    }

    val badge: Pair<String, Boolean>? = when {
        eval.allExcluded && eval.excludedByParentName != null ->
            t("Excluded via ${eval.excludedByParentName}") to false
        eval.allExcluded ->
            t("Excluded") to false
        !eval.allShown && eval.isChecked ->
            t("${eval.excludedLeafCount} excluded") to false
        !eval.allShown && !eval.isChecked ->
            t("${eval.shownLeafCount} included") to true
        eval.isExplicitlyIncluded ->
            t("Included") to true
        else -> null
    }

    val bgColor = if (isParentHeader) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (onOpen == null) Modifier.clickable { onToggle(!eval.isChecked) }
                else Modifier,
            ),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left body: drills into subfolders if present, otherwise part of the row toggle
            Row(
                Modifier
                    .weight(1f)
                    .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (cover != null) MaterialTheme.colorScheme.surfaceContainerHigh
                            else MaterialTheme.colorScheme.secondaryContainer,
                        )
                        .alpha(if (eval.allExcluded) 0.45f else 1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (cover != null) {
                        AsyncImage(
                            model = LocalThumb(
                                cover.file,
                                cover.category == FileCategory.VIDEO,
                                cover.lastModified,
                                cover.size,
                            ),
                            contentDescription = node.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            categoryIcon(iconCategory),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isParentHeader) t("All of ${node.displayName}") else node.displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isParentHeader) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (eval.allExcluded) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (node.isRemovable) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.SdCard,
                                contentDescription = "SD card",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Text(
                        node.relativePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (badge != null) {
                        Spacer(Modifier.height(3.dp))
                        RulePill(text = badge.first, isInclude = badge.second)
                    }
                }
                if (onOpen != null) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp).size(20.dp),
                    )
                }
            }
            if (onOpen != null) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
            Box(Modifier.padding(start = 10.dp, end = 12.dp)) {
                Switch(
                    checked = eval.isChecked,
                    onCheckedChange = onToggle,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderRulePickerScreen(
    vm: MainViewModel,
    mode: FolderRulePickerMode,
    excludedKeys: Set<String>,
    includedKeys: Set<String>,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onPick: (File) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val volumes = vm.volumes
    var showHiddenInPicker by remember(mode) {
        mutableStateOf(vm.showHidden || mode == FolderRulePickerMode.INCLUDE)
    }

    var selectedVolumePath by remember(volumes) {
        mutableStateOf(volumes.firstOrNull()?.root?.absolutePath)
    }
    val activeVolume = volumes.firstOrNull { it.root.absolutePath == selectedVolumePath }
        ?: volumes.firstOrNull()

    var selectedDir by remember(volumes) {
        mutableStateOf(volumes.firstOrNull()?.root)
    }

    val childrenCache = remember(selectedVolumePath, showHiddenInPicker) {
        mutableStateMapOf<String, List<File>>()
    }
    val hasSubfoldersCache = remember(selectedVolumePath, showHiddenInPicker) {
        mutableStateMapOf<String, Boolean>()
    }
    val expanded = remember(selectedVolumePath) {
        mutableStateMapOf<String, Boolean>()
    }

    suspend fun loadSubfolders(dir: File): List<File> = withContext(Dispatchers.IO) {
        dir.listFiles()
            ?.asSequence()
            ?.filter { it.isDirectory && (showHiddenInPicker || !it.name.startsWith(".")) }
            ?.sortedWith(compareBy(NaturalOrder) { it.name })
            ?.toList()
            ?: emptyList()
    }

    suspend fun probeChildren(folders: List<File>) = withContext(Dispatchers.IO) {
        folders.forEach { folder ->
            if (!hasSubfoldersCache.containsKey(folder.absolutePath)) {
                val hasSub = folder.listFiles()?.any {
                    it.isDirectory && (showHiddenInPicker || !it.name.startsWith("."))
                } == true
                hasSubfoldersCache[folder.absolutePath] = hasSub
            }
        }
    }

    LaunchedEffect(activeVolume?.root?.absolutePath, showHiddenInPicker) {
        val root = activeVolume?.root ?: return@LaunchedEffect
        val top = loadSubfolders(root)
        childrenCache[root.absolutePath] = top
        probeChildren(top)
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
                        add(PickerTreeNode(kid, depth, isExp, hasSub))
                        if (isExp) walk(kid, depth + 1)
                    }
                }
                walk(root, 0)
            }
        }
    }

    BackHandler { onBack() }

    val chosen = selectedDir
    val locationLabel = chosen?.let { formatFolderLocation(it, volumes) } ?: ""
    val isExclude = mode == FolderRulePickerMode.EXCLUDE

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
                            t(if (isExclude) "Exclude folder" else "Include folder"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            t(
                                if (isExclude) "Hides this folder and its subfolders"
                                else "Includes folder even if hidden or .nomedia",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                // Volume switcher + Show hidden folders toggle
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (volumes.size > 1) {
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
                    FilterChip(
                        selected = showHiddenInPicker,
                        onClick = { showHiddenInPicker = !showHiddenInPicker },
                        leadingIcon = {
                            Icon(
                                if (showHiddenInPicker) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(t("Show hidden folders")) },
                    )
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
                            val nodeKey = node.file.absolutePath.trimEnd('/').lowercase(Locale.ROOT)
                            val ruleState = remember(nodeKey, excludedKeys, includedKeys) {
                                MediaQueries.evaluateRule(nodeKey, excludedKeys, includedKeys)
                            }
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
                                if (ruleState != null) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        if (ruleState) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = null,
                                        tint = if (ruleState) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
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

            // Floating bottom confirm card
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
                            onClick = onBack,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(t("Cancel"))
                        }
                        Button(
                            enabled = chosen != null,
                            onClick = { chosen?.let(onPick) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                if (isExclude) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                t(if (isExclude) "Exclude this folder" else "Include this folder"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
