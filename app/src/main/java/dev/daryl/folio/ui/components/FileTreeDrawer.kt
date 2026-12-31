package dev.daryl.folio.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.NaturalOrder
import dev.daryl.folio.data.StorageVolumeInfo
import dev.daryl.folio.data.StorageVolumes
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class TreeNode(
    val file: File,
    val depth: Int,
    val isExpanded: Boolean,
    val hasSubfolders: Boolean,
)

@Composable
fun FileTreeDrawer(
    volumes: List<StorageVolumeInfo>,
    pinnedFolders: List<String>,
    currentDir: File?,
    showHidden: Boolean,
    onSelectFolder: (File, StorageVolumeInfo?) -> Unit,
    onUnpinFolder: (String) -> Unit,
    onOpenVault: () -> Unit,
    onOpenWifiTransfer: () -> Unit,
    onOpenFtpServer: () -> Unit,
    onOpenBluetoothTransfer: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenCleaner: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    // Default to the volume containing currentDir, or the primary volume
    val initialVolume = remember(volumes, currentDir) {
        currentDir?.let { StorageVolumes.volumeFor(it, volumes) } ?: volumes.firstOrNull()
    }
    var selectedVolumePath by remember(volumes) {
        mutableStateOf(initialVolume?.root?.absolutePath)
    }
    val activeVolume = volumes.firstOrNull { it.root.absolutePath == selectedVolumePath }
        ?: volumes.firstOrNull()

    // Cache of directory path -> sorted child folders
    val childrenCache = remember(selectedVolumePath, showHidden) {
        mutableStateMapOf<String, List<File>>()
    }
    // Cache of directory path -> whether it contains at least one subfolder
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

    LaunchedEffect(activeVolume?.root?.absolutePath, showHidden) {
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
                        add(TreeNode(kid, depth, isExp, hasSub))
                        if (isExp) walk(kid, depth + 1)
                    }
                }
                walk(root, 0)
            }
        }
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val storageAndTools: @Composable () -> Unit = {
        Text(
            t("Storage"),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 20.dp, top = if (isLandscape) 10.dp else 16.dp, bottom = 8.dp),
        )

        // Volume selector cards at the top of the drawer
        Column(
            Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            volumes.forEach { volume ->
                val isSelected = volume.root.absolutePath == activeVolume?.root?.absolutePath
                val icon = when {
                    volume.isUsb -> Icons.Rounded.Usb
                    volume.isRemovable -> Icons.Rounded.SdCard
                    else -> Icons.Rounded.PhoneAndroid
                }
                Surface(
                    onClick = { selectedVolumePath = volume.root.absolutePath },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            icon, null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                volume.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { volume.usedFraction },
                                strokeCap = StrokeCap.Round,
                                modifier = Modifier.fillMaxWidth().height(4.dp),
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "${formatSize(volume.freeBytes)} free of ${formatSize(volume.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        // Quick tools row: Safe Vault, Wi-Fi/FTP, Trash, Storage Cleaner, Settings
        Column(
            Modifier.padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DrawerToolRow(Icons.Rounded.Lock, t("Safe Vault"), highlighted = true, onClick = onOpenVault)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DrawerMiniTile(Icons.Rounded.WifiTethering, t("Wi-Fi"), Modifier.weight(1f), onOpenWifiTransfer)
                DrawerMiniTile(Icons.Rounded.Lan, t("FTP"), Modifier.weight(1f), onOpenFtpServer)
                DrawerMiniTile(Icons.Rounded.Bluetooth, t("Bluetooth"), Modifier.weight(1f), onOpenBluetoothTransfer)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DrawerMiniTile(Icons.Rounded.DeleteOutline, t("Bin"), Modifier.weight(1f), onOpenTrash)
                DrawerMiniTile(Icons.Rounded.CleaningServices, t("Cleaner"), Modifier.weight(1f), onOpenCleaner)
                DrawerMiniTile(Icons.Rounded.Settings, t("Settings"), Modifier.weight(1f), onOpenSettings)
            }
        }

        if (pinnedFolders.isNotEmpty()) {
            Text(
                t("Pinned"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp),
            )
            pinnedFolders.forEach { path ->
                val folder = File(path)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectFolder(folder, null) }
                        .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        folder.name.ifEmpty { path },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onUnpinFolder(path) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Unpin", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }

    val folderTree: @Composable (Modifier) -> Unit = { mod ->
        Column(mod) {
            if (activeVolume != null) {
                val rootSelected = currentDir?.absolutePath == activeVolume.root.absolutePath
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (rootSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .clickable { onSelectFolder(activeVolume.root, activeVolume) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.FolderOpen, null,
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
                    )
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(visibleNodes, key = { it.file.absolutePath }) { node ->
                        val isCurrent = currentDir?.absolutePath == node.file.absolutePath
                        val indent = (node.depth.coerceAtMost(6) * 16).dp
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 1.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                .clickable { onSelectFolder(node.file, activeVolume) }
                                .padding(start = 4.dp + indent, end = 10.dp, top = 4.dp, bottom = 4.dp),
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
                                if (node.isExpanded || isCurrent) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = if (isCurrent) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                node.file.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrent) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    ModalDrawerSheet(
        modifier = if (isLandscape) {
            Modifier.fillMaxWidth(0.76f).widthIn(max = 580.dp).fillMaxHeight()
        } else {
            Modifier.width(312.dp).fillMaxHeight()
        },
    ) {
        if (isLandscape) {
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Column(
                    Modifier
                        .width(268.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 16.dp),
                ) {
                    storageAndTools()
                }
                VerticalDivider()
                folderTree(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp))
            }
        } else {
            Column(Modifier.fillMaxHeight().statusBarsPadding()) {
                storageAndTools()
                HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 4.dp))
                folderTree(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DrawerToolRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon, null,
                tint = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun DrawerMiniTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
