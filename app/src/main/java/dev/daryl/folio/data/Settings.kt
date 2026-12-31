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
    ASK("Ask (Bin or Forever)"),
    ALWAYS_TRASH("Always move to Bin"),
}

enum class NavBarAutoHide(val label: String, val timeoutMs: Long) {
    OFF("Off", 0L),
    SECONDS_3("3s", 3_000L),
    SECONDS_5("5s", 5_000L),
    SECONDS_10("10s", 10_000L),
}

enum class AppLanguage(val label: String, val tag: String) {
    SYSTEM("System", ""),
    ENGLISH("English (UK)", "en-GB"),
    SPANISH("Español (España)", "es-ES"),
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("folio", Context.MODE_PRIVATE)

    private inline fun <reified T : Enum<T>> getEnum(key: String, default: T): T {
        val raw = prefs.getString(key, null) ?: return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    var showHidden: Boolean
        get() = prefs.getBoolean("show_hidden", false)
        set(v) = prefs.edit().putBoolean("show_hidden", v).apply()

    var viewMode: ViewMode
        get() = getEnum("view_mode", ViewMode.LIST)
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
        val default = if (section == "Today" || section == "Yesterday" || section == "cat_AUDIO") 2 else 3
        return prefs.getInt("recent_cols_$section", default).coerceIn(2, 4)
    }

    fun setRecentSectionColumns(section: String, cols: Int) {
        prefs.edit().putInt("recent_cols_$section", cols.coerceIn(2, 4)).apply()
    }

    var galleryColumns: Int
        get() = prefs.getInt("gallery_columns", 2).coerceIn(2, 4)
        set(v) = prefs.edit().putInt("gallery_columns", v.coerceIn(2, 4)).apply()

    var themeMode: ThemeMode
        get() = getEnum("theme_mode", ThemeMode.SYSTEM)
        set(v) = prefs.edit().putString("theme_mode", v.name).apply()

    var amoledBlack: Boolean
        get() = prefs.getBoolean("amoled_black", false)
        set(v) = prefs.edit().putBoolean("amoled_black", v).apply()

    var accentPalette: AccentPalette
        get() = getEnum("accent_palette", AccentPalette.DYNAMIC)
        set(v) = prefs.edit().putString("accent_palette", v.name).apply()

    var fontChoice: FontChoice
        get() = getEnum("font_choice", FontChoice.SYSTEM)
        set(v) = prefs.edit().putString("font_choice", v.name).apply()

    var fontScale: FontScaleOption
        get() = getEnum("font_scale", FontScaleOption.DEFAULT)
        set(v) = prefs.edit().putString("font_scale", v.name).apply()

    var fontColor: FontColorChoice
        get() = getEnum("font_color", FontColorChoice.DEFAULT)
        set(v) = prefs.edit().putString("font_color", v.name).apply()

    var deleteBehavior: DeleteBehavior
        get() = getEnum("delete_behavior", DeleteBehavior.ASK)
        set(v) = prefs.edit().putString("delete_behavior", v.name).apply()

    var navBarAutoHide: NavBarAutoHide
        get() = getEnum("nav_bar_auto_hide", NavBarAutoHide.OFF)
        set(v) = prefs.edit().putString("nav_bar_auto_hide", v.name).apply()

    var appLanguage: AppLanguage
        get() = getEnum("app_language", AppLanguage.SYSTEM)
        set(v) = prefs.edit().putString("app_language", v.name).apply()

    var homeTab: HomeTab
        get() = getEnum("home_tab", HomeTab.GALLERY)
        set(v) = prefs.edit().putString("home_tab", v.name).apply()

    var galleryViewMode: ViewMode
        get() = getEnum("gallery_view_mode", ViewMode.GRID)
        set(v) = prefs.edit().putString("gallery_view_mode", v.name).apply()

    var recentViewMode: ViewMode
        get() = getEnum("recent_view_mode", ViewMode.GRID)
        set(v) = prefs.edit().putString("recent_view_mode", v.name).apply()

    fun folderSortOrder(path: String, defaultOrder: SortOrder): SortOrder {
        val byKey = "folder_sort_by_$path"
        if (!prefs.contains(byKey)) return defaultOrder
        return SortOrder(
            by = getEnum(byKey, defaultOrder.by),
            ascending = prefs.getBoolean("folder_sort_asc_$path", defaultOrder.ascending),
        )
    }

    fun setFolderSortOrder(path: String, order: SortOrder) {
        prefs.edit()
            .putString("folder_sort_by_$path", order.by.name)
            .putBoolean("folder_sort_asc_$path", order.ascending)
            .apply()
    }

    var homeSortOrder: HomeSortOrder
        get() = HomeSortOrder(
            by = getEnum("home_sort_by", HomeSortBy.DATE),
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

    var includedGalleryFolders: Set<String>
        get() = prefs.getStringSet("included_gallery_folders", emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet("included_gallery_folders", v).apply()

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

    var bluetoothReceiveDir: String?
        get() = prefs.getString("bluetooth_receive_dir", null)?.takeIf { it.isNotBlank() }
        set(v) = prefs.edit().putString("bluetooth_receive_dir", v).apply()

    var nowPlayingXFraction: Float
        get() = prefs.getFloat("now_playing_x_frac", 0.5f).coerceIn(0f, 1f)
        set(v) = prefs.edit().putFloat("now_playing_x_frac", v.coerceIn(0f, 1f)).apply()

    var nowPlayingYFraction: Float
        get() = prefs.getFloat("now_playing_y_frac", 1f).coerceIn(0f, 1f)
        set(v) = prefs.edit().putFloat("now_playing_y_frac", v.coerceIn(0f, 1f)).apply()

    // ---- Built-in Audio Player & 12-Band Equaliser ----------------------------------------

    var useBuiltInAudioPlayer: Boolean
        get() = prefs.getBoolean("use_builtin_audio_player", true)
        set(v) = prefs.edit().putBoolean("use_builtin_audio_player", v).apply()

    var audioShuffle: Boolean
        get() = prefs.getBoolean("audio_shuffle", false)
        set(v) = prefs.edit().putBoolean("audio_shuffle", v).apply()

    var audioRepeatMode: String
        get() = prefs.getString("audio_repeat_mode", "OFF") ?: "OFF"
        set(v) = prefs.edit().putString("audio_repeat_mode", v).apply()

    var audioPlaybackSpeed: Float
        get() = prefs.getFloat("audio_playback_speed", 1.0f).coerceIn(0.5f, 2.0f)
        set(v) = prefs.edit().putFloat("audio_playback_speed", v.coerceIn(0.5f, 2.0f)).apply()

    var audioCrossfadeSec: Int
        get() = prefs.getInt("audio_crossfade_sec", 0).coerceIn(0, 5)
        set(v) = prefs.edit().putInt("audio_crossfade_sec", v.coerceIn(0, 5)).apply()

    var audioReplayGain: Boolean
        get() = prefs.getBoolean("audio_replay_gain", true)
        set(v) = prefs.edit().putBoolean("audio_replay_gain", v).apply()

    var eqEnabled: Boolean
        get() = prefs.getBoolean("eq_enabled", false)
        set(v) = prefs.edit().putBoolean("eq_enabled", v).apply()

    var eqBandGainsDb: List<Float>
        get() {
            val raw = prefs.getString("eq_band_gains", null) ?: return List(12) { 0f }
            val parsed = raw.split(",").mapNotNull { it.toFloatOrNull()?.coerceIn(-12f, 12f) }
            return if (parsed.size == 12) parsed else List(12) { 0f }
        }
        set(v) {
            val encoded = v.take(12).joinToString(",") { "%.1f".format(java.util.Locale.US, it.coerceIn(-12f, 12f)) }
            prefs.edit().putString("eq_band_gains", encoded).apply()
        }

    var eqPreampDb: Float
        get() = prefs.getFloat("eq_preamp_db", 0f).coerceIn(-12f, 12f)
        set(v) = prefs.edit().putFloat("eq_preamp_db", v.coerceIn(-12f, 12f)).apply()

    var eqPresetName: String
        get() = prefs.getString("eq_preset_name", "Flat") ?: "Flat"
        set(v) = prefs.edit().putString("eq_preset_name", v).apply()

    var eqCustomPresets: String
        get() = prefs.getString("eq_custom_presets", "") ?: ""
        set(v) = prefs.edit().putString("eq_custom_presets", v).apply()

    var eqLimiterEnabled: Boolean
        get() = prefs.getBoolean("eq_limiter_enabled", true)
        set(v) = prefs.edit().putBoolean("eq_limiter_enabled", v).apply()

    var audioBalance: Float
        get() = prefs.getFloat("audio_balance", 0f).coerceIn(-1f, 1f)
        set(v) = prefs.edit().putFloat("audio_balance", v.coerceIn(-1f, 1f)).apply()

    var audioMono: Boolean
        get() = prefs.getBoolean("audio_mono", false)
        set(v) = prefs.edit().putBoolean("audio_mono", v).apply()

    val savedAudioQueuePaths: List<String>
        get() = prefs.getString("saved_audio_queue", "")
            ?.split("\n")
            ?.filter { it.isNotBlank() }
            ?: emptyList()

    val savedAudioIndex: Int
        get() = prefs.getInt("saved_audio_index", 0).coerceAtLeast(0)

    val savedAudioPositionMs: Long
        get() = prefs.getLong("saved_audio_position_ms", 0L).coerceAtLeast(0L)

    fun saveAudioSession(paths: List<String>, index: Int, positionMs: Long) {
        prefs.edit()
            .putString("saved_audio_queue", paths.take(500).joinToString("\n"))
            .putInt("saved_audio_index", index.coerceAtLeast(0))
            .putLong("saved_audio_position_ms", positionMs.coerceAtLeast(0L))
            .apply()
    }
}
