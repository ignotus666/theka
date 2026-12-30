package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.StorageAnalyzer
import dev.daryl.folio.data.StorageReport
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.components.FileDialogState
import dev.daryl.folio.ui.t
import dev.daryl.folio.ui.components.FileRow
import dev.daryl.folio.ui.components.formatDate
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.components.openItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageAnalyzerScreen(vm: MainViewModel, dialogs: FileDialogState, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<StorageReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var tab by remember { mutableIntStateOf(0) } // 0=Folders, 1=Large files, 2=Duplicates
    var refreshNonce by remember { mutableIntStateOf(0) }

    BackHandler { vm.back() }

    LaunchedEffect(refreshNonce) {
        loading = true
        report = withContext(Dispatchers.IO) {
            runCatching { StorageAnalyzer.analyze(vm.volumes.map { it.root }) }.getOrNull()
        }
        loading = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    },
                    title = { Text(t("Storage analyzer"), fontWeight = FontWeight.SemiBold) },
                    actions = {
                        IconButton(onClick = { refreshNonce++ }) {
                            Icon(Icons.Rounded.Refresh, "Rescan")
                        }
                    },
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Folders", "Large (>50 MB)", "Duplicates").forEachIndexed { i, label ->
                        FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(label) })
                    }
                }
            }
        },
    ) { padding ->
        val r = report
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading || r == null -> Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(t("Scanning storage…"), style = MaterialTheme.typography.bodyMedium)
                }
                tab == 0 -> {
                    val maxBytes = r.largestFolders.firstOrNull()?.second?.coerceAtLeast(1L) ?: 1L
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(r.largestFolders, key = { it.first.absolutePath }) { (folder, bytes) ->
                            Surface(
                                onClick = { vm.openFolder(folder) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row {
                                            Text(folder.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(formatSize(bytes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { (bytes.toFloat() / maxBytes).coerceIn(0.02f, 1f) },
                                            strokeCap = StrokeCap.Round,
                                            modifier = Modifier.fillMaxWidth().height(6.dp),
                                            gapSize = 0.dp,
                                            drawStopIndicator = {},
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                tab == 1 -> {
                    if (r.largeFiles.isEmpty()) {
                        EmptyState(Icons.Rounded.CleaningServices, "No files larger than 50 MB found", "Looking clean")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(r.largeFiles, key = { it.path }) { item ->
                                FileRow(
                                    item = item,
                                    selected = false,
                                    selectionMode = false,
                                    onClick = { openItem(item, vm, dialogs, context) },
                                    onLongClick = { dialogs.sheetItem = item },
                                    onMore = { dialogs.sheetItem = item },
                                    subtitle = "${formatSize(item.size)}  •  ${item.file.parentFile?.name ?: ""}  •  ${formatDate(item.lastModified)}",
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (r.duplicateGroups.isEmpty()) {
                        EmptyState(Icons.Rounded.CleaningServices, "No duplicate files found", "No duplicates")
                    } else {
                        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(t("${r.duplicateGroups.size} duplicate groups"), style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${formatSize(r.reclaimableDuplicateBytes)} reclaimable",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                        }
                                        TextButton(onClick = {
                                            val extras = r.duplicateGroups.flatMap { it.drop(1) }.map { it.file }
                                            vm.moveToTrash(extras)
                                            refreshNonce++
                                        }) { Text(t("Trash copies")) }
                                    }
                                }
                            }
                            itemsIndexed(r.duplicateGroups, key = { idx, g -> g.firstOrNull()?.path ?: idx }) { _, group ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(
                                            "${group.first().name} (${formatSize(group.first().size)} × ${group.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.MiddleEllipsis,
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        group.forEachIndexed { i, item ->
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { openItem(item, vm, dialogs, context) }
                                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    (if (i == 0) "Original • " else "Copy • ") + (item.file.parentFile?.name ?: ""),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (i > 0) {
                                                    IconButton(
                                                        onClick = {
                                                            vm.moveToTrash(listOf(item.file))
                                                            refreshNonce++
                                                        },
                                                        modifier = Modifier.size(32.dp),
                                                    ) {
                                                        Icon(Icons.Rounded.Delete, "Move to Trash", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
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
            }
        }
    }
}
