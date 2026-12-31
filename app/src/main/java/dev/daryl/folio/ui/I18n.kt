package dev.daryl.folio.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

/**
 * Lightweight, zero-overhead localisation helper supporting British English (en-GB, default)
 * and Spanish (Spain) [es-ES]. Automatically follows the phone's system locale
 * or the user's explicit override in Settings -> Appearance -> Language.
 */
object I18n {

    fun isSpanish(locale: Locale?): Boolean =
        locale?.language.equals("es", ignoreCase = true)

    fun isSpanish(context: Context): Boolean {
        val loc = context.resources.configuration.locales.get(0)
        return isSpanish(loc)
    }

    fun wrapContext(base: Context, langTag: String): Context {
        if (langTag.isBlank()) return base
        val locale = Locale.forLanguageTag(langTag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    fun tr(spanish: Boolean, en: String): String {
        if (!spanish) return en
        return ES_EXACT[en] ?: translateDynamic(en)
    }

    fun tr(context: Context, en: String): String = tr(isSpanish(context), en)

    private fun translateDynamic(en: String): String {
        // Common dynamic patterns
        REGEX_SELECTED.matchEntire(en)?.let { return "${it.groupValues[1]} seleccionados" }
        REGEX_ITEMS_PLURAL.matchEntire(en)?.let { return "${it.groupValues[1]} elementos" }
        REGEX_PER_ROW.matchEntire(en)?.let { return "${it.groupValues[1]} por fila" }
        REGEX_DELETE_Q.matchEntire(en)?.let { return "¿Borrar ${it.groupValues[1]}?" }
        REGEX_DELETE_PERM_Q.matchEntire(en)?.let { return "¿Borrar \"${it.groupValues[1]}\" permanentemente?" }
        REGEX_BATCH_RENAME.matchEntire(en)?.let { return "Renombrar en lote (${it.groupValues[1]} elementos)" }
        REGEX_COLLAGE_TITLE.matchEntire(en)?.let { return "Crear collage (${it.groupValues[1]})" }
        REGEX_CACHED_DISK.matchEntire(en)?.let { return "${it.groupValues[1]} en caché en disco" }
        REGEX_DUPLICATE_GROUPS.matchEntire(en)?.let { return "${it.groupValues[1]} grupos de duplicados" }
        REGEX_EMPTY_TRASH_MSG.matchEntire(en)?.let {
            return "Se borrarán permanentemente todos los ${it.groupValues[1]} elemento(s) de la Papelera. Esta acción no se puede deshacer."
        }
        REGEX_MOVE_TO.matchEntire(en)?.let {
            val verb = if (it.groupValues[1] == "Move") "Mover" else "Copiar"
            val n = it.groupValues[2]
            val unit = if (n == "1") "elemento" else "elementos"
            return "$verb $n $unit a…"
        }
        REGEX_TO_MOVE_COPY.matchEntire(en)?.let {
            val n = it.groupValues[1]
            val unit = if (n == "1") "elemento" else "elementos"
            val verb = if (it.groupValues[3] == "move") "mover" else "copiar"
            return "$n $unit para $verb"
        }
        REGEX_NO_CAT_FOUND.matchEntire(en)?.let {
            val cat = ES_EXACT[it.groupValues[1].replaceFirstChar { c -> c.uppercase() }]?.lowercase() ?: it.groupValues[1]
            return "No se encontraron $cat"
        }
        REGEX_NOTHING_MATCHES.matchEntire(en)?.let { return "Nada coincide con \"${it.groupValues[1]}\"" }
        REGEX_WORDS.matchEntire(en)?.let { return "Palabras: ${it.groupValues[1]}" }
        REGEX_CHARS.matchEntire(en)?.let { return "Caracteres: ${it.groupValues[1]}" }
        REGEX_PARAS.matchEntire(en)?.let { return "Párrafos: ${it.groupValues[1]}" }
        REGEX_COPIED_LABEL.matchEntire(en)?.let { return "${it.groupValues[1]} (Copiado)" }
        REGEX_EXCLUDED_VIA.matchEntire(en)?.let { return "Excluida por ${it.groupValues[1]}" }
        REGEX_EXCLUDED_MSG.matchEntire(en)?.let { return "«${it.groupValues[1]}» excluida" }
        REGEX_INCLUDED_MSG.matchEntire(en)?.let { return "«${it.groupValues[1]}» incluida" }
        REGEX_HIDDEN_GALLERY_MSG.matchEntire(en)?.let { return "«${it.groupValues[1]}» ocultada de la Galería" }
        REGEX_EXC_INC_COUNT.matchEntire(en)?.let {
            val e = it.groupValues[1]
            val i = it.groupValues[2]
            val eWord = if (e == "1") "excluida" else "excluidas"
            val iWord = if (i == "1") "incluida" else "incluidas"
            return "$e $eWord • $i $iWord"
        }
        REGEX_EXC_COUNT.matchEntire(en)?.let {
            val e = it.groupValues[1]
            return if (e == "1") "1 excluida" else "$e excluidas"
        }
        REGEX_INC_COUNT.matchEntire(en)?.let {
            val i = it.groupValues[1]
            return if (i == "1") "1 incluida" else "$i incluidas"
        }
        REGEX_ALL_COUNT.matchEntire(en)?.let { return "Todas (${it.groupValues[1]})" }
        REGEX_SHOWN_COUNT.matchEntire(en)?.let { return "Mostradas (${it.groupValues[1]})" }
        REGEX_EXCLUDED_TAB_COUNT.matchEntire(en)?.let { return "Excluidas (${it.groupValues[1]})" }
        REGEX_SUBFOLDERS.matchEntire(en)?.let { return "${it.groupValues[1]} subcarpetas" }
        REGEX_DIRECT_FILES.matchEntire(en)?.let { return "${it.groupValues[1]} archivos directos" }
        REGEX_ALL_OF.matchEntire(en)?.let { return "Todo en ${it.groupValues[1]}" }
        REGEX_TRACKS.matchEntire(en)?.let { return "${it.groupValues[1]} pistas" }
        REGEX_ADDED_TRACK_PLAYLIST.matchEntire(en)?.let { return "«${it.groupValues[1]}» añadida a la lista" }
        REGEX_ADDED_TRACKS_PLAYLIST.matchEntire(en)?.let { return "${it.groupValues[1]} pistas añadidas a la lista" }
        REGEX_ADDED_ONE_TOTAL.matchEntire(en)?.let { return "1 pista añadida a la lista (${it.groupValues[1]} en total)" }
        REGEX_ADDED_MANY_TOTAL.matchEntire(en)?.let {
            return "${it.groupValues[1]} pistas añadidas a la lista (${it.groupValues[2]} en total)"
        }
        REGEX_BT_FALLBACK.matchEntire(en)?.let {
            return "No se pudo conectar directamente con Theka en «${it.groupValues[1]}». ¿Enviar usando Bluetooth estándar (funciona con cualquier PC o teléfono)?"
        }
        REGEX_PLAYING_NEXT.matchEntire(en)?.let { return "Reproduciendo «${it.groupValues[1]}» a continuación" }
        REGEX_QUEUED_NEXT_MANY.matchEntire(en)?.let { return "${it.groupValues[1]} pistas en cola para reproducir a continuación" }
        REGEX_SAVED_PLAYLIST.matchEntire(en)?.let { return "Lista «${it.groupValues[1]}» guardada" }
        REGEX_RENAMED_PLAYLIST.matchEntire(en)?.let { return "Lista renombrada a «${it.groupValues[1]}»" }
        REGEX_DELETED_PLAYLIST.matchEntire(en)?.let { return "Lista «${it.groupValues[1]}» borrada" }
        REGEX_SAVED_EQ_PRESET.matchEntire(en)?.let { return "Preajuste «${it.groupValues[1]}» guardado" }
        return en
    }

    private val REGEX_SELECTED = Regex("""^(\d+) selected$""")
    private val REGEX_ITEMS_PLURAL = Regex("""^(\d+) items$""")
    private val REGEX_PER_ROW = Regex("""^(\d+) per row$""")
    private val REGEX_DELETE_Q = Regex("""^Delete (.+)\?$""")
    private val REGEX_DELETE_PERM_Q = Regex("""^Delete "(.+)" permanently\?$""")
    private val REGEX_BATCH_RENAME = Regex("""^Batch rename \((\d+) items\)$""")
    private val REGEX_COLLAGE_TITLE = Regex("""^Create collage \((\d+)\)$""")
    private val REGEX_CACHED_DISK = Regex("""^(.+) cached on disk$""")
    private val REGEX_DUPLICATE_GROUPS = Regex("""^(\d+) duplicate groups$""")
    private val REGEX_EMPTY_TRASH_MSG = Regex("""^All (\d+) item\(s\) in Bin will be permanently deleted\. This can't be undone\.$""")
    private val REGEX_MOVE_TO = Regex("""^(Move|Copy) (\d+) items? to…$""")
    private val REGEX_TO_MOVE_COPY = Regex("""^(\d+) items? to (move|copy)$""")
    private val REGEX_NO_CAT_FOUND = Regex("""^No (.+) found$""")
    private val REGEX_NOTHING_MATCHES = Regex("""^Nothing matches "(.+)"$""")
    private val REGEX_WORDS = Regex("""^Words: (\d+)$""")
    private val REGEX_CHARS = Regex("""^Characters: (\d+)$""")
    private val REGEX_PARAS = Regex("""^Paragraphs: (\d+)$""")
    private val REGEX_COPIED_LABEL = Regex("""^(.+) \(Copied\)$""")
    private val REGEX_EXCLUDED_VIA = Regex("""^Excluded via (.+)$""")
    private val REGEX_EXCLUDED_MSG = Regex("""^Excluded "(.+)"$""")
    private val REGEX_INCLUDED_MSG = Regex("""^Included "(.+)"$""")
    private val REGEX_HIDDEN_GALLERY_MSG = Regex("""^Hidden "(.+)" from Gallery$""")
    private val REGEX_EXC_INC_COUNT = Regex("""^(\d+) excluded • (\d+) included$""")
    private val REGEX_EXC_COUNT = Regex("""^(\d+) excluded$""")
    private val REGEX_INC_COUNT = Regex("""^(\d+) included$""")
    private val REGEX_ALL_COUNT = Regex("""^All \((\d+)\)$""")
    private val REGEX_SHOWN_COUNT = Regex("""^Shown \((\d+)\)$""")
    private val REGEX_EXCLUDED_TAB_COUNT = Regex("""^Excluded \((\d+)\)$""")
    private val REGEX_SUBFOLDERS = Regex("""^(\d+) subfolders$""")
    private val REGEX_DIRECT_FILES = Regex("""^(\d+) direct files$""")
    private val REGEX_ALL_OF = Regex("""^All of (.+)$""")
    private val REGEX_TRACKS = Regex("""^(\d+) tracks$""")
    private val REGEX_ADDED_TRACK_PLAYLIST = Regex("""^Added "(.+)" to playlist$""")
    private val REGEX_ADDED_TRACKS_PLAYLIST = Regex("""^Added (\d+) tracks to playlist$""")
    private val REGEX_ADDED_ONE_TOTAL = Regex("""^Added 1 track to playlist \((\d+) total\)$""")
    private val REGEX_ADDED_MANY_TOTAL = Regex("""^Added (\d+) tracks to playlist \((\d+) total\)$""")
    private val REGEX_BT_FALLBACK = Regex("""^Couldn't connect directly to Theka on "(.+)"\. Send using standard Bluetooth instead \(works with any PC or phone\)\?$""")
    private val REGEX_PLAYING_NEXT = Regex("""^Playing "(.+)" next$""")
    private val REGEX_QUEUED_NEXT_MANY = Regex("""^Queued (\d+) tracks to play next$""")
    private val REGEX_SAVED_PLAYLIST = Regex("""^Saved playlist "(.+)"$""")
    private val REGEX_RENAMED_PLAYLIST = Regex("""^Renamed playlist to "(.+)"$""")
    private val REGEX_DELETED_PLAYLIST = Regex("""^Deleted playlist "(.+)"$""")
    private val REGEX_SAVED_EQ_PRESET = Regex("""^Saved EQ preset "(.+)"$""")

    private val ES_EXACT: Map<String, String> = mapOf(
        // App & Navigation
        "Theka" to "Theka",
        "Gallery" to "Galería",
        "Recent" to "Recientes",
        "Recent files" to "Archivos recientes",
        "Favourites" to "Favoritos",
        "Images" to "Imágenes",
        "Videos" to "Vídeos",
        "Audio" to "Audio",
        "Albums" to "Álbumes",
        "Tracks" to "Pistas",
        "1 track" to "1 pista",
        "Docs" to "Docs",
        "Documents" to "Documentos",
        "Archives" to "Comprimidos",
        "APKs" to "APKs",
        "All" to "Todo",
        "Photos & Videos" to "Fotos y vídeos",
        "Settings" to "Ajustes",
        "Safe Vault" to "Bóveda segura",
        "Bin" to "Papelera",
        "Storage analyser" to "Analizador de almacenamiento",
        "Search" to "Buscar",
        "Home" to "Inicio",
        "Back" to "Atrás",
        "Close" to "Cerrar",
        "Cancel" to "Cancelar",
        "Done" to "Hecho",
        "Save" to "Guardar",
        "OK" to "Aceptar",
        "Delete" to "Borrar",
        "Remove" to "Quitar",
        "Clear" to "Limpiar",
        "Reset" to "Restablecer",
        "Undo" to "Deshacer",
        "Redo" to "Rehacer",
        "Apply" to "Aplicar",
        "Paste" to "Pegar",
        "1 item" to "1 elemento",
        "Today" to "Hoy",
        "Yesterday" to "Ayer",
        "This week" to "Esta semana",
        "Earlier" to "Anteriores",

        // Drawer
        "Storage" to "Almacenamiento",
        "Internal storage" to "Almacenamiento interno",
        "Pinned" to "Fijados",
        "Pinned folders" to "Carpetas fijadas",
        "Folders" to "Carpetas",
        "Tools" to "Herramientas",
        "Cleaner" to "Limpiador",
        "Encrypted private folder" to "Carpeta privada cifrada",
        "30-day recycle bin" to "Papelera de 30 días",
        "Large files & duplicates" to "Archivos grandes y duplicados",

        // Home / Browser menus & sorting
        "Date modified" to "Fecha de modificación",
        "Name" to "Nombre",
        "Size" to "Tamaño",
        "Type" to "Tipo",
        "Item count" to "Número de elementos",
        "Ascending" to "Ascendente",
        "Default home page" to "Página de inicio predeterminada",
        "Set as home" to "Establecer como inicio",
        "Photos & videos only" to "Solo fotos y vídeos",
        "Show hidden files" to "Mostrar archivos ocultos",
        "Grid view" to "Vista de cuadrícula",
        "List view" to "Vista de lista",
        "Mosaic view" to "Vista de mosaico",
        "Pin to drawer" to "Fijar en el panel",
        "Unpin folder" to "Desfijar carpeta",
        "New folder" to "Nueva carpeta",
        "Create" to "Crear",
        "Select all" to "Seleccionar todo",
        "Couldn't open folder" to "No se pudo abrir la carpeta",
        "No results" to "Sin resultados",
        "This folder is empty" to "Esta carpeta está vacía",
        "Tap + to create a folder" to "Pulsa + para crear una carpeta",
        "No photo or video folders found" to "No se encontraron carpetas con fotos o vídeos",
        "Swipe right or tap ☰ to browse your files" to "Desliza a la derecha o pulsa ☰ para explorar tus archivos",
        "Nothing here" to "Nada por aquí",
        "Nothing changed in the last 30 days" to "Sin cambios en los últimos 30 días",
        "No Favourites yet" to "Aún no hay favoritos",
        "Tap the heart on any photo or file to save it here" to "Pulsa el corazón en cualquier foto o archivo para guardarlo aquí",

        // File actions & Selection bar
        "Install" to "Instalar",
        "Browse contents" to "Explorar contenido",
        "Open with…" to "Abrir con…",
        "Show in folder" to "Mostrar en carpeta",
        "Hide from Gallery" to "Ocultar de la Galería",
        "Extract to folder" to "Extraer en carpeta",
        "Extract here" to "Extraer aquí",
        "Add to Favourites" to "Añadir a Favoritos",
        "Remove from Favourites" to "Quitar de Favoritos",
        "Unfavourite" to "Quitar favorito",
        "Share" to "Compartir",
        "Print" to "Imprimir",
        "Copy" to "Copiar",
        "Move" to "Mover",
        "Rename" to "Renombrar",
        "Batch rename" to "Renombrar en lote",
        "Rename all" to "Renombrar todo",
        "Move to Safe Vault" to "Mover a la Bóveda segura",
        "Compress to .zip" to "Comprimir a .zip",
        "Compress" to "Comprimir",
        "Create collage" to "Crear collage",
        "Details" to "Detalles",
        "Details & EXIF" to "Detalles y EXIF",
        "Delete file" to "Borrar archivo",
        "More" to "Más",
        "Info" to "Info",
        "Edit" to "Editar",
        "Play" to "Reproducir",
        "Play all" to "Reproducir todo",
        "Play next" to "Reproducir siguiente",
        "Add to playlist" to "Añadir a la lista",
        "Playlist" to "Lista de reproducción",
        "Playlists" to "Listas",
        "Player" to "Reproductor",
        "Equaliser" to "Ecualizador",
        "Minimise" to "Minimizar",
        "Stop" to "Detener",
        "Shuffle" to "Aleatorio",
        "Loop" to "Repetir",
        "Lyrics" to "Letra",
        "Track info" to "Info de la pista",
        "Loading lyrics…" to "Cargando letra…",
        "No lyrics found" to "No se encontró letra",
        "Supports embedded lyrics tags and matching .lrc files." to "Admite etiquetas de letra incrustadas y archivos .lrc.",
        "Nothing playing" to "Nada en reproducción",
        "Play an album, audio file, or saved playlist to start listening." to "Reproduce un álbum, archivo de audio o lista guardada para empezar.",
        "Resume last session" to "Reanudar última sesión",
        "Continue where you left off" to "Continuar donde lo dejaste",
        "Current playlist" to "Lista actual",
        "Saved playlists" to "Listas guardadas",
        "Save playlist" to "Guardar lista",
        "Rename playlist" to "Renombrar lista",
        "Saved as a portable .m3u8 playlist in Music/Playlists." to "Guardada como lista .m3u8 portátil en Music/Playlists.",
        "Queue is empty. Use Play or Add to playlist on any album or track." to "La cola está vacía. Usa Reproducir o Añadir a la lista en cualquier álbum o pista.",
        "No saved playlists yet. Tap Save above to save the current queue as a portable .m3u8 file." to "Aún no hay listas guardadas. Pulsa Guardar arriba para guardar la cola actual como archivo .m3u8 portátil.",
        "Move up" to "Subir",
        "Move down" to "Bajar",
        "Playlist is empty" to "La lista está vacía",
        "Couldn't save playlist" to "No se pudo guardar la lista",
        "Couldn't rename playlist" to "No se pudo renombrar la lista",
        "12-band graphic equaliser" to "Ecualizador gráfico de 12 bandas",
        "12-band equaliser & sound" to "Ecualizador de 12 bandas y sonido",
        "Presets, pre-amp, limiter, ReplayGain & crossfade" to "Preajustes, preamplificador, limitador, ReplayGain y fundido",
        "Audio & Playback" to "Audio y reproducción",
        "Built-in audio player" to "Reproductor de audio integrado",
        "Play audio inside Theka with 12-band equaliser and gapless playlists (turn off to use an external player like VLC)" to
            "Reproduce audio dentro de Theka con ecualizador de 12 bandas y listas sin pausas (desactívalo para usar un reproductor externo como VLC)",
        "Save preset" to "Guardar preajuste",
        "Save EQ preset" to "Guardar preajuste EQ",
        "Reset flat" to "Plano",
        "Flat" to "Plano",
        "Bass Boost" to "Refuerzo de graves",
        "Rock" to "Rock",
        "Pop" to "Pop",
        "Jazz" to "Jazz",
        "Classical" to "Clásica",
        "Vocal / Podcast" to "Voz / Pódcast",
        "Acoustic" to "Acústico",
        "Electronic" to "Electrónica",
        "Treble Boost" to "Refuerzo de agudos",
        "Drag any band (-12 to +12 dB) • Double-tap a band to reset to 0 dB" to
            "Arrastra cualquier banda (-12 a +12 dB) • Doble toque para volver a 0 dB",
        "Pre-amp" to "Preamplificador",
        "Anti-clipping limiter" to "Limitador anticlipping",
        "Prevents distortion when boosting bass or treble" to "Evita distorsión al realzar graves o agudos",
        "ReplayGain normalisation" to "Normalización ReplayGain",
        "Balances loudness across tracks using ReplayGain tags" to "Equilibra el volumen entre pistas mediante etiquetas ReplayGain",
        "Crossfade" to "Fundido encadenado",
        "Gapless (0s)" to "Sin pausa (0 s)",
        "Stereo balance" to "Balance estéreo",
        "Centre" to "Centro",
        "Mono audio" to "Audio mono",
        "Combine left and right channels (handy for a single earbud)" to "Combina los canales izquierdo y derecho (útil con un solo auricular)",
        "Playback speed" to "Velocidad de reproducción",
        "Normal" to "Normal",
        "Sleep timer" to "Temporizador",
        "Remaining" to "Restante",
        "minutes" to "minutos",
        "End of current track" to "Al final de la pista actual",
        "End of track" to "Fin de pista",
        "End of playlist" to "Fin de lista",
        "Turn off" to "Desactivar",
        "Artist" to "Artista",
        "Album" to "Álbum",
        "Channels" to "Canales",
        "File" to "Archivo",
        "Queued" to "En cola",
        "Queued next" to "Siguiente en cola",
        "Open player" to "Abrir reproductor",
        "Clear playlist" to "Vaciar lista",
        "Playing" to "Reproduciendo",
        "Paused" to "En pausa",
        "Pause" to "Pausa",
        "Previous" to "Anterior",
        "Next" to "Siguiente",
        "No audio tracks found" to "No se encontraron pistas de audio",
        "No audio player found" to "No se encontró ningún reproductor de audio",
        "Couldn't create playlist" to "No se pudo crear la lista de reproducción",

        // Dialogs & Destination sheet
        "Move to Bin" to "Mover a la Papelera",
        "Delete forever" to "Borrar para siempre",
        "Move to Bin (kept for 30 days so you can restore it), or delete permanently." to
            "Mover a la Papelera (se conserva 30 días para poder restaurarlo) o borrar permanentemente.",
        "Enter a base name — files will be named \"name_01\", \"name_02\", keeping their extensions." to
            "Introduce un nombre base: los archivos se llamarán «nombre_01», «nombre_02», conservando su extensión.",
        "Password required" to "Contraseña requerida",
        "Extract" to "Extraer",
        "Wrong password, try again." to "Contraseña incorrecta, inténtalo de nuevo.",
        "Calculating…" to "Calculando…",
        "Contains" to "Contiene",
        "Modified" to "Modificado",
        "Location" to "Ubicación",
        "Access" to "Acceso",
        "Calculate MD5 & SHA-256" to "Calcular MD5 y SHA-256",
        "Calculating MD5 & SHA-256…" to "Calculando MD5 y SHA-256…",
        "Quick folders" to "Carpetas rápidas",
        "Browse manually (Paste bar)" to "Explorar manualmente (barra Pegar)",
        "Navigate to any folder and tap Paste" to "Navega a cualquier carpeta y pulsa Pegar",
        "Working…" to "Procesando…",

        // Settings
        "Appearance" to "Apariencia",
        "Language" to "Idioma",
        "Theme" to "Tema",
        "System" to "Sistema",
        "Light" to "Claro",
        "Dark" to "Oscuro",
        "Pure black (AMOLED) dark mode" to "Modo oscuro negro puro (AMOLED)",
        "Uses true black surfaces when dark theme is active" to "Usa fondo negro puro cuando el tema oscuro está activo",
        "Colour palette" to "Paleta de colores",
        "Wallpaper" to "Fondo de pantalla",
        "Teal" to "Verde azulado",
        "Cobalt" to "Cobalto",
        "Coral" to "Coral",
        "Violet" to "Violeta",
        "Amber" to "Ámbar",
        "Forest" to "Bosque",
        "Font style" to "Estilo de fuente",
        "Default" to "Predeterminado",
        "Serif" to "Serif",
        "Monospace" to "Monoespaciada",
        "Text size" to "Tamaño del texto",
        "Compact" to "Compacto",
        "Large" to "Grande",
        "Font colour" to "Color de fuente",
        "High contrast" to "Alto contraste",
        "Soft" to "Suave",
        "Warm" to "Cálido",
        "Cool" to "Frío",
        "Mint" to "Menta",
        "Accent" to "Acento",
        "Auto-hide bottom navigation bar" to "Ocultar barra de navegación inferior",
        "Hides system navigation buttons after inactivity; swipe up from the bottom edge to show them" to
            "Oculta los botones de navegación tras un tiempo de inactividad; desliza desde abajo para mostrarlos",
        "Off" to "Desactivado",
        "Home & Gallery" to "Inicio y Galería",
        "Start page on launch" to "Página de inicio al abrir",
        "Photos & videos only in Gallery" to "Solo fotos y vídeos en la Galería",
        "When opening a folder from Gallery, show only photos & videos (file tree always shows all files)" to
            "Al abrir una carpeta desde la Galería, mostrar solo fotos y vídeos (el árbol de archivos siempre muestra todo)",
        "Show audio/music folders in Gallery" to "Mostrar carpetas de música en la Galería",
        "Include music album folders containing cover images" to "Incluir carpetas de álbumes de música con carátulas",
        "Hidden Gallery folders" to "Carpetas ocultas de la Galería",
        "Unhide" to "Mostrar",
        "Manage folders" to "Gestionar carpetas",
        "Exclude or include folders in Gallery & Recent" to "Excluir o incluir carpetas en Galería y Recientes",
        "Filter folders…" to "Filtrar carpetas…",
        "Excluded folders are hidden from Gallery, Recent and category tabs, but remain accessible in the file tree drawer. Included folders also scan hidden or .nomedia directories." to
            "Las carpetas excluidas se ocultan de la Galería, Recientes y pestañas de categorías, pero siguen siendo accesibles en el árbol de archivos. Las carpetas incluidas también escanean directorios ocultos o con .nomedia.",
        "Exclude folder" to "Excluir carpeta",
        "Include folder" to "Incluir carpeta",
        "Folder rules" to "Reglas de carpetas",
        "Detected folders" to "Carpetas detectadas",
        "All categories" to "Todas las categorías",
        "All folders" to "Todas las carpetas",
        "Subfolders" to "Subcarpetas",
        "1 subfolder" to "1 subcarpeta",
        "1 direct file" to "1 archivo directo",
        "No folders found" to "No se encontraron carpetas",
        "Shown" to "Mostradas",
        "Excluded" to "Excluida",
        "Included" to "Incluida",
        "No excluded folders" to "No hay carpetas excluidas",
        "No shown folders" to "No hay carpetas mostradas",
        "Reset folder filters?" to "¿Restablecer filtros de carpetas?",
        "All excluded and included folder rules will be cleared." to "Se eliminarán todas las reglas de carpetas excluidas e incluidas.",
        "Hides this folder and its subfolders" to "Oculta esta carpeta y sus subcarpetas",
        "Includes folder even if hidden or .nomedia" to "Incluye la carpeta aunque esté oculta o tenga .nomedia",
        "Show hidden folders" to "Mostrar carpetas ocultas",
        "Exclude this folder" to "Excluir esta carpeta",
        "Include this folder" to "Incluir esta carpeta",
        "Exclusion removed" to "Exclusión eliminada",
        "Included folder removed" to "Carpeta incluida eliminada",
        "Folder filters reset" to "Filtros de carpetas restablecidos",
        "Browsing & Files" to "Exploración y archivos",
        "Display dotfiles and hidden folders in file browser" to "Mostrar archivos y carpetas ocultos en el explorador",
        "Default folder view" to "Vista predeterminada de carpetas",
        "List" to "Lista",
        "Grid" to "Cuadrícula",
        "Default grid columns" to "Columnas de cuadrícula predeterminadas",
        "Delete behaviour" to "Comportamiento al borrar",
        "Ask (Bin or Forever)" to "Preguntar (Papelera o Para siempre)",
        "Always move to Bin" to "Mover siempre a la Papelera",
        "Storage & Security" to "Almacenamiento y seguridad",
        "Thumbnail cache" to "Caché de miniaturas",
        "Theka 2.0  •  No ads, no trackers, 100% local" to
            "Theka 2.0  •  Sin anuncios, sin rastreadores, 100 % local",

        // Photo Viewer & Photo Editor
        "Share without location/EXIF" to "Compartir sin ubicación/EXIF",
        "Original" to "Original",
        "Crop" to "Recortar",
        "Adjust" to "Ajustar",
        "Filters" to "Filtros",
        "Cutout" to "Recorte",
        "Add" to "Añadir",
        "Distort" to "Distorsionar",
        "Draw" to "Dibujar",
        "Text" to "Texto",
        "Free" to "Libre",
        "Brightness" to "Brillo",
        "Contrast" to "Contraste",
        "Saturation" to "Saturación",
        "Warmth" to "Calidez",
        "Vignette" to "Viñeta",
        "Vivid" to "Vívido",
        "Crisp" to "Nítido",
        "Sunset" to "Atardecer",
        "Emerald" to "Esmeralda",
        "Vintage" to "Vintage",
        "Fade" to "Desvanecido",
        "B&W" to "B/N",
        "Noir" to "Noir",
        "Sepia" to "Sepia",
        "Dramatic" to "Dramático",
        "Pen" to "Lápiz",
        "Highlight" to "Subrayador",
        "Blur" to "Desenfoque",
        "Erase" to "Borrador",
        "Hard edge" to "Borde duro",
        "Soft edge" to "Borde suave",
        "Size" to "Tamaño",
        "Freehand" to "Mano alzada",
        "Straight lines" to "Líneas rectas",
        "Undo point" to "Deshacer punto",
        "Close shape" to "Cerrar forma",
        "Keep inside" to "Conservar interior",
        "Cut inside" to "Cortar interior",
        "Blur background" to "Desenfocar fondo",
        "Trim margins" to "Recortar márgenes",
        "Redraw" to "Redibujar",
        "Pinch with 2 fingers to zoom & pan • Drag 1 finger to trace outline" to
            "Pellizca con 2 dedos para ampliar/mover • Arrastra con 1 dedo para trazar",
        "Tap corners to draw straight lines • Tap the start dot or Close shape to finish" to
            "Pulsa esquinas para trazar líneas rectas • Pulsa el punto inicial o Cerrar forma",
        "Drag near edge to nudge outline in/out • 2 fingers to zoom & pan" to
            "Arrastra cerca del borde para ajustar • 2 dedos para ampliar y mover",
        "Add cutout / image" to "Añadir recorte / imagen",
        "Add cutout or image" to "Añadir recorte o imagen",
        "Saved cutouts" to "Recortes guardados",
        "Browse all images…" to "Explorar todas las imágenes…",
        "Opacity" to "Opacidad",
        "Place saved cutouts or any image onto this photo" to "Coloca recortes guardados o cualquier imagen sobre esta foto",
        "Tap an overlay to select • Drag to move • Pinch & twist to resize/rotate" to
            "Pulsa una capa para seleccionarla • Arrastra para mover • Pellizca/gira para ajustar",
        "Warp" to "Deformar",
        "Zoom / Pan" to "Zoom / Mover",
        "Strength" to "Intensidad",
        "Add text" to "Añadir texto",
        "Edit text" to "Editar texto",
        "Type text…" to "Escribe un texto…",
        "Clear all" to "Borrar todo",
        "No box" to "Sin fondo",
        "Dark pill" to "Fondo oscuro",
        "Light pill" to "Fondo claro",
        "Speech ↙" to "Bocadillo ↙",
        "Speech ↘" to "Bocadillo ↘",
        "Thought" to "Pensamiento",
        "Drag text on the photo to move it • Tap text to edit or remove" to
            "Arrastra el texto para moverlo • Púlsalo para editarlo o quitarlo",
        "Add captions, labels, or notes anywhere on the photo" to
            "Añade títulos, etiquetas o bocadillos en cualquier parte de la foto",
        "Save edited photo" to "Guardar foto editada",
        "Save transparent cutout" to "Guardar recorte transparente",
        "Save to Cutouts" to "Guardar en Recortes",
        "Next to photo" to "Junto a la foto",
        "Save as copy" to "Guardar como copia",
        "Overwrite" to "Sobrescribir",
        "Resize for sharing (max 1920 px)" to "Redimensionar para compartir (máx. 1920 px)",
        "Discard changes?" to "¿Descartar cambios?",
        "Your edits haven't been saved." to "Tus cambios no se han guardado.",
        "Discard" to "Descartar",
        "Keep editing" to "Seguir editando",

        // Collage
        "Side by side" to "Lado a lado",
        "Vertical strip" to "Tira vertical",
        "Hero + side" to "Principal + lateral",
        "Gap" to "Espacio",
        "Corners" to "Esquinas",
        "Border" to "Borde",

        // Bin
        "Items are permanently removed after 30 days" to "Los elementos se eliminan definitivamente tras 30 días",
        "Empty" to "Vaciar",
        "Bin is empty" to "La Papelera está vacía",
        "Deleted files moved to Bin stay here for 30 days" to "Los archivos movidos a la Papelera permanecen aquí 30 días",
        "Restore" to "Restaurar",
        "Empty Bin?" to "¿Vaciar la Papelera?",
        "Empty Bin" to "Vaciar Papelera",
        "This can't be undone." to "Esta acción no se puede deshacer.",

        // Vault
        "PIN" to "PIN",
        "Pattern" to "Patrón",
        "Use fingerprint" to "Usar huella dactilar",
        "Export encrypted backup" to "Exportar copia cifrada",
        "Import backup from Downloads" to "Importar copia desde Descargas",
        "Restore to original folder" to "Restaurar a la carpeta original",
        "Change unlock method" to "Cambiar método de desbloqueo",
        "Lock vault" to "Bloquear bóveda",

        // Search, Storage Analyser, Archive, Docs, Permission
        "Search all storage & SD cards" to "Buscar en todo el almacenamiento y tarjetas SD",
        "Scanning storage…" to "Analizando almacenamiento…",
        "Bin copies" to "Enviar copias a Papelera",
        "Extract all" to "Extraer todo",
        "Word count" to "Conteo de palabras",
        "Save document" to "Guardar documento",
        "Welcome to Theka" to "Bienvenido a Theka",
        "Grant access" to "Conceder acceso",
        "To browse, move, delete and extract files anywhere on your phone and SD card, Theka needs \"All files access\". No ads, no tracking — your files stay on your device." to
            "Para explorar, mover, borrar y extraer archivos en tu teléfono y tarjeta SD, Theka necesita «Acceso a todos los archivos». Sin anuncios ni rastreo: tus archivos permanecen en tu dispositivo.",

        // ViewModel snackbar messages
        "Added to Favourites" to "Añadido a Favoritos",
        "Removed from Favourites" to "Quitado de Favoritos",
        "Recent files set as home page" to "Archivos recientes establecido como inicio",
        "Gallery set as home page" to "Galería establecida como inicio",
        "Bin emptied" to "Papelera vaciada",
        "Select 2–6 images to create a collage" to "Selecciona entre 2 y 6 imágenes para crear un collage",

        // New photo editor tools
        "Scan" to "Escanear",
        "Colour" to "Color",
        "Sharp B&W" to "B/N nítido",
        "Whiten" to "Blanquear",
        "Whitens grey paper shadows and sharpens text ready for printing" to
            "Blanquea las sombras grises del papel y realza el texto listo para imprimir",
        "Splash" to "Color",
        "Shadows" to "Sombras",
        "Highlights" to "Luces",
        "Sharpen" to "Nitidez",
        "Arrow" to "Flecha",
        "Line" to "Línea",
        "Box" to "Caja",
        "Circle" to "Círculo",
        "Heal" to "Clonar",
        "Pick source" to "Origen",
        "Heal brush" to "Pincel",
        "Tap photo to set source" to "Toca la foto para fijar el origen",
        "Brush over spot to heal" to "Pasa el dedo para retocar",
        "Eyedropper" to "Cuentagotas",
        "Tap or drag to pick colour" to "Toca o arrastra para elegir color",
        "Tap or drag on the photo to pick a colour" to "Toca o arrastra en la foto para elegir un color",
        "Tap a colour on the photo to keep it in colour while making the rest B&W" to "Toca un color en la foto para mantenerlo en color y dejar el resto en B/N",
        "Invert" to "Invertir",
        "Range" to "Rango",
        "Resolution" to "Resolución",
        "Format" to "Formato",
        "Quality" to "Calidad",
        "Estimated size" to "Tamaño estimado",
        "Brush" to "Pincel",
        "Area" to "Área",
        "New document" to "Nuevo documento",
        "Document name" to "Nombre del documento",
        "Folder" to "Carpeta",
        "Wi-Fi Transfer" to "Transferencia Wi-Fi",
        "Send over Wi-Fi" to "Enviar por Wi-Fi",
        "Stop server" to "Detener servidor",
        "Address copied" to "Dirección copiada",
        "Connect to Wi-Fi to share files with your PC or another device." to "Conéctate al Wi-Fi para compartir archivos con tu PC u otro dispositivo.",
        "Open this address in any browser on the same Wi-Fi" to "Abre esta dirección en cualquier navegador en el mismo Wi-Fi",
        "Easy address" to "Dirección fácil",
        "Direct IP (if theka.local doesn't open)" to "IP directa (si theka.local no abre)",
        "Require 4-digit PIN" to "Pedir PIN de 4 dígitos",
        "Protects access on shared Wi-Fi" to "Protege el acceso en redes Wi-Fi compartidas",
        "New PIN" to "Nuevo PIN",
        "No files queued for download (upload-only)" to "Sin archivos para descargar (solo subida)",
        "Sharing" to "Compartiendo",
        "file" to "archivo",
        "files" to "archivos",
        "Save uploads to" to "Guardar subidas en",
        "Activity" to "Actividad",
        "Change" to "Cambiar",
        "Choose upload folder" to "Elegir carpeta de destino",
        "Use this folder" to "Usar esta carpeta",
        "No subfolders" to "Sin subcarpetas",
        "Incoming file" to "Archivo entrante",
        "Accept" to "Aceptar",
        "Decline" to "Rechazar",
        "FTP Server" to "Servidor FTP",
        "FTP" to "FTP",
        "Wi-Fi" to "Wi-Fi",
        "Bluetooth" to "Bluetooth",
        "Bluetooth Transfer" to "Transferencia Bluetooth",
        "Send over Bluetooth" to "Enviar por Bluetooth",
        "Send via Bluetooth" to "Enviar por Bluetooth",
        "Close Bluetooth Transfer" to "Cerrar transferencia Bluetooth",
        "Refresh" to "Actualizar",
        "Bluetooth settings" to "Ajustes de Bluetooth",
        "Bluetooth hardware isn't available on this device." to "Este dispositivo no dispone de hardware Bluetooth.",
        "Bluetooth sharing isn't available on this device" to "No se puede compartir por Bluetooth en este dispositivo",
        "Folders can't be shared — compress them first" to "No se pueden compartir carpetas — comprímelas primero",
        "Bluetooth is turned off" to "El Bluetooth está desactivado",
        "Grant Nearby devices access for direct transfer" to "Concede acceso a Dispositivos cercanos para transferencia directa",
        "Bluetooth ready" to "Bluetooth listo",
        "Bluetooth ready to send & receive" to "Bluetooth listo para enviar y recibir",
        "Allow Nearby devices" to "Permitir dispositivos cercanos",
        "Needed to list paired devices, make your phone discoverable, and receive files directly between Theka devices." to
            "Necesario para listar dispositivos vinculados, hacer visible tu teléfono y recibir archivos directamente entre dispositivos con Theka.",
        "Grant permission" to "Conceder permiso",
        "Turn on Bluetooth to send and receive files." to "Activa el Bluetooth para enviar y recibir archivos.",
        "Enable Bluetooth" to "Activar Bluetooth",
        "Sending to" to "Enviando a",
        "Receiving from" to "Recibiendo de",
        "Select files to send over Bluetooth" to "Selecciona archivos para enviar por Bluetooth",
        "Ready to send" to "Listo para enviar",
        "Add files" to "Añadir archivos",
        "more" to "más",
        "Works with any PC, Mac, Linux machine, or phone — or tap a paired Theka phone below for direct transfer (supports APKs)." to
            "Funciona con cualquier PC, Mac, Linux o teléfono; o pulsa un teléfono vinculado con Theka abajo para transferencia directa (admite APKs).",
        "Receive files" to "Recibir archivos",
        "Make discoverable (5 min)" to "Hacer visible (5 min)",
        "Phone is now visible to nearby Bluetooth devices" to "El teléfono ahora es visible para dispositivos Bluetooth cercanos",
        "Save received files to" to "Guardar archivos recibidos en",
        "Choose receive folder" to "Elegir carpeta de recepción",
        "Theka-to-Theka transfers save to this folder; standard Bluetooth files from a PC or another phone arrive in Downloads / Bluetooth." to
            "Las transferencias entre Theka se guardan en esta carpeta; los archivos Bluetooth estándar de un PC u otro teléfono llegan a Descargas / Bluetooth.",
        "Paired devices" to "Dispositivos vinculados",
        "Pair new" to "Vincular",
        "No paired Bluetooth devices found. Tap Pair new to connect a PC or phone." to
            "No hay dispositivos Bluetooth vinculados. Pulsa Vincular para conectar un PC o teléfono.",
        "Tap for direct Theka transfer" to "Pulsa para transferencia directa con Theka",
        "Send" to "Enviar",
        "Incoming Bluetooth transfer" to "Transferencia Bluetooth entrante",
        "From" to "De",
        "Use standard Bluetooth?" to "¿Usar Bluetooth estándar?",
        "Connect to Wi-Fi to mount your phone over FTP." to "Conéctate al Wi-Fi para montar tu teléfono por FTP.",
        "FTP Server active" to "Servidor FTP activo",
        "connected" to "conectado(s)",
        "Open in your PC file manager or FileZilla" to "Ábrelo en el gestor de archivos del PC o en FileZilla",
        "Root folder" to "Carpeta raíz",
        "Require login" to "Pedir inicio de sesión",
        "Username & password required" to "Se requiere usuario y contraseña",
        "Anonymous login allowed" to "Acceso anónimo permitido",
        "User" to "Usuario",
        "New password" to "Nueva contraseña",
        "Read-only mode" to "Modo solo lectura",
        "Prevent PC from modifying or deleting files" to "Evita que el PC modifique o borre archivos",
        "Choose FTP root folder" to "Elegir carpeta raíz FTP",
        "Storage & quick folders" to "Almacenamiento y carpetas rápidas",
        "Create new folder" to "Crear nueva carpeta",
        "Create a new folder and move here" to "Crea una carpeta nueva y mueve aquí",
        "Create a new folder and copy here" to "Crea una carpeta nueva y copia aquí",
        "Choose where to create it" to "Elige dónde crearla",
        "Create here" to "Crear aquí",
        "Folder name" to "Nombre de la carpeta",
        "Folder already exists" to "La carpeta ya existe",
        "Invalid name" to "Nombre no válido",
        "root" to "raíz",
        "Set as wallpaper" to "Establecer como fondo de pantalla",
        "Tap a folder to move here" to "Toca una carpeta para mover aquí",
        "Tap a folder to copy here" to "Toca una carpeta para copiar aquí",
        "Use Choose directory or New folder below" to "Usa Elegir carpeta o Nueva carpeta abajo",
        "Choose directory" to "Elegir carpeta",
        "Recent & Pinned" to "Recientes y fijadas",
        "Move here" to "Mover aquí",
        "Copy here" to "Copiar aquí",
        "Square" to "Cuadrado",
        "Portrait" to "Vertical",
        "Landscape" to "Horizontal",
        "Hold and drag a photo onto another to swap" to "Mantén pulsada una foto y arrástrala sobre otra para intercambiarlas",
    )
}

@Composable
fun t(en: String): String {
    val loc = LocalConfiguration.current.locales.get(0)
    return I18n.tr(I18n.isSpanish(loc), en)
}
