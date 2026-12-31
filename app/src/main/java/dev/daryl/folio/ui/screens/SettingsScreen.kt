package dev.daryl.folio.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.daryl.folio.data.AccentPalette
import dev.daryl.folio.data.AppLanguage
import dev.daryl.folio.data.DeleteBehavior
import dev.daryl.folio.data.FontChoice
import dev.daryl.folio.data.FontColorChoice
import dev.daryl.folio.data.FontScaleOption
import dev.daryl.folio.data.HomeTab
import dev.daryl.folio.data.LocalThumbnailFetcher
import dev.daryl.folio.data.NavBarAutoHide
import dev.daryl.folio.data.ThemeMode
import dev.daryl.folio.data.ViewMode
import dev.daryl.folio.ui.MainViewModel
import dev.daryl.folio.ui.components.formatSize
import dev.daryl.folio.ui.t
import dev.daryl.folio.ui.theme.swatchColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    var thumbCacheBytes by remember { mutableLongStateOf(0L) }

    BackHandler { vm.back() }

    LaunchedEffect(Unit) {
        thumbCacheBytes = withContext(Dispatchers.IO) {
            LocalThumbnailFetcher.thumbCacheDir(context).listFiles()?.sumOf { it.length() } ?: 0L
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                title = { Text(t("Settings"), fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 28.dp,
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // ---- Appearance -------------------------------------------------------------------
            item { SettingsSectionTitle(t("Appearance")) }
            item {
                SettingsCard {
                    SettingLabel(t("Language"))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppLanguage.entries) { lang ->
                            FilterChip(
                                selected = vm.appLanguage == lang,
                                onClick = {
                                    if (vm.appLanguage != lang) {
                                        vm.updateAppLanguage(lang)
                                        (context as? Activity)?.recreate()
                                    }
                                },
                                label = { Text(if (lang == AppLanguage.SYSTEM) t(lang.label) else lang.label) },
                            )
                        }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingLabel(t("Theme"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = vm.themeMode == mode,
                                onClick = { vm.updateThemeMode(mode) },
                                label = { Text(t(mode.label)) },
                            )
                        }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingSwitch(
                        title = t("Pure black (AMOLED) dark mode"),
                        subtitle = t("Uses true black surfaces when dark theme is active"),
                        checked = vm.amoledBlack,
                        onCheckedChange = { vm.toggleAmoledBlack() },
                    )

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingLabel(t("Colour palette"))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AccentPalette.entries) { palette ->
                            FilterChip(
                                selected = vm.accentPalette == palette,
                                onClick = { vm.updateAccentPalette(palette) },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(palette.swatchColor())
                                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                    )
                                },
                                label = { Text(t(palette.label)) },
                            )
                        }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingLabel(t("Font style"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FontChoice.entries.forEach { font ->
                            FilterChip(
                                selected = vm.fontChoice == font,
                                onClick = { vm.updateFontChoice(font) },
                                label = { Text(t(font.label)) },
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    SettingLabel(t("Text size"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FontScaleOption.entries.forEach { scale ->
                            FilterChip(
                                selected = vm.fontScale == scale,
                                onClick = { vm.updateFontScale(scale) },
                                label = { Text(t(scale.label)) },
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    SettingLabel(t("Font colour"))
                    val systemDark = isSystemInDarkTheme()
                    val isDarkTheme = when (vm.themeMode) {
                        ThemeMode.SYSTEM -> systemDark
                        ThemeMode.LIGHT -> false
                        ThemeMode.DARK -> true
                    }
                    val primaryColor = MaterialTheme.colorScheme.primary
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FontColorChoice.entries) { choice ->
                            FilterChip(
                                selected = vm.fontColor == choice,
                                onClick = { vm.updateFontColor(choice) },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(choice.swatchColor(isDarkTheme, primaryColor))
                                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
                                    )
                                },
                                label = { Text(t(choice.label)) },
                            )
                        }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingLabel(t("Auto-hide bottom navigation bar"))
                    Text(
                        t("Hides system navigation buttons after inactivity; swipe up from the bottom edge to show them"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NavBarAutoHide.entries.forEach { opt ->
                            FilterChip(
                                selected = vm.navBarAutoHide == opt,
                                onClick = { vm.updateNavBarAutoHide(opt) },
                                label = { Text(t(opt.label)) },
                            )
                        }
                    }
                }
            }

            // ---- Home & Gallery ---------------------------------------------------------------
            item { SettingsSectionTitle(t("Home & Gallery")) }
            item {
                SettingsCard {
                    SettingLabel(t("Start page on launch"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = vm.homeTab == HomeTab.GALLERY,
                            onClick = { vm.chooseHomeTab(HomeTab.GALLERY) },
                            label = { Text(t("Gallery")) },
                        )
                        FilterChip(
                            selected = vm.homeTab == HomeTab.RECENT,
                            onClick = { vm.chooseHomeTab(HomeTab.RECENT) },
                            label = { Text(t("Recent files")) },
                        )
                    }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingSwitch(
                        title = t("Photos & videos only in Gallery"),
                        subtitle = t("When opening a folder from Gallery, show only photos & videos (file tree always shows all files)"),
                        checked = vm.galleryMediaOnly,
                        onCheckedChange = { vm.toggleGalleryMediaOnly() },
                    )

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingSwitch(
                        title = t("Show audio/music folders in Gallery"),
                        subtitle = t("Include music album folders containing cover images"),
                        checked = vm.showAudioFolders,
                        onCheckedChange = { vm.toggleShowAudioFolders() },
                    )

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    val excludedCount = vm.hiddenGalleryFolders.size
                    val includedCount = vm.includedGalleryFolders.size
                    val manageFoldersSubtitle = when {
                        excludedCount > 0 && includedCount > 0 ->
                            t("$excludedCount excluded • $includedCount included")
                        excludedCount > 0 ->
                            t("$excludedCount excluded")
                        includedCount > 0 ->
                            t("$includedCount included")
                        else ->
                            t("Exclude or include folders in Gallery & Recent")
                    }
                    SettingsNavRow(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = t("Manage folders"),
                        subtitle = manageFoldersSubtitle,
                        onClick = { vm.openManageFolders() },
                    )
                }
            }

            // ---- Audio & Playback -------------------------------------------------------------
            item { SettingsSectionTitle(t("Audio & Playback")) }
            item {
                SettingsCard {
                    SettingSwitch(
                        title = t("Built-in audio player"),
                        subtitle = t("Play audio inside Theka with 12-band equaliser and gapless playlists (turn off to use an external player like VLC)"),
                        checked = vm.useBuiltInAudioPlayer,
                        onCheckedChange = { vm.toggleUseBuiltInAudioPlayer() },
                    )
                    if (vm.useBuiltInAudioPlayer) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        SettingsNavRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = t("12-band equaliser & sound"),
                            subtitle = t("Presets, pre-amp, limiter, ReplayGain & crossfade"),
                            onClick = { vm.openAudioPlayer(initialTab = 2) },
                        )
                    }
                }
            }

            // ---- Browsing & Files -------------------------------------------------------------
            item { SettingsSectionTitle(t("Browsing & Files")) }
            item {
                SettingsCard {
                    SettingSwitch(
                        title = t("Show hidden files"),
                        subtitle = t("Display dotfiles and hidden folders in file browser"),
                        checked = vm.showHidden,
                        onCheckedChange = { vm.toggleHidden() },
                    )

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingLabel(t("Default folder view"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = vm.viewMode == ViewMode.LIST,
                            onClick = { if (vm.viewMode != ViewMode.LIST) vm.toggleViewMode() },
                            label = { Text(t("List")) },
                        )
                        FilterChip(
                            selected = vm.viewMode == ViewMode.GRID,
                            onClick = { if (vm.viewMode != ViewMode.GRID) vm.toggleViewMode() },
                            label = { Text(t("Grid")) },
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    SettingLabel(t("Default grid columns"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 4).forEach { cols ->
                            FilterChip(
                                selected = vm.gridColumns == cols,
                                onClick = { vm.updateGridColumns(cols) },
                                label = { Text(t("$cols per row")) },
                            )
                        }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp))

                    SettingLabel(t("Delete behaviour"))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DeleteBehavior.entries) { behavior ->
                            FilterChip(
                                selected = vm.deleteBehavior == behavior,
                                onClick = { vm.updateDeleteBehavior(behavior) },
                                label = { Text(t(behavior.label)) },
                            )
                        }
                    }
                }
            }

            // ---- Storage & Security -----------------------------------------------------------
            item { SettingsSectionTitle(t("Storage & Security")) }
            item {
                SettingsCard {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Thumbnail cache"), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                t("${formatSize(thumbCacheBytes)} cached on disk"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            enabled = thumbCacheBytes > 0L,
                            onClick = {
                                vm.clearThumbnailCache()
                                thumbCacheBytes = 0L
                            },
                        ) { Text(t("Clear")) }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 6.dp))

                    SettingsNavRow(Icons.Rounded.Lock, t("Safe Vault"), t("Encrypted private folder")) { vm.openVault() }
                    SettingsNavRow(Icons.Rounded.DeleteOutline, t("Bin"), t("30-day recycle bin")) { vm.openTrash() }
                    SettingsNavRow(Icons.Rounded.CleaningServices, t("Storage analyser"), t("Large files & duplicates")) { vm.openStorageAnalyzer() }
                }
            }

            item {
                Text(
                    t("Theka 2.0  •  No ads, no trackers, 100% local"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}
