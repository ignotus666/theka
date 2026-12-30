package dev.daryl.folio.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileItem
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.LocalThumb

private val RowShape = RoundedCornerShape(16.dp)
private val TileShapeCompact = RoundedCornerShape(10.dp)
private val TileShapeNormal = RoundedCornerShape(14.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    item: FileItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = itemSubtitle(item),
    thumbSize: androidx.compose.ui.unit.Dp = 44.dp,
) {
    val haptic = LocalHapticFeedback.current
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, label = "rowBg"
    )
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RowShape)
            .background(bg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
            .alpha(if (item.isHidden) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileThumbnail(item, size = thumbSize)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AnimatedContent(
            targetState = selectionMode,
            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.85f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.85f)) },
            label = "rowTrailing",
        ) { selecting ->
            if (selecting) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                )
            } else {
                IconButton(onClick = onMore) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileTile(
    item: FileItem,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3,
) {
    val haptic = LocalHapticFeedback.current
    val shape = if (columns >= 4) TileShapeCompact else TileShapeNormal
    val isMedia = FileTypes.hasThumbnail(item.category)
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "tileBg",
    )

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(bg)
            .then(
                if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, shape)
                else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .alpha(if (item.isHidden) 0.6f else 1f),
    ) {
        if (isMedia) {
            AsyncImage(
                model = LocalThumb(item.file, item.category == FileCategory.VIDEO, item.lastModified, item.size),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (item.category == FileCategory.VIDEO) {
                val badgeSize = if (columns >= 4) 20.dp else 26.dp
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(if (columns >= 4) 4.dp else 6.dp)
                        .size(badgeSize)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier.size(badgeSize * 0.62f),
                    )
                }
            }
            // At 4 columns keep photo/video tiles clean and edge-to-edge; scale text down at 3 columns
            if (columns < 4) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(
                            horizontal = if (columns == 3) 6.dp else 8.dp,
                            vertical = if (columns == 3) 4.dp else 6.dp,
                        ),
                ) {
                    Text(
                        item.name,
                        fontSize = if (columns == 3) 10.sp else 12.sp,
                        lineHeight = if (columns == 3) 12.sp else 15.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                }
            }
        } else {
            val badgeSize = when (columns) { 2 -> 60.dp; 3 -> 48.dp; else -> 36.dp }
            Column(
                Modifier.fillMaxSize().padding(if (columns >= 4) 6.dp else 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    CategoryBadge(item.category, size = badgeSize)
                }
                Text(
                    item.name,
                    fontSize = when (columns) { 2 -> 12.sp; 3 -> 10.5.sp; else -> 9.5.sp },
                    lineHeight = when (columns) { 2 -> 15.sp; 3 -> 13.sp; else -> 11.5.sp },
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (columns >= 4) 1 else 2,
                    minLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = selectionMode,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center,
            ) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                )
            }
        }
    }
}
