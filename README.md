# Theka

A fast, ad-free, tracker-free Android **gallery, file manager, photo & document editor, encrypted Safe Vault, and local LAN file transfer** app built with Kotlin and Jetpack Compose.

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

### Audio Library & Album Playback
- **Album Cover Grouping**: In the **Audio** section, folders with cover artwork (external cover images such as `cover.jpg` / `folder.jpg` or embedded track artwork) are grouped into **Albums** showing cover art and track counts, while loose audio files remain listed individually under **Tracks**.
- **1-Tap Album Playback & Add to Playlist**: Play an entire album—or multiple selected albums or tracks—directly in your preferred external player (such as **VLC**, Poweramp, Musicolet, or Foobar2000) via an auto-generated UTF-8 `.m3u8` playlist (with multi-file fallback). Use **Add to playlist** from the selection bar, any audio file or album's `⋮` menu, or an audio folder's top menu to build a queue before playing or append albums and tracks to the end of the active playlist without interrupting the current song. Playlists follow each folder's saved sort order and include multi-disc subfolders (e.g. `Disc 1`, `Disc 2`).
- **Floating Now Playing Bar**: While audio is playing or queued in Theka, a movable, draggable bar appears on browsing screens showing cover artwork, the **current track title**, **album name**, animated equaliser bars, and a **live track progress bar** with elapsed/total time. Drag the bar anywhere on screen so it never blocks files, use the inline **Previous / Play–Pause / Next** controls, tap the **Playlist (`≡`)** badge to inspect, jump to, or remove queued tracks, or tap the bar to jump straight into your media player—requiring no extra permissions.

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

---

## Licence

Released under the [MIT Licence](LICENSE).
