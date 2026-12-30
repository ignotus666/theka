package dev.daryl.folio.ui.components

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.LocalThumb

fun FileCategory.icon(): ImageVector = when (this) {
    FileCategory.FOLDER -> Icons.Rounded.Folder
    FileCategory.IMAGE -> Icons.Rounded.Image
    FileCategory.VIDEO -> Icons.Rounded.Movie
    FileCategory.AUDIO -> Icons.Rounded.MusicNote
    FileCategory.DOCUMENT -> Icons.Rounded.Description
    FileCategory.PDF -> Icons.Rounded.PictureAsPdf
    FileCategory.ARCHIVE -> Icons.Rounded.FolderZip
    FileCategory.APK -> Icons.Rounded.Android
    FileCategory.CODE -> Icons.Rounded.Code
    FileCategory.TEXT -> Icons.AutoMirrored.Rounded.Article
    FileCategory.OTHER -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

/** Container / content colours derived from the active (system) theme. */
@Composable
fun FileCategory.colors(): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    return when (this) {
        FileCategory.FOLDER -> c.primaryContainer to c.onPrimaryContainer
        FileCategory.IMAGE, FileCategory.VIDEO -> c.tertiaryContainer to c.onTertiaryContainer
        FileCategory.AUDIO -> c.secondaryContainer to c.onSecondaryContainer
        FileCategory.ARCHIVE, FileCategory.APK -> c.tertiaryContainer to c.onTertiaryContainer
        FileCategory.PDF -> c.errorContainer to c.onErrorContainer
        else -> c.surfaceContainerHighest to c.onSurfaceVariant
    }
}

@Composable
fun CategoryBadge(category: FileCategory, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val (bg, fg) = category.colors()
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(category.icon(), contentDescription = null, tint = fg, modifier = Modifier.size(size * 0.55f))
    }
}

/** Thumbnail for images/videos (backed by fast persistent cache), coloured icon badge for everything else. */
@Composable
fun FileThumbnail(item: FileItem, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    if (FileTypes.hasThumbnail(item.category)) {
        val shape = RoundedCornerShape(size * 0.3f)
        Box(
            modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = LocalThumb(item.file, item.category == FileCategory.VIDEO, item.lastModified, item.size),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    } else {
        CategoryBadge(item.category, modifier, size)
    }
}

@Composable
fun formatSize(bytes: Long): String {
    val context = LocalContext.current
    return remember(context, bytes) { Formatter.formatShortFileSize(context, bytes) }
}

@Composable
fun formatDate(millis: Long): String {
    val context = LocalContext.current
    return remember(context, millis) {
        DateUtils.formatDateTime(
            context, millis,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME
        )
    }
}

@Composable
fun itemSubtitle(item: FileItem): String {
    val date = formatDate(item.lastModified)
    return if (item.isDirectory) {
        val n = item.childCount
        val count = when {
            n < 0 -> "Folder"
            n == 1 -> "1 item"
            else -> "$n items"
        }
        "$count  •  $date"
    } else {
        "${formatSize(item.size)}  •  $date"
    }
}
