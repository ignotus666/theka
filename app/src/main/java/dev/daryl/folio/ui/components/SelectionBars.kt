package dev.daryl.folio.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.daryl.folio.ui.t

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        navigationIcon = {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Clear selection") }
        },
        title = { Text(t("$count selected"), fontWeight = FontWeight.SemiBold) },
        actions = {
            IconButton(onClick = onToggleSelectAll) {
                Icon(Icons.Rounded.SelectAll, "Select all")
            }
        },
    )
}

@Composable
fun SelectionBottomBar(
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onMoveToVault: () -> Unit,
    onCompress: () -> Unit,
    onRename: (() -> Unit)?,
    onBatchRename: (() -> Unit)? = null,
    onFavorite: (() -> Unit)? = null,
    allFavorites: Boolean = false,
    inFavoritesView: Boolean = false,
    onPlay: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onWifiSend: (() -> Unit)? = null,
    onBluetoothSend: (() -> Unit)? = null,
    onCollage: (() -> Unit)? = null,
    onDetails: () -> Unit,
) {
    var moreMenu by remember { mutableStateOf(false) }
    val showPlayAndQueueBar = !inFavoritesView && onPlay != null && onAddToPlaylist != null
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 3.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (inFavoritesView && onFavorite != null) {
                BarAction(
                    Icons.Rounded.FavoriteBorder, t("Unfavourite"),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onFavorite,
                    modifier = Modifier.weight(1f),
                )
                BarAction(Icons.Rounded.ContentCopy, t("Copy"), onClick = onCopy, modifier = Modifier.weight(1f))
                BarAction(Icons.Rounded.ContentCut, t("Move"), onClick = onCut, modifier = Modifier.weight(1f))
                BarAction(Icons.Rounded.Share, t("Share"), onClick = onShare, modifier = Modifier.weight(1f))
            } else if (showPlayAndQueueBar) {
                BarAction(
                    Icons.Rounded.PlayArrow, t("Play"),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onPlay!!,
                    modifier = Modifier.weight(1f),
                )
                BarAction(
                    Icons.AutoMirrored.Rounded.PlaylistAdd, t("Add to playlist"),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onAddToPlaylist!!,
                    modifier = Modifier.weight(1f),
                )
                BarAction(Icons.Rounded.ContentCopy, t("Copy"), onClick = onCopy, modifier = Modifier.weight(1f))
                BarAction(
                    Icons.Rounded.Delete, t("Delete"),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                )
            } else if (onPlay != null) {
                BarAction(
                    Icons.Rounded.PlayArrow, t("Play"),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = onPlay,
                    modifier = Modifier.weight(1f),
                )
                BarAction(Icons.Rounded.ContentCopy, t("Copy"), onClick = onCopy, modifier = Modifier.weight(1f))
                BarAction(Icons.Rounded.ContentCut, t("Move"), onClick = onCut, modifier = Modifier.weight(1f))
                BarAction(
                    Icons.Rounded.Delete, t("Delete"),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                )
            } else {
                BarAction(Icons.Rounded.ContentCopy, t("Copy"), onClick = onCopy, modifier = Modifier.weight(1f))
                BarAction(Icons.Rounded.ContentCut, t("Move"), onClick = onCut, modifier = Modifier.weight(1f))
                BarAction(
                    Icons.Rounded.Delete, t("Delete"),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                )
                BarAction(Icons.Rounded.Share, t("Share"), onClick = onShare, modifier = Modifier.weight(1f))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                BarAction(Icons.Rounded.MoreVert, t("More"), onClick = { moreMenu = true })
                DropdownMenu(moreMenu, onDismissRequest = { moreMenu = false }) {
                    if (inFavoritesView && onPlay != null) {
                        DropdownMenuItem(
                            text = { Text(t("Play")) },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                            onClick = { onPlay(); moreMenu = false },
                        )
                    }
                    if (inFavoritesView && onAddToPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text(t("Add to playlist")) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                            onClick = { onAddToPlaylist(); moreMenu = false },
                        )
                    }
                    if (onPlayNext != null) {
                        DropdownMenuItem(
                            text = { Text(t("Play next")) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
                            onClick = { onPlayNext(); moreMenu = false },
                        )
                    }
                    if (showPlayAndQueueBar) {
                        DropdownMenuItem(
                            text = { Text(t("Move")) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCut, null) },
                            onClick = { onCut(); moreMenu = false },
                        )
                    }
                    if (onPlay != null && !inFavoritesView) {
                        DropdownMenuItem(
                            text = { Text(t("Share")) },
                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                            onClick = { onShare(); moreMenu = false },
                        )
                    }
                    if (onWifiSend != null) {
                        DropdownMenuItem(
                            text = { Text(t("Send over Wi-Fi")) },
                            leadingIcon = { Icon(Icons.Rounded.WifiTethering, null) },
                            onClick = { onWifiSend(); moreMenu = false },
                        )
                    }
                    if (onBluetoothSend != null) {
                        DropdownMenuItem(
                            text = { Text(t("Send over Bluetooth")) },
                            leadingIcon = { Icon(Icons.Rounded.Bluetooth, null) },
                            onClick = { onBluetoothSend(); moreMenu = false },
                        )
                    }
                    if (onCollage != null) {
                        DropdownMenuItem(
                            text = { Text(t("Create collage")) },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesomeMosaic, null) },
                            onClick = { onCollage(); moreMenu = false },
                        )
                    }
                    if (onFavorite != null && !inFavoritesView) {
                        DropdownMenuItem(
                            text = { Text(t(if (allFavorites) "Remove from Favourites" else "Add to Favourites")) },
                            leadingIcon = { Icon(if (allFavorites) Icons.Rounded.FavoriteBorder else Icons.Rounded.Favorite, null) },
                            onClick = { onFavorite(); moreMenu = false },
                        )
                    }
                    if (onRename != null) {
                        DropdownMenuItem(
                            text = { Text(t("Rename")) },
                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                            onClick = { onRename(); moreMenu = false },
                        )
                    } else if (onBatchRename != null) {
                        DropdownMenuItem(
                            text = { Text(t("Batch rename")) },
                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                            onClick = { onBatchRename(); moreMenu = false },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(t("Move to Safe Vault")) },
                        leadingIcon = { Icon(Icons.Rounded.Lock, null) },
                        onClick = { onMoveToVault(); moreMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(t("Compress to .zip")) },
                        leadingIcon = { Icon(Icons.Rounded.Archive, null) },
                        onClick = { onCompress(); moreMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(t("Details")) },
                        leadingIcon = { Icon(Icons.Rounded.Info, null) },
                        onClick = { onDetails(); moreMenu = false },
                    )
                    if (inFavoritesView) {
                        DropdownMenuItem(
                            text = { Text(t("Delete file"), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { onDelete(); moreMenu = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            lineHeight = 12.sp,
            color = tint,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
