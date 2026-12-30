package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.ArchiveEntryInfo
import dev.daryl.folio.data.Archives
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.CategoryBadge
import dev.daryl.folio.ui.components.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveBrowserScreen(vm: MainViewModel, screen: Screen.ArchiveBrowser, snackbar: SnackbarHostState) {
    var entries by remember(screen.archive.absolutePath) { mutableStateOf<List<ArchiveEntryInfo>>(emptyList()) }
    val fileCount = remember(entries) { entries.count { !it.isDirectory } }
    var loading by remember(screen.archive.absolutePath) { mutableStateOf(true) }
    var error by remember(screen.archive.absolutePath) { mutableStateOf<String?>(null) }

    BackHandler { vm.back() }

    LaunchedEffect(screen.archive.absolutePath) {
        loading = true
        error = null
        val res = withContext(Dispatchers.IO) { runCatching { Archives.listEntries(screen.archive) } }
        res.onSuccess { list ->
            entries = list.sortedWith(compareBy<ArchiveEntryInfo> { !it.isDirectory }.thenBy { it.path.lowercase() })
        }.onFailure { e ->
            error = e.message ?: "Couldn't read archive"
        }
        loading = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                title = {
                    Column {
                        Text(screen.archive.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, fontWeight = FontWeight.SemiBold)
                        if (!loading && error == null) {
                            Text(
                                "$fileCount files inside",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    TextButton(onClick = { vm.extract(screen.archive, toFolder = true) }) {
                        Icon(Icons.Rounded.Unarchive, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Extract all")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, error!!, "Couldn't open archive")
                entries.isEmpty() -> EmptyState(Icons.Rounded.FolderZip, "This archive has no files", "Empty archive")
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                    items(entries, key = { it.path }) { entry ->
                        val cat = if (entry.isDirectory) FileCategory.FOLDER else FileTypes.category(File(entry.name), false)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !entry.isDirectory) {
                                    vm.extractSingleFromArchive(screen.archive, entry.path)
                                }
                                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryBadge(cat, size = 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                val sub = if (entry.isDirectory) entry.path else "${formatSize(entry.size)}  •  ${entry.path}"
                                Text(
                                    sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.MiddleEllipsis,
                                )
                            }
                            if (!entry.isDirectory) {
                                IconButton(onClick = { vm.extractSingleFromArchive(screen.archive, entry.path) }) {
                                    Icon(Icons.Rounded.Download, "Extract file", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
