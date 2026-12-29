package dev.daryl.folio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.FilePrinter
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.Screen
import dev.daryl.folio.ui.components.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextViewerScreen(vm: MainViewModel, screen: Screen.TextViewer, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val file = screen.item.file
    var content by remember(file.absolutePath) { mutableStateOf("") }
    var loading by remember(file.absolutePath) { mutableStateOf(true) }
    var truncated by remember(file.absolutePath) { mutableStateOf(false) }
    var editing by remember(file.absolutePath) { mutableStateOf(screen.startEditing) }
    val isCode = screen.item.category == FileCategory.CODE

    BackHandler {
        if (editing) editing = false else vm.back()
    }

    LaunchedEffect(file.absolutePath) {
        loading = true
        val maxRead = 512 * 1024 // 512 KB cap for smooth rendering
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val len = file.length()
                if (len > maxRead) {
                    val buf = ByteArray(maxRead)
                    file.inputStream().use { it.read(buf) }
                    String(buf, Charsets.UTF_8) to true
                } else {
                    file.readText(Charsets.UTF_8) to false
                }
            }
        }
        res.onSuccess { (text, isTrunc) ->
            content = text
            truncated = isTrunc
        }.onFailure {
            content = "Couldn't read file: ${it.message}"
        }
        loading = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (editing) editing = false else vm.back() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                title = {
                    Column {
                        Text(screen.item.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, fontWeight = FontWeight.SemiBold)
                        Text(
                            formatSize(screen.item.size) + if (truncated) "  •  Showing first 512 KB" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (!truncated && !loading) {
                        if (editing) {
                            IconButton(onClick = {
                                vm.saveTextFile(file, content)
                                editing = false
                            }) {
                                Icon(Icons.Rounded.Check, "Save")
                            }
                        } else {
                            IconButton(onClick = { editing = true }) {
                                Icon(Icons.Rounded.Edit, "Edit text")
                            }
                        }
                    }
                    IconButton(onClick = { FilePrinter.print(context, file) }) {
                        Icon(Icons.Rounded.Print, "Print")
                    }
                    IconButton(onClick = { FileIntents.open(context, file, chooser = true) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open with")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                editing -> OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = if (isCode) FontFamily.Monospace else FontFamily.Default,
                        lineHeight = 20.sp,
                    ),
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                )
                else -> SelectionContainer {
                    Text(
                        content,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = if (isCode) FontFamily.Monospace else FontFamily.Default,
                            lineHeight = 21.sp,
                        ),
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    )
                }
            }
        }
    }
}
