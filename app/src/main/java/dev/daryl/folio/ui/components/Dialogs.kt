package dev.daryl.folio.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.FileOperations
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.StorageVolumeInfo
import dev.daryl.folio.ui.OperationState
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

enum class FileAction(val label: String, val icon: ImageVector) {
    PLAY_ALL("Play all", Icons.Rounded.PlayArrow),
    PLAY_NEXT("Play next", Icons.AutoMirrored.Rounded.PlaylistPlay),
    ADD_TO_PLAYLIST("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd),
    INSTALL("Install", Icons.Rounded.Android),
    PEEK_ARCHIVE("Browse contents", Icons.Rounded.FolderOpen),
    OPEN_WITH("Open with…", Icons.AutoMirrored.Rounded.OpenInNew),
    SHOW_IN_FOLDER("Show in folder", Icons.Rounded.FolderOpen),
    PIN_FOLDER("Pin to drawer", Icons.Rounded.PushPin),
    HIDE_FROM_GALLERY("Hide from Gallery", Icons.Rounded.VisibilityOff),
    EXTRACT_TO_FOLDER("Extract to folder", Icons.Rounded.Unarchive),
    EXTRACT_HERE("Extract here", Icons.Rounded.Unarchive),
    FAVORITE("Add to Favourites", Icons.Rounded.FavoriteBorder),
    SHARE("Share", Icons.Rounded.Share),
    WIFI_SEND("Send over Wi-Fi", Icons.Rounded.WifiTethering),
    BLUETOOTH_SEND("Send over Bluetooth", Icons.Rounded.Bluetooth),
    PRINT("Print", Icons.Rounded.Print),
    COPY("Copy", Icons.Rounded.ContentCopy),
    MOVE("Move", Icons.AutoMirrored.Rounded.DriveFileMove),
    RENAME("Rename", Icons.Rounded.DriveFileRenameOutline),
    MOVE_TO_VAULT("Move to Safe Vault", Icons.Rounded.Lock),
    COMPRESS("Compress to .zip", Icons.Rounded.Archive),
    DETAILS("Details", Icons.Rounded.Info),
    DELETE("Delete", Icons.Rounded.Delete),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileActionsSheet(
    item: FileItem,
    showInFolder: Boolean,
    isFavorite: Boolean = false,
    onAction: (FileAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val isArchive = FileTypes.isArchive(item.file)
    val isApk = !item.isDirectory && FileTypes.extension(item.name) == "apk"
    val folderHasAudio by produceState(initialValue = false, key1 = item.path) {
        if (!item.isDirectory) {
            value = false
        } else {
            value = withContext(Dispatchers.IO) {
                val kids = item.file.listFiles() ?: return@withContext false
                if (kids.any { it.isFile && FileTypes.category(it, false) == FileCategory.AUDIO }) return@withContext true
                kids.any { sub ->
                    sub.isDirectory && !sub.name.startsWith(".") &&
                        sub.listFiles()?.any { it.isFile && FileTypes.category(it, false) == FileCategory.AUDIO } == true
                }
            }
        }
    }
    val actions = buildList {
        if (item.isDirectory && folderHasAudio) {
            add(FileAction.PLAY_ALL)
            add(FileAction.PLAY_NEXT)
            add(FileAction.ADD_TO_PLAYLIST)
        }
        if (!item.isDirectory && item.category == FileCategory.AUDIO) {
            add(FileAction.PLAY_NEXT)
            add(FileAction.ADD_TO_PLAYLIST)
        }
        if (isApk) add(FileAction.INSTALL)
        if (isArchive) {
            add(FileAction.PEEK_ARCHIVE)
            add(FileAction.EXTRACT_TO_FOLDER); add(FileAction.EXTRACT_HERE)
        }
        if (!item.isDirectory) {
            add(FileAction.OPEN_WITH)
            add(FileAction.FAVORITE)
        }
        if (item.isDirectory) {
            add(FileAction.PIN_FOLDER)
            add(FileAction.HIDE_FROM_GALLERY)
        }
        if (showInFolder) add(FileAction.SHOW_IN_FOLDER)
        if (!item.isDirectory) add(FileAction.SHARE)
        add(FileAction.WIFI_SEND)
        if (!item.isDirectory) add(FileAction.BLUETOOTH_SEND)
        if (dev.daryl.folio.ui.FilePrinter.isPrintable(item.file)) add(FileAction.PRINT)
        add(FileAction.COPY); add(FileAction.MOVE); add(FileAction.RENAME)
        add(FileAction.MOVE_TO_VAULT)
        if (!isArchive) add(FileAction.COMPRESS)
        add(FileAction.DETAILS); add(FileAction.DELETE)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                FileThumbnail(item, size = 52.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(itemSubtitle(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            actions.forEach { action ->
                val danger = action == FileAction.DELETE
                val icon = if (action == FileAction.FAVORITE && isFavorite) Icons.Rounded.Favorite else action.icon
                val label = if (action == FileAction.FAVORITE && isFavorite) t("Remove from Favourites") else t(action.label)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onAction(action) }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        icon, null,
                        tint = when {
                            danger -> MaterialTheme.colorScheme.error
                            action == FileAction.FAVORITE && isFavorite -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(Modifier.width(20.dp))
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(Modifier.padding(8.dp))
        }
    }
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    selectBaseName: Boolean = false,
    password: Boolean = false,
    message: String? = null,
    isError: Boolean = false,
    icon: ImageVector? = null,
) {
    val selectionEnd = if (selectBaseName) {
        val ext = FileTypes.archiveExtension(initial)
        when {
            ext != null -> initial.length - ext.length - 1
            initial.lastIndexOf('.') > 0 -> initial.lastIndexOf('.')
            else -> initial.length
        }
    } else initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, selectionEnd))) }
    var reveal by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val submit = { if (value.text.isNotBlank()) onConfirm(value.text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = icon?.let { { Icon(it, null) } },
        title = { Text(title) },
        text = {
            Column {
                if (message != null) {
                    Text(
                        message,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    isError = isError,
                    visualTransformation = if (password && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailingIcon = if (password) {
                        {
                            IconButton(onClick = { reveal = !reveal }) {
                                Icon(if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show password")
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = { TextButton(onClick = submit, enabled = value.text.isNotBlank()) { Text(t(confirmLabel)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Cancel")) } },
    )
}

@Composable
fun PasswordDialog(archiveName: String, wrong: Boolean, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    TextInputDialog(
        title = "Password required",
        initial = "",
        confirmLabel = "Extract",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        password = true,
        icon = Icons.Rounded.Lock,
        message = if (wrong) "Wrong password, try again." else "\"$archiveName\" is encrypted.",
        isError = wrong,
    )
}

@Composable
fun ConfirmDeleteDialog(
    items: List<FileItem>,
    onMoveToTrash: () -> Unit,
    onDeletePermanently: () -> Unit,
    onDismiss: () -> Unit,
) {
    val what = if (items.size == 1) "\"${items[0].name}\"" else t("${items.size} items")
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(t("Delete $what?")) },
        text = {
            Text(t("Move to Bin (kept for 30 days so you can restore it), or delete permanently."))
        },
        confirmButton = {
            TextButton(onClick = onMoveToTrash) { Text(t("Move to Bin")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text(t("Cancel")) }
                TextButton(onClick = onDeletePermanently) {
                    Text(t("Delete forever"), color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

@Composable
fun BatchRenameDialog(count: Int, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    TextInputDialog(
        title = "Batch rename ($count items)",
        initial = "",
        confirmLabel = "Rename all",
        icon = Icons.Rounded.DriveFileRenameOutline,
        message = "Enter a base name — files will be named \"name_01\", \"name_02\", keeping their extensions.",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
fun ProgressDialog(state: OperationState, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(state.title) },
        text = {
            Column {
                val p = state.progress
                if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                Spacer(Modifier.padding(6.dp))
                Text(
                    state.detail.ifEmpty { "Working…" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text(t("Cancel")) } },
    )
}

@Composable
fun DetailsDialog(items: List<FileItem>, onDismiss: () -> Unit) {
    val stats by produceState<FileOperations.FolderStats?>(null, items) {
        value = withContext(Dispatchers.IO) {
            var bytes = 0L
            var files = 0
            var folders = 0
            items.forEach {
                if (it.isDirectory) {
                    val s = FileOperations.statsOf(it.file)
                    bytes += s.bytes; files += s.files; folders += s.folders + 1
                } else {
                    bytes += it.size; files++
                }
            }
            FileOperations.FolderStats(bytes, files, folders)
        }
    }
    val single = items.singleOrNull()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var computingHashes by remember(single?.path) { mutableStateOf(false) }
    var hashes by remember(single?.path) { mutableStateOf<Pair<String, String>?>(null) }
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    fun copyHash(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        copiedLabel = label
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, null) },
        title = { Text(single?.name ?: "${items.size} items", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                val s = stats
                DetailLine(t("Size"), if (s == null) t("Calculating…") else formatSize(s.bytes))
                if (s != null && (single == null || single.isDirectory)) {
                    DetailLine(t("Contains"), "${s.files} / ${s.folders}")
                }
                if (single != null) {
                    if (!single.isDirectory) DetailLine(t("Type"), FileTypes.mimeType(single.file))
                    DetailLine(t("Modified"), formatDate(single.lastModified))
                    DetailLine(t("Location"), single.file.parent ?: "/")
                    val access = buildString {
                        append(if (single.file.canRead()) "Read" else "No read")
                        append(if (single.file.canWrite()) " • Write" else " • Read-only")
                        if (single.isHidden) append(" • Hidden")
                    }
                    DetailLine(t("Access"), access)

                    if (!single.isDirectory) {
                        HorizontalDivider()
                        when {
                            hashes != null -> {
                                val (md5, sha256) = hashes!!
                                HashLine("MD5", md5, copied = copiedLabel == "MD5") { copyHash("MD5", md5) }
                                HashLine("SHA-256", sha256, copied = copiedLabel == "SHA-256") { copyHash("SHA-256", sha256) }
                            }
                            computingHashes -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(t("Calculating MD5 & SHA-256…"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                }
                            }
                            else -> {
                                FilledTonalButton(
                                    onClick = {
                                        computingHashes = true
                                        scope.launch {
                                            hashes = withContext(Dispatchers.IO) { computeFileChecksums(single.file) }
                                            computingHashes = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.Tag, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(t("Calculate MD5 & SHA-256"))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Close")) } },
    )
}

private const val HEX_DIGITS = "0123456789abcdef"

private fun ByteArray.toHexString(): String {
    val sb = StringBuilder(size * 2)
    for (b in this) {
        sb.append(HEX_DIGITS[(b.toInt() ushr 4) and 0xF])
        sb.append(HEX_DIGITS[b.toInt() and 0xF])
    }
    return sb.toString()
}

private fun computeFileChecksums(file: File): Pair<String, String> = runCatching {
    val md5 = MessageDigest.getInstance("MD5")
    val sha = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    file.inputStream().use { input ->
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            md5.update(buf, 0, n)
            sha.update(buf, 0, n)
        }
    }
    md5.digest().toHexString() to sha.digest().toHexString()
}.getOrDefault("Error" to "Error")

@Composable
private fun HashLine(label: String, value: String, copied: Boolean, onCopy: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                if (copied) "$label (Copied)" else label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
        IconButton(onClick = onCopy) {
            Icon(Icons.Rounded.ContentCopy, "Copy $label", Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderPickerSheet(
    title: String,
    quickSectionTitle: String,
    quickFolders: List<Triple<String, File, Boolean>>,
    currentDir: File,
    recentDestinations: List<String>,
    pinnedFolders: List<String>,
    volumes: List<StorageVolumeInfo>,
    quickFoldersFirst: Boolean = false,
    onPick: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    var browsingDir by remember { mutableStateOf<File?>(null) }
    val recentDirs = remember(recentDestinations) {
        recentDestinations.map { File(it) }.filter { it.isDirectory }
    }
    val pinnedDirs = remember(pinnedFolders) {
        pinnedFolders.map { File(it) }.filter { it.isDirectory }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            val activeBrowse = browsingDir
            if (activeBrowse != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        val parent = activeBrowse.parentFile
                        val isVolumeRoot = volumes.any { it.root.absolutePath == activeBrowse.absolutePath }
                        browsingDir = if (parent != null && !isVolumeRoot && parent.canRead()) parent else null
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Up")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            activeBrowse.name.ifEmpty { activeBrowse.absolutePath },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            activeBrowse.absolutePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { onPick(activeBrowse) }) {
                        Text(t("Use this folder"), fontWeight = FontWeight.SemiBold)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                val subdirs by produceState<List<File>?>(null, activeBrowse) {
                    value = withContext(Dispatchers.IO) {
                        activeBrowse.listFiles()
                            ?.filter { it.isDirectory && !it.name.startsWith(".") }
                            ?.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                            .orEmpty()
                    }
                }
                val list = subdirs
                if (list != null && list.isEmpty()) {
                    Text(
                        t("No subfolders"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    )
                } else {
                    list.orEmpty().forEach { sub ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { browsingDir = sub }
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(16.dp))
                            Text(sub.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                @Composable
                fun QuickSection() {
                    FolderPickerSectionHeader(quickSectionTitle)
                    quickFolders.forEach { (label, dir, isSd) ->
                        FolderPickerRow(
                            name = label,
                            path = dir.absolutePath,
                            icon = if (isSd) Icons.Rounded.SdCard else Icons.Rounded.Folder,
                            selected = dir.absolutePath == currentDir.absolutePath,
                            onSelect = { onPick(dir) },
                            onBrowse = { browsingDir = dir },
                        )
                    }
                }

                @Composable
                fun PinnedSection() {
                    if (pinnedDirs.isNotEmpty()) {
                        FolderPickerSectionHeader(t("Pinned"))
                        pinnedDirs.forEach { dir ->
                            FolderPickerRow(
                                name = dir.name.ifEmpty { dir.absolutePath },
                                path = dir.absolutePath,
                                icon = Icons.Rounded.PushPin,
                                selected = dir.absolutePath == currentDir.absolutePath,
                                onSelect = { onPick(dir) },
                                onBrowse = { browsingDir = dir },
                            )
                        }
                    }
                }

                @Composable
                fun RecentSection() {
                    if (recentDirs.isNotEmpty()) {
                        FolderPickerSectionHeader(t("Recent"))
                        recentDirs.forEach { dir ->
                            FolderPickerRow(
                                name = dir.name.ifEmpty { dir.absolutePath },
                                path = dir.absolutePath,
                                icon = Icons.Rounded.History,
                                selected = dir.absolutePath == currentDir.absolutePath,
                                onSelect = { onPick(dir) },
                                onBrowse = { browsingDir = dir },
                            )
                        }
                    }
                }

                if (quickFoldersFirst) {
                    QuickSection()
                    PinnedSection()
                    RecentSection()
                } else {
                    RecentSection()
                    PinnedSection()
                    QuickSection()
                }
            }
        }
    }
}

@Composable
private fun FolderPickerSectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp),
    )
}

@Composable
private fun FolderPickerRow(
    name: String,
    path: String,
    icon: ImageVector,
    selected: Boolean,
    onSelect: () -> Unit,
    onBrowse: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onBrowse) {
            Icon(Icons.Rounded.ChevronRight, "Browse subfolders", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun NewDocumentDialog(
    folderLabel: String,
    onConfirm: (name: String, ext: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var ext by remember { mutableStateOf("txt") }
    val formats = listOf("txt", "md", "docx", "odt")
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Rounded.NoteAdd, null) },
        title = { Text(t("New document")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "${t("Folder")}: $folderLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text(t("Document name")) },
                    suffix = { Text(".$ext") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (name.isNotBlank()) onConfirm(name.trim(), ext)
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    formats.forEach { f ->
                        FilterChip(
                            selected = ext == f,
                            onClick = { ext = f },
                            label = { Text(".$f") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim(), ext) },
            ) { Text(t("Create")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(t("Cancel")) }
        },
    )
}
