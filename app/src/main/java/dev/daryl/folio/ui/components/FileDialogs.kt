package dev.daryl.folio.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.daryl.folio.data.DocumentParser
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.ui.FileIntents
import dev.daryl.folio.ui.FilePrinter
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.t
import java.io.File

data class DestinationRequest(val files: List<File>, val move: Boolean)

/** Holds which sheet / dialog is currently showing for file actions. */
@Stable
class FileDialogState {
    var sheetItem by mutableStateOf<FileItem?>(null)
    var renameItem by mutableStateOf<FileItem?>(null)
    var batchRenameItems by mutableStateOf<List<FileItem>?>(null)
    var deleteItems by mutableStateOf<List<FileItem>?>(null)
    var detailsItems by mutableStateOf<List<FileItem>?>(null)
    var compressItems by mutableStateOf<List<FileItem>?>(null)
    var destinationRequest by mutableStateOf<DestinationRequest?>(null)
}

@Composable
fun rememberFileDialogState() = remember { FileDialogState() }

/** Opens a file the "natural" way: photos open in Cabinet's built-in viewer, archives show extract options, videos & others go to external apps. */
fun openItem(item: FileItem, vm: MainViewModel, dialogs: FileDialogState, context: android.content.Context) {
    when {
        item.isDirectory -> vm.openFolder(item.file)
        item.category == FileCategory.IMAGE -> vm.openPhoto(item)
        item.category == FileCategory.PDF -> vm.openPdfViewer(item)
        DocumentParser.isSupported(item.file) -> vm.openDocumentViewer(item)
        item.category == FileCategory.TEXT || item.category == FileCategory.CODE -> vm.openTextViewer(item)
        FileTypes.extension(item.name) == "apk" -> FileIntents.installApk(context, item.file)
        FileTypes.isArchive(item.file) -> dialogs.sheetItem = item
        else -> FileIntents.open(context, item.file)
    }
}

@Composable
fun FileDialogs(state: FileDialogState, vm: MainViewModel, showInFolder: Boolean) {
    val context = LocalContext.current

    state.sheetItem?.let { item ->
        FileActionsSheet(
            item = item,
            showInFolder = showInFolder,
            isFavorite = vm.isFavorite(item.file),
            onDismiss = { state.sheetItem = null },
            onAction = { action ->
                state.sheetItem = null
                when (action) {
                    FileAction.INSTALL -> FileIntents.installApk(context, item.file)
                    FileAction.PEEK_ARCHIVE -> vm.openArchiveBrowser(item.file)
                    FileAction.OPEN_WITH -> FileIntents.open(context, item.file, chooser = true)
                    FileAction.SHOW_IN_FOLDER -> vm.showInFolder(item.file)
                    FileAction.PIN_FOLDER -> vm.togglePinFolder(item.file.absolutePath)
                    FileAction.HIDE_FROM_GALLERY -> vm.hideFolderFromGallery(item.file)
                    FileAction.EXTRACT_TO_FOLDER -> vm.extract(item.file, toFolder = true)
                    FileAction.EXTRACT_HERE -> vm.extract(item.file, toFolder = false)
                    FileAction.FAVORITE -> vm.toggleFavorite(item.file)
                    FileAction.SHARE -> FileIntents.share(context, listOf(item.file))
                    FileAction.WIFI_SEND -> vm.openWifiTransfer(listOf(item.file))
                    FileAction.PRINT -> FilePrinter.print(context, item.file)
                    FileAction.COPY -> state.destinationRequest = DestinationRequest(listOf(item.file), move = false)
                    FileAction.MOVE -> state.destinationRequest = DestinationRequest(listOf(item.file), move = true)
                    FileAction.RENAME -> state.renameItem = item
                    FileAction.MOVE_TO_VAULT -> vm.moveToVault(listOf(item.file))
                    FileAction.COMPRESS -> state.compressItems = listOf(item)
                    FileAction.DETAILS -> state.detailsItems = listOf(item)
                    FileAction.DELETE -> state.deleteItems = listOf(item)
                }
            },
        )
    }

    state.destinationRequest?.let { req ->
        DestinationSheet(
            itemCount = req.files.size,
            move = req.move,
            recentDestinations = vm.recentDestinations,
            pinnedFolders = vm.pinnedFolders,
            volumes = vm.volumes,
            currentDir = vm.currentDir,
            showHidden = vm.showHidden,
            onPickFolder = { dir ->
                state.destinationRequest = null
                vm.copyOrMoveTo(req.files, dir, req.move)
            },
            onCreateFolderAndPick = { parentDir, folderName ->
                state.destinationRequest = null
                vm.createFolderAndCopyOrMove(req.files, parentDir, folderName, req.move)
            },
            onBrowseManually = {
                state.destinationRequest = null
                vm.setClipboard(req.files, move = req.move)
            },
            onDismiss = { state.destinationRequest = null },
        )
    }

    state.renameItem?.let { item ->
        TextInputDialog(
            title = t("Rename"),
            initial = item.name,
            confirmLabel = t("Rename"),
            selectBaseName = !item.isDirectory,
            icon = Icons.Rounded.DriveFileRenameOutline,
            onConfirm = {
                state.renameItem = null
                if (it != item.name) vm.rename(item.file, it)
            },
            onDismiss = { state.renameItem = null },
        )
    }

    state.compressItems?.let { items ->
        val suggested = if (items.size == 1) items[0].file.nameWithoutExtension.ifEmpty { items[0].name }
        else items[0].file.parentFile?.name ?: "Archive"
        TextInputDialog(
            title = t("Compress to .zip"),
            initial = "$suggested.zip",
            confirmLabel = t("Compress"),
            selectBaseName = true,
            icon = Icons.Rounded.Archive,
            onConfirm = {
                state.compressItems = null
                vm.compress(items.map { i -> i.file }, it)
            },
            onDismiss = { state.compressItems = null },
        )
    }

    state.batchRenameItems?.let { items ->
        BatchRenameDialog(
            count = items.size,
            onConfirm = { prefix ->
                state.batchRenameItems = null
                vm.batchRename(items.map { it.file }, prefix)
            },
            onDismiss = { state.batchRenameItems = null },
        )
    }

    state.deleteItems?.let { items ->
        if (vm.deleteBehavior == dev.daryl.folio.data.DeleteBehavior.ALWAYS_TRASH) {
            state.deleteItems = null
            vm.moveToTrash(items.map { it.file })
        } else {
            ConfirmDeleteDialog(
                items = items,
                onMoveToTrash = {
                    state.deleteItems = null
                    vm.moveToTrash(items.map { it.file })
                },
                onDeletePermanently = {
                    state.deleteItems = null
                    vm.delete(items.map { it.file })
                },
                onDismiss = { state.deleteItems = null },
            )
        }
    }

    state.detailsItems?.let { items ->
        DetailsDialog(items) { state.detailsItems = null }
    }

    vm.passwordPrompt?.let { prompt ->
        PasswordDialog(
            archiveName = prompt.archive.name,
            wrong = prompt.wrongPassword,
            onConfirm = { vm.extract(prompt.archive, prompt.toFolder, it) },
            onDismiss = { vm.dismissPasswordPrompt() },
        )
    }
}
