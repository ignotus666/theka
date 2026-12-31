# Theka

A fast, ad-free, tracker-free Android **gallery, file manager, built-in audio player with 12-band equaliser, photo & document editor, encrypted Safe Vault, and local LAN / Bluetooth file transfer** app built with Kotlin and Jetpack Compose.

> **100% local & private** — no ads, no analytics, no cloud accounts. Network access is used strictly on your local Wi-Fi when you explicitly start **Wi-Fi Transfer** or the **FTP Server**.

---

## Screenshots

<p align="center">
  <img src="screenshots/gallery.png" alt="Gallery Home" title="Gallery Home" width="172" />
  <img src="screenshots/drawer.png" alt="File Tree & Tools" title="File Tree & Tools" width="172" />
  <img src="screenshots/editor.png" alt="Photo Editor" title="Photo Editor" width="172" />
  <img src="screenshots/wifi_transfer.png" alt="Wi-Fi Transfer" title="Wi-Fi Transfer" width="172" />
  <img src="screenshots/ftp_server.png" alt="FTP Server" title="FTP Server" width="172" />
</p>
<p align="center">
  <sub>Gallery Home &nbsp;•&nbsp; File Tree &amp; Safe Vault &nbsp;•&nbsp; Photo Editor &nbsp;•&nbsp; Wi-Fi Transfer &nbsp;•&nbsp; FTP Server</sub>
</p>

---

## Features

### Gallery & Recents
- **Gallery Home**: Detects photo & video folders, supports Mosaic and List views, per-folder sorting (e.g. photos by date, album folders by name), hierarchical **Manage folders** (include/exclude folders across Gallery, Recent, and all categories, including `.nomedia` directories), and optionally excluding audio-album cover folders.
- **Configurable Home Screen**: Set either **Gallery** or **Recent files** as your default home screen.
- **Smart Grids**: Pinch-to-resize tiles per row independently per folder, per category pill, and per Recent day section (*Today*, *Yesterday*, *This week*, *Earlier*), with automatic column scaling in landscape.
- **Smooth Navigation**: Mode-isolated sideways swiping across category pills, auto-scrolling pill strip, translucent floating header, and a smooth fast-scrollbar.
- **Favourites & 30-Day Recycle Bin**: Star files into Favourites (with multi-select Unfavourite), or move deleted items to a 30-day Bin with thumbnail previews.

### Built-in Audio Player & Album Library
- **Album Cover Grouping & Saved Playlists**: In the **Audio** section, folders with cover artwork (external cover images such as `cover.jpg` / `folder.jpg` or embedded track artwork) are grouped into **Albums** with cover art and track counts, loose files are listed under **Tracks**, and saved `.m3u8` playlists appear at the top for 1-tap playback alongside a **Resume last session** shortcut.
- **Native Gapless Playback (Media3 ExoPlayer)**: Plays **MP3, FLAC (incl. 24-bit Hi-Res), WAV, OGG Vorbis, Opus, AAC/M4A, AIFF, and Matroska/WebM** directly inside Theka with true gapless transitions, lock-screen & Bluetooth/car-stereo `MediaSession` controls, audio focus handling, and auto-pause on headphone disconnect. *(Optional toggle in **Settings → Audio & Playback** to hand off to an external player like VLC instead.)*
- **Movable Mini Now Playing Bar**: Starts compact on browsing screens with artwork, live track title, animated equaliser bars, **scrubbable progress bar**, inline **Previous / Play–Pause / Next** controls, and a **Playlist (`≡`)** badge. Drag the bar anywhere on screen so it never blocks files, or tap it to maximise into the full player.
- **Maximised Player, Queue & Portable Playlists**: Full controls (**Play, Pause, Stop, Shuffle, Repeat Off/All/One, Previous/Next, ±15 s jump, playback speed `0.5×–2.0×`, sleep timer with gentle fade-out**), live synced **`.lrc` & embedded lyrics viewer**, technical format info (`FLAC • 24-bit • 96 kHz`), **Play next** & **Add to playlist**, reorderable queue, and portable **`.m3u8` playlist saving** to `Music/Playlists`.
- **12-Band Graphic Equaliser & DSP Sound Engine**: Pure-Kotlin real-time **12-band EQ** (`32 Hz` to `16 kHz`, `-12` to `+12 dB`) with 10 built-in presets (*Flat*, *Bass Boost*, *Rock*, *Pop*, *Jazz*, *Classical*, *Vocal / Podcast*, *Acoustic*, *Electronic*, *Treble Boost*), **save/delete custom presets**, **pre-amp slider**, **soft anti-clipping limiter**, **ReplayGain** loudness normalisation, **crossfade** (`Gapless` or `1–5 s`), **stereo balance**, and **mono downmix**.

### File Manager
- **Side-Drawer File Tree**: Swipe from the left edge to browse Internal Storage, SD cards, and USB OTG volumes, plus pinned folders.
- **Full File Operations**: Multi-select, 1-tap **Move / Copy to…** sheet (recent, pinned & quick folders), batch rename, create folders & new documents, global search, and MD5 / SHA-256 checksums.
- **Archives**: Browse inside, extract, and compress `.zip` (including password-protected), `.7z`, `.rar`, and `.tar.*` archives.
- **APK Installer**: Install `.apk` files directly and register Theka as an `Open with` handler for APKs received from other apps.
- **Storage Analyser & Printing**: Inspect storage usage/duplicates and print photos, PDFs, and documents directly to network printers.

### Built-in Photo Viewer & Editor
- **Viewer**: Smooth 3-step proportional double-tap zoom (`1× → ~2.8× → 8×`), pinch zoom & twist-to-rotate, auto-hiding overlays, animated GIF & WebP playback, inline video previews (handed off to your preferred player like VLC), EXIF viewer, strip-EXIF sharing, and a `⋮` menu shortcut to Google Lens / OCR.
- **Editor** *(with 30-step global Undo/Redo & orientation-safe state)*:
  - **Crop & Transform**: Aspect ratios, free crop handles, rotate, flip.
  - **Adjust & Filters**: Brightness, Contrast, Shadows, Highlights, Saturation, Warmth, Sharpen, Vignette, preset filters, and **Colour Splash** (selective colour).
  - **Document Scan & Whiten**: Cleans up photographed pages by flattening uneven lighting and whitening grey paper shadows to pure white ready for printing (**Colour**, **B&W**, and **Sharp B&W** modes with **Whiten** and **Contrast** sliders).
  - **Cutout & Background Blur**: Freehand & straight-line Polygon tracing, floating magnifier loupe, 2-finger zoom/pan, outline Nudge refinement, Keep/Cut/Blur Background bokeh, Soft Edge, Trim Margins, and transparent PNG export.
  - **Add & Distort**: Overlay saved cutouts or images; 32×32 mesh warp (2-finger squeeze/stretch & 1-finger push).
  - **Draw & Annotate**: Pen, Highlighter, Shapes & Arrows (Arrow, Line, Box, Circle), **Clone / Healing Brush**, progressive 5-level **Blur** (Brush, Box, Circle, and Freehand Area), Hard/Soft **Erase**, Eyedropper colour picker, Text & Speech/Thought Bubbles.
  - **Collage & Export**: Quick 2–6 photo Collage / Stitch, plus **Resize & Compress on Save** (resolution, JPG/WebP/PNG format, quality slider, and live estimated file size).

### Document Viewer & Editor
- View **PDFs** (zoom & pan), spreadsheets (`.xlsx`, `.ods`), presentations (`.pptx`), and `.rtf`.
- Create and edit **`.txt`**, **`.md`**, **`.docx`**, and **`.odt`** documents directly in the app with word count stats.

### Safe Vault
- Private, AES-GCM encrypted storage hidden from other apps and MediaStore, unlocked via **PIN**, **swipe pattern**, or **fingerprint / biometrics**.
- Export and restore portable AES-256 encrypted `.zip` backups (openable with 7-Zip, WinRAR, or Theka).

### Local LAN & Bluetooth File Transfer
- **Wi-Fi Transfer** (`http://theka.local:8080`): Share files from Android's **Share** sheet or the side drawer to any browser on your LAN. Features 4-stream parallel downloads, drag-and-drop PC → Phone uploads with **Accept / Decline** approval, live browser progress & auto-updating file list, QR code, optional 4-digit PIN, and persistent upload folder.
- **Built-in FTP Server** (`ftp://theka.local:2121`): Mount your phone directly in Linux (Nemo, Nautilus, Dolphin, Thunar), Windows Explorer, or FileZilla for direct-to-disk transfers (`PASV`/`EPSV`, `UTF-8`, `MLSD`/`LIST`), with selectable root folder, optional login, and read-only mode.
- **Bluetooth Transfer**: Accessible alongside Wi-Fi and FTP in the side drawer (and via **Send over Bluetooth** in file menus and multi-select). Send files to any PC, Mac, Linux machine, or phone via standard Bluetooth, make your phone discoverable to receive files (with live incoming-file monitoring), or transfer any file type—including `.apk` files—directly between two Theka phones over Bluetooth with **Accept / Decline** prompts, live progress, and a selectable receive folder.

### Customisation & Languages
- Light, Dark, and System themes, accent & font colour presets, optional auto-hiding bottom navigation bar, and full **English (UK)** & **Spanish (Spain)** translations.

---

## Download

Grab the latest signed APK from [**Releases**](https://github.com/ignotus666/theka/releases/latest) (`Theka-2.0.apk`).

---

## Building from Source

### Requirements
- **JDK 17+** (tested with JDK 17–25)
- **Android SDK** (`compileSdk 37`, `minSdk 26`, `targetSdk 36`)

### Build commands
```bash
# Debug APK
./gradlew assembleDebug

# Release APK (falls back to debug signing if keystore.properties is absent)
./gradlew assembleRelease
```

To sign release builds with your own key, create a `keystore.properties` file in the project root (ignored by git):
```properties
storeFile=your-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```
The release build automatically copies the signed APK to `dist/Theka-2.0.apk`.

---

## Permissions

| Permission | Purpose |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` | Full file manager access across Internal Storage & SD cards |
| `REQUEST_INSTALL_PACKAGES` | Install `.apk` files directly from Theka |
| `USE_BIOMETRIC` | Optional fingerprint/biometric unlock for Safe Vault |
| `INTERNET`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`, `WAKE_LOCK` | Local-only Wi-Fi Transfer HTTP server, FTP server, and `theka.local` mDNS responder (only active while those screens are open) |
| `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE` *(or legacy `BLUETOOTH` / `BLUETOOTH_ADMIN` on Android 8–11)* | Optional Bluetooth file transfer (listing paired devices, discoverability, and direct Theka-to-Theka transfers while the Bluetooth Transfer screen is open) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS` | Built-in audio player background playback and lock-screen / notification shade media controls |

---

## Licence

Released under the [MIT Licence](LICENSE).
