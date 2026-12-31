package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.MediaQueries
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.components.FileDialogState
import dev.daryl.folio.ui.t
import dev.daryl.folio.ui.components.FileRow
import dev.daryl.folio.ui.components.formatDate
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.components.openItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: MainViewModel, dialogs: FileDialogState, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    BackHandler { vm.back() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    LaunchedEffect(query, vm.showHidden) {
        val q = query.trim()
        if (q.isEmpty()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(220)
        results = withContext(Dispatchers.IO) {
            runCatching { MediaQueries.searchGlobal(context, q, showHidden = vm.showHidden) }
                .getOrDefault(emptyList())
        }
        searching = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                title = {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(t("Search all storage & SD cards")) },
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
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                query.isBlank() -> EmptyState(
                    Icons.Rounded.Search,
                    "Type a filename to search across Internal Storage and SD cards",
                    "Global search",
                )
                searching && results.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                !searching && results.isEmpty() -> EmptyState(
                    Icons.Rounded.SearchOff,
                    "No files matching \"${query.trim()}\"",
                    "No results",
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(bottom = if (vm.nowPlaying != null) 120.dp else 24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(results, key = { it.path }) { item ->
                        FileRow(
                            item = item,
                            selected = false,
                            selectionMode = false,
                            onClick = { openItem(item, vm, dialogs, context) },
                            onLongClick = { dialogs.sheetItem = item },
                            onMore = { dialogs.sheetItem = item },
                            subtitle = "${formatSize(item.size)}  •  ${formatDate(item.lastModified)}  •  ${item.file.parentFile?.name ?: ""}",
                        )
                    }
                }
            }
        }
    }
}
