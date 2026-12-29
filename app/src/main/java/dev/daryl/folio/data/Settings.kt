package dev.daryl.folio.data

import android.content.Context

enum class ViewMode { LIST, GRID }
enum class HomeTab { GALLERY, RECENT }
enum class HomeSortBy { DATE, NAME, COUNT }
data class HomeSortOrder(val by: HomeSortBy = HomeSortBy.DATE, val ascending: Boolean = false)

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class AccentPalette(val label: String) {
    DYNAMIC("Wallpaper"),
    TEAL("Teal"),
    COBALT("Cobalt"),
    CORAL("Coral"),
    VIOLET("Violet"),
    AMBER("Amber"),
    FOREST("Forest"),
}

enum class FontChoice(val label: String) {
    SYSTEM("Default"),
    SERIF("Serif"),
    MONOSPACE("Monospace"),
}

enum class FontScaleOption(val label: String, val multiplier: Float) {
    COMPACT("Compact", 0.90f),
    DEFAULT("Default", 1.00f),
    LARGE("Large", 1.14f),
}

enum class FontColorChoice(val label: String) {
    DEFAULT("Default"),
    HIGH_CONTRAST("High contrast"),
    SOFT("Soft"),
    WARM("Warm"),
    COOL("Cool"),
    MINT("Mint"),
    ACCENT("Accent"),
}

enum class DeleteBehavior(val label: String) {
    ASK("Ask (Trash or Forever)"),
    ALWAYS_TRASH("Always move to Trash"),
}

enum class NavBarAutoHide(val label: String, val timeoutMs: Long) {
    OFF("Off", 0L),
    SECONDS_3("3s", 3_000L),
    SECONDS_5("5s", 5_000L),
    SECONDS_10("10s", 10_000L),
}

enum class AppLanguage(val label: String, val tag: String) {
    SYSTEM("System", ""),
    ENGLISH("English", "en"),
    SPANISH("Español (España)", "es-ES"),
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("folio", Context.MODE_PRIVATE)

    var showHidden: Boolean
        get() = prefs.getBoolean("show_hidden", false)
        set(v) = prefs.edit().putBoolean("show_hidden", v).apply()

    var viewMode: ViewMode
        get() = runCatching { ViewMode.valueOf(prefs.getString("view_mode", null)!!) }.getOrDefault(ViewMode.LIST)
        set(v) = prefs.edit().putString("view_mode", v.name).apply()

    var gridColumns: Int
        get() = prefs.getInt("grid_columns", 3).coerceIn(2, 4)
        set(v) = prefs.edit().putInt("grid_columns", v.coerceIn(2, 4)).apply()

    fun folderGridColumns(path: String): Int =
        prefs.getInt("folder_cols_$path", gridColumns).coerceIn(2, 4)

    fun setFolderGridColumns(path: String, cols: Int) {
        prefs.edit().putInt("folder_cols_$path", cols.coerceIn(2, 4)).apply()
    }

    fun recentSectionColumns(section: String): Int {
        val default = if (section == "Today" || section == "Yesterday") 2 else 3
        return prefs.getInt("recent_cols_$section", default).coerceIn(2, 4)
    }

    fun setRecentSectionColumns(section: String, cols: Int) {
        prefs.edit().putInt("recent_cols_$section", cols.coerceIn(2, 4)).apply()
    }

    var galleryColumns: Int
        get() = prefs.getInt("gallery_columns", 2).coerceIn(2, 4)
        set(v) = prefs.edit().putInt("gallery_columns", v.coerceIn(2, 4)).apply()

    var themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", null)!!) }.getOrDefault(ThemeMode.SYSTEM)
        set(v) = prefs.edit().putString("theme_mode", v.name).apply()

    var amoledBlack: Boolean
        get() = prefs.getBoolean("amoled_black", false)
        set(v) = prefs.edit().putBoolean("amoled_black", v).apply()

    var accentPalette: AccentPalette
        get() = runCatching { AccentPalette.valueOf(prefs.getString("accent_palette", null)!!) }.getOrDefault(AccentPalette.DYNAMIC)
        set(v) = prefs.edit().putString("accent_palette", v.name).apply()

    var fontChoice: FontChoice
        get() = runCatching { FontChoice.valueOf(prefs.getString("font_choice", null)!!) }.getOrDefault(FontChoice.SYSTEM)
        set(v) = prefs.edit().putString("font_choice", v.name).apply()

    var fontScale: FontScaleOption
        get() = runCatching { FontScaleOption.valueOf(prefs.getString("font_scale", null)!!) }.getOrDefault(FontScaleOption.DEFAULT)
        set(v) = prefs.edit().putString("font_scale", v.name).apply()

    var fontColor: FontColorChoice
        get() = runCatching { FontColorChoice.valueOf(prefs.getString("font_color", null)!!) }.getOrDefault(FontColorChoice.DEFAULT)
        set(v) = prefs.edit().putString("font_color", v.name).apply()

    var deleteBehavior: DeleteBehavior
        get() = runCatching { DeleteBehavior.valueOf(prefs.getString("delete_behavior", null)!!) }.getOrDefault(DeleteBehavior.ASK)
        set(v) = prefs.edit().putString("delete_behavior", v.name).apply()

    var navBarAutoHide: NavBarAutoHide
        get() = runCatching { NavBarAutoHide.valueOf(prefs.getString("nav_bar_auto_hide", null)!!) }.getOrDefault(NavBarAutoHide.OFF)
        set(v) = prefs.edit().putString("nav_bar_auto_hide", v.name).apply()

    var appLanguage: AppLanguage
        get() = runCatching { AppLanguage.valueOf(prefs.getString("app_language", null)!!) }.getOrDefault(AppLanguage.SYSTEM)
        set(v) = prefs.edit().putString("app_language", v.name).apply()

    var homeTab: HomeTab
        get() = runCatching { HomeTab.valueOf(prefs.getString("home_tab", null)!!) }.getOrDefault(HomeTab.GALLERY)
        set(v) = prefs.edit().putString("home_tab", v.name).apply()

    var galleryViewMode: ViewMode
        get() = runCatching { ViewMode.valueOf(prefs.getString("gallery_view_mode", null)!!) }.getOrDefault(ViewMode.GRID)
        set(v) = prefs.edit().putString("gallery_view_mode", v.name).apply()

    var recentViewMode: ViewMode
        get() = runCatching { ViewMode.valueOf(prefs.getString("recent_view_mode", null)!!) }.getOrDefault(ViewMode.GRID)
        set(v) = prefs.edit().putString("recent_view_mode", v.name).apply()

    var sortOrder: SortOrder
        get() = SortOrder(
            by = runCatching { SortBy.valueOf(prefs.getString("sort_by", null)!!) }.getOrDefault(SortBy.NAME),
            ascending = prefs.getBoolean("sort_asc", true),
        )
        set(v) = prefs.edit().putString("sort_by", v.by.name).putBoolean("sort_asc", v.ascending).apply()

    var homeSortOrder: HomeSortOrder
        get() = HomeSortOrder(
            by = runCatching { HomeSortBy.valueOf(prefs.getString("home_sort_by", null)!!) }.getOrDefault(HomeSortBy.DATE),
            ascending = prefs.getBoolean("home_sort_asc", false),
        )
        set(v) = prefs.edit().putString("home_sort_by", v.by.name).putBoolean("home_sort_asc", v.ascending).apply()

    /** When true, folders opened from the Gallery mosaic filter to photos & videos only. */
    var galleryMediaOnly: Boolean
        get() = prefs.getBoolean("gallery_media_only", true)
        set(v) = prefs.edit().putBoolean("gallery_media_only", v).apply()

    var showAudioFolders: Boolean
        get() = prefs.getBoolean("show_audio_folders", false)
        set(v) = prefs.edit().putBoolean("show_audio_folders", v).apply()

    var pinnedFolders: List<String>
        get() = prefs.getString("pinned_folders", "")
            ?.split("\n")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        set(v) = prefs.edit().putString("pinned_folders", v.distinct().joinToString("\n")).apply()

    var hiddenGalleryFolders: Set<String>
        get() = prefs.getStringSet("hidden_gallery_folders", emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet("hidden_gallery_folders", v).apply()

    var favorites: Set<String>
        get() = prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet("favorites", v).apply()

    var recentDestinations: List<String>
        get() = prefs.getString("recent_destinations", "")
            ?.split("\n")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        set(v) = prefs.edit().putString("recent_destinations", v.distinct().take(5).joinToString("\n")).apply()

    var wifiUploadDir: String?
        get() = prefs.getString("wifi_upload_dir", null)?.takeIf { it.isNotBlank() }
        set(v) = prefs.edit().putString("wifi_upload_dir", v).apply()

    var ftpRootDir: String?
        get() = prefs.getString("ftp_root_dir", null)?.takeIf { it.isNotBlank() }
        set(v) = prefs.edit().putString("ftp_root_dir", v).apply()
}
