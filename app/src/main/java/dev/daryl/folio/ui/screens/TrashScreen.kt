package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.data.TrashEntry
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.components.CategoryBadge
import dev.daryl.folio.ui.components.formatDate
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.t
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val entries = vm.trashEntries
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<TrashEntry?>(null) }
    var previewEntry by remember { mutableStateOf<TrashEntry?>(null) }

    BackHandler { vm.back() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                title = {
                    Column {
                        Text(t("Trash"), fontWeight = FontWeight.SemiBold)
                        Text(
                            t("Items are permanently removed after 30 days"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = { confirmEmpty = true }) {
                            Text(t("Empty"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                EmptyState(
                    icon = Icons.Rounded.DeleteSweep,
                    title = t("Trash is empty"),
                    message = t("Deleted files moved to Trash stay here for 30 days"),
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(top = 6.dp, bottom = padding.calculateBottomPadding() + 24.dp),
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
            ) {
                items(entries, key = { it.id }) { entry ->
                    val parentName = remember(entry.originalPath) { File(entry.originalPath).parentFile?.name ?: "" }
                    val isMedia = !entry.isDirectory && (entry.category == FileCategory.IMAGE || entry.category == FileCategory.VIDEO)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .then(
                                if (isMedia) Modifier.clickable { previewEntry = entry } else Modifier
                            ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isMedia) {
                                Box(
                                    Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CategoryBadge(entry.category, size = 56.dp)
                                    AsyncImage(
                                        model = LocalThumb(
                                            file = entry.trashFile,
                                            isVideo = entry.category == FileCategory.VIDEO,
                                            lastModified = entry.deletedAt,
                                            size = entry.size,
                                        ),
                                        contentDescription = entry.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (entry.category == FileCategory.VIDEO) {
                                        Box(
                                            Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            } else {
                                CategoryBadge(entry.category, size = 52.dp)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                Text(
                                    "${formatSize(entry.size)}  •  ${formatDate(entry.deletedAt)}" +
                                        if (parentName.isNotEmpty()) "  •  $parentName" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { vm.restoreFromTrash(listOf(entry)) }) {
                                Icon(Icons.Rounded.Restore, "Restore", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { confirmDelete = entry }) {
                                Icon(Icons.Rounded.DeleteForever, "Delete permanently", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    previewEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { previewEntry = null },
            title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.MiddleEllipsis) },
            text = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 380.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = if (entry.category == FileCategory.VIDEO) {
                            LocalThumb(entry.trashFile, isVideo = true, entry.deletedAt, entry.size)
                        } else {
                            entry.trashFile
                        },
                        contentDescription = entry.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    previewEntry = null
                    vm.restoreFromTrash(listOf(entry))
                }) { Text(t("Restore")) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { previewEntry = null }) { Text(t("Close")) }
                    TextButton(onClick = {
                        previewEntry = null
                        confirmDelete = entry
                    }) { Text(t("Delete"), color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            icon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(t("Empty Trash?")) },
            text = { Text(t("All ${entries.size} item(s) in Trash will be permanently deleted. This can't be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    vm.emptyTrash()
                }) { Text(t("Empty Trash"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text(t("Cancel")) } },
        )
    }

    confirmDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            icon = { Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(t("Delete \"${entry.name}\" permanently?")) },
            text = { Text(t("This can't be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    vm.deleteFromTrashPermanently(listOf(entry))
                }) { Text(t("Delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(t("Cancel")) } },
        )
    }
}
