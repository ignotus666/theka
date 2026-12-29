package dev.daryl.folio.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.FileOperations
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.NaturalOrder
import dev.daryl.folio.data.StorageVolumeInfo
import dev.daryl.folio.data.StorageVolumes
import dev.daryl.folio.ui.OperationState
import dev.daryl.folio.ui.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

enum class FileAction(val label: String, val icon: ImageVector) {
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
    val actions = buildList {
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
            Text(t("Move to Trash (kept for 30 days so you can restore it), or delete permanently."))
        },
        confirmButton = {
            TextButton(onClick = onMoveToTrash) { Text(t("Move to Trash")) }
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
    fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    md5.digest().toHex() to sha.digest().toHex()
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
fun DestinationSheet(
    itemCount: Int,
    move: Boolean,
    recentDestinations: List<String>,
    pinnedFolders: List<String>,
    volumes: List<StorageVolumeInfo>,
    currentDir: File?,
    showHidden: Boolean,
    onPickFolder: (File) -> Unit,
    onCreateFolderAndPick: (parentDir: File, folderName: String) -> Unit,
    onBrowseManually: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pickingNewFolderParent by remember { mutableStateOf(false) }
    var namingTarget by remember { mutableStateOf<Pair<File, String>?>(null) }

    val quickFolders = remember(volumes) {
        buildList {
            val std = listOf(
                "Downloads" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Pictures" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "Documents" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                "DCIM" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            )
            std.forEach { (name, f) -> if (f.isDirectory) add(Triple(name, f, false)) }
            volumes.filter { it.isRemovable && it.root.isDirectory }.forEach { v ->
                add(Triple(v.name, v.root, true))
            }
        }
    }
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
        if (pickingNewFolderParent) {
            CreateFolderLocationPicker(
                volumes = volumes,
                currentDir = currentDir,
                showHidden = showHidden,
                onBack = { pickingNewFolderParent = false },
                onCreateHere = { dir, label -> namingTarget = dir to label },
            )
        } else {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    t("${if (move) "Move" else "Copy"} $itemCount item${if (itemCount == 1) "" else "s"} to…"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { pickingNewFolderParent = true }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(
                            t("Create new folder"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            t(if (move) "Create a new folder and move here" else "Create a new folder and copy here"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                if (recentDirs.isNotEmpty()) {
                    DestSectionHeader(t("Recent"))
                    recentDirs.forEach { dir ->
                        DestFolderRow(dir.name.ifEmpty { dir.absolutePath }, dir.parent ?: "", Icons.Rounded.History) {
                            onPickFolder(dir)
                        }
                    }
                }

                if (pinnedDirs.isNotEmpty()) {
                    DestSectionHeader(t("Pinned"))
                    pinnedDirs.forEach { dir ->
                        DestFolderRow(dir.name.ifEmpty { dir.absolutePath }, dir.parent ?: "", Icons.Rounded.PushPin) {
                            onPickFolder(dir)
                        }
                    }
                }

                DestSectionHeader(t("Quick folders"))
                quickFolders.forEach { (label, dir, isSd) ->
                    DestFolderRow(label, dir.absolutePath, if (isSd) Icons.Rounded.SdCard else Icons.Rounded.Folder) {
                        onPickFolder(dir)
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onBrowseManually)
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text(t("Browse manually (Paste bar)"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        Text(t("Navigate to any folder and tap Paste"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    namingTarget?.let { (parentDir, locationLabel) ->
        CreateFolderNameDialog(
            parentDir = parentDir,
            locationLabel = locationLabel,
            onConfirm = { name ->
                namingTarget = null
                onCreateFolderAndPick(parentDir, name)
            },
            onDismiss = { namingTarget = null },
        )
    }
}

private data class PickerTreeNode(
    val file: File,
    val depth: Int,
    val isExpanded: Boolean,
    val hasSubfolders: Boolean,
)

private fun formatPickerLocation(dir: File, volume: StorageVolumeInfo?): String {
    if (volume == null) return dir.absolutePath
    val rootPath = volume.root.absolutePath
    return when {
        dir.absolutePath == rootPath -> volume.name
        dir.absolutePath.startsWith("$rootPath/") ->
            "${volume.name} / ${dir.absolutePath.removePrefix("$rootPath/").replace("/", " / ")}"
        else -> dir.absolutePath
    }
}

@Composable
private fun CreateFolderLocationPicker(
    volumes: List<StorageVolumeInfo>,
    currentDir: File?,
    showHidden: Boolean,
    onBack: () -> Unit,
    onCreateHere: (parentDir: File, locationLabel: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val initialVolume = remember(volumes, currentDir) {
        currentDir?.let { StorageVolumes.volumeFor(it, volumes) } ?: volumes.firstOrNull()
    }
    var selectedVolumePath by remember(volumes) {
        mutableStateOf(initialVolume?.root?.absolutePath)
    }
    val activeVolume = volumes.firstOrNull { it.root.absolutePath == selectedVolumePath }
        ?: volumes.firstOrNull()

    var selectedDir by remember(selectedVolumePath) {
        val root = activeVolume?.root
        val initial = if (root != null && currentDir != null && currentDir.isDirectory &&
            (currentDir.absolutePath == root.absolutePath ||
                currentDir.absolutePath.startsWith(root.absolutePath + File.separator))
        ) currentDir else root
        mutableStateOf(initial)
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

    LaunchedEffect(activeVolume?.root?.absolutePath, showHidden) {
        val root = activeVolume?.root ?: return@LaunchedEffect
        val top = loadSubfolders(root)
        childrenCache[root.absolutePath] = top
        probeChildren(top)

        // Auto-expand ancestor chain if pre-selected folder is inside root
        val pre = selectedDir
        if (pre != null && pre.absolutePath.startsWith(root.absolutePath + File.separator)) {
            val ancestors = mutableListOf<File>()
            var p = pre.parentFile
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

    val visibleNodes = remember(activeVolume, childrenCache.toMap(), expanded.toMap(), hasSubfoldersCache.toMap()) {
        val root = activeVolume?.root ?: return@remember emptyList()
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

    Column(Modifier.navigationBarsPadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, t("Back"))
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t("Create new folder"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    t("Choose where to create it"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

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
                        onClick = { selectedVolumePath = volume.root.absolutePath },
                        leadingIcon = { Icon(icon, null, modifier = Modifier.size(18.dp)) },
                        label = { Text(volume.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }

        HorizontalDivider(Modifier.padding(top = 4.dp))

        if (activeVolume != null) {
            val rootSelected = selectedDir?.absolutePath == activeVolume.root.absolutePath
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
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 380.dp),
            ) {
                items(visibleNodes, key = { it.file.absolutePath }) { node ->
                    val isSelected = selectedDir?.absolutePath == node.file.absolutePath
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

        HorizontalDivider()
        val chosen = selectedDir
        val locationLabel = chosen?.let { formatPickerLocation(it, activeVolume) } ?: ""
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    t("Location"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    locationLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                enabled = chosen != null,
                onClick = { if (chosen != null) onCreateHere(chosen, locationLabel) },
            ) {
                Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("Create here"))
            }
        }
    }
}

@Composable
private fun CreateFolderNameDialog(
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

@Composable
private fun DestSectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, top = 10.dp, bottom = 4.dp),
    )
}

@Composable
private fun DestFolderRow(name: String, path: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (path.isNotEmpty()) {
                Text(path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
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
        icon = { Icon(Icons.Rounded.NoteAdd, null) },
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
