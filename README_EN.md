<div align="center">

<img src="desktopApp/src/main/resources/icons/shiori_icon.ico" width="128" height="128" alt="Shiori DCIM Icon" />

<h1>Shiori DCIM</h1>

<p><strong>Cross-platform (Windows + Android) lossless media migration, timestamp repair &amp; minimalist gallery workbench</strong></p>

<p>
  <a href="https://github.com/NanodaOvO/Shiori-DCIM/releases">Download</a> ·
  <a href="USER_GUIDE.md">User Guide (ZH)</a> ·
  <a href="#-key-features">Features</a> ·
  <a href="#-release-packages">Packages</a> ·
  <a href="#-building-from-source">Build</a> ·
  <a href="#-license">License</a>
</p>

<p>
  <a href="https://github.com/NanodaOvO/Shiori-DCIM/releases">
    <img src="https://img.shields.io/badge/release-v0.4.5-6C63FF?style=flat" alt="Release v0.4.5" />
  </a>
  <img src="https://img.shields.io/badge/Kotlin_Multiplatform-2.1-7F52FF?style=flat&logo=kotlin&logoColor=white" alt="Kotlin Multiplatform 2.1" />
  <img src="https://img.shields.io/badge/Compose_Multiplatform-1.7-4285F4?style=flat&logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform 1.7" />
  <img src="https://img.shields.io/badge/Windows-10%20%7C%2011-0078D6?style=flat&logo=windows&logoColor=white" alt="Windows 10 | 11" />
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/license-GPL--3.0-E8792F?style=flat" alt="License GPL-3.0" />
  </a>
</p>

<p>
  <a href="README.md">简体中文</a> · <strong>English</strong>
</p>

</div>

---

## 💡 Why Shiori DCIM?

Moving a photo library from iPhone to Android—or organizing years of multi-device backups—regularly runs into four frustrating issues:

1. **Broken dates & locations after migration**: `.MOV` videos and Live Photos lose capture times, GPS locations, or motion playback when copied to Android.
2. **Missing embedded timestamps**: Messenger downloads, re-encoded clips, and export-tool dumps lack EXIF / MP4 `mvhd` timestamps, scrambling gallery timelines.
3. **Slow & destructive Windows MTP**: Browsing 30,000+ photos over MTP stalls and resets file modification times on copy.
4. **Bloated stock Android galleries**: Cluttered AI tabs and rigid 3–4 column grids slow down browsing and original-quality picking in third-party apps.

**Shiori DCIM** combines a shared **Kotlin Multiplatform** core with a **portable Windows desktop workbench** and a **lightweight Android gallery & picker** to fix all four cleanly.

---

## ✨ Key Features

### 🖥️ Windows Desktop (100% Portable · Zero `C:` Pollution)
- **iConvert (iOS Lossless Migration Pipeline)**:
  - Lossless `.MOV → .MP4` remux (`ffmpeg -c copy`), accurately converting timezone-aware `Keys:CreationDate` to UTC `mvhd/tkhd/mdhd`, and dual-writing standard **WGS-84** GPS to both `udta/©xyz` and `Keys`;
  - Automatic `HEIC + MOV` pairing via `ContentIdentifier` UUID into **Google Motion Photo v2** (`MVIMG_*.jpg`);
  - High-quality `.HEIC → .JPG` conversion preserving **Display P3 ICC** profiles & full EXIF, while filtering `.AAE` sidecars and favoring edited `IMG_E*` originals.
- **Timestamp Repair (6 Batch Strategies)**:
  - **Filename parsing** (custom wildcard templates, camera/export patterns, Unix millisecond timestamps, automatic `+1s` burst de-duplication), **anchor linear interpolation** (with optional GPS inheritance), **date-range even distribution**, **global offset / sequential increment**, **interactive map GPS geotagging** (automatic GCJ-02 → WGS-84 sub-meter inversion), and **3-layer timestamp alignment**;
  - Pure video timestamp edits run via `Mp4BoxPatcher` **10ms in-place atom patching** (zero file copy, preserves `stco/co64` offsets intact even on 4 GB+ clips).
- **Single-File EXIF Editor & Privacy Scrubbing**: Inspect, search, and edit photo/video metadata fields, fix timezone/orientation, or one-click strip GPS, device model, `HostComputer`, and `MakerNote` with built-in `MVIMG_*.jpg` motion-photo protection.
- **Time Machine Rollback**: Every batch repair or EXIF edit stores a local JSON snapshot (up to 100 batches) for lossless one-click undo.
- **Portable-First & Native Win11 Integration**:
  - All configs, undo snapshots, thumbnail caches, temp files, and managed tools stay strictly inside `<exeDir>\data\`—never touching `C:\Users\` or system Temp;
  - Native Win11 dark `IFileOpenDialog`, DWM dark titlebar, UAC-free per-user `HKCU` cascading Explorer context menu, and Desktop / Start Menu shortcut toggles (OFF by default, zero residue when disabled).

### 📱 Android Standalone (~4.4 MB · Zero Heavy Binaries)
- **Fast Minimalist Gallery**: Built for 35,000+ item libraries with zero bloat—**3–8 column pinch-to-zoom grid**, right-edge year-tick fast scrubber with floating date badge, 6 sort modes, long-press drag multi-select, non-destructive album aliases / pinning / hiding / drag-reordering, built-in **Media3 ExoPlayer**, and 5-layer seamless auto-refresh.
- **System External Media Picker**: Registers `ACTION_GET_CONTENT` / `ACTION_PICK` so Telegram, browsers, and messaging apps can pick full-resolution originals using your zoomable grid and year scrubber.
- **Offline Batch Repair, EXIF Editor & Time Machine**: Pure Kotlin + `ExifInterface` + `Mp4BoxPatcher` + system `MediaMuxer` with standard Android 11+ `MediaStore` Favorites & 30-day Trash support (never calls destructive `ContentResolver.delete()` during moves).

### 🔗 PC ↔ Android Bridge (No MTP)
- Powered by embedded **Ktor CIO 3.0.3** over USB `adb forward` (one-click zero-PIN) or LAN Wi-Fi (6-digit pairing code):
  - **Remote Big-Screen Organizing**: Paginated gallery browsing on PC, triggering 10ms on-device in-place edits with live WebSocket progress and on-device Time Machine snapshots;
  - **Timestamp-Preserving Push**: 64 KB streaming transfer straight from PC to phone with exact `mtime` lock and instant MediaStore indexing.

### 🎨 Craftsmanship & Image Quality
- Real-time 4-language UI (**简体中文 / 繁體中文 / English / 日本語**), system-following light/dark themes, and custom HSB accent palette;
- High-precision thumbnail anti-aliasing: progressive 2×2 box halving + premultiplied area-averaging (WIC Fant equivalent) + pure-Kotlin JPEG EXIF orientation auto-rotate on Windows; dual-lane `288px RGB_565` grid & `480px ARGB_8888` album covers on Android; `FilterQuality.Medium` trilinear mipmapping everywhere.

---

## 📦 Release Packages

Download prebuilt releases from **[GitHub Releases](https://github.com/NanodaOvO/Shiori-DCIM/releases)**:

| Package | Platform | Size (`v0.4.5`) | Description |
| :--- | :--- | :---: | :--- |
| **`Shiori-DCIM-vX.Y.Z-win64-portable-Full.zip`** | Windows 10/11 (x64) | ~187 MB | **Full Portable Bundle**: Includes trimmed JRE + bundled ExifTool, FFmpeg, ImageMagick & ADB—works **100% offline** out of the box |
| **`Shiori-DCIM-vX.Y.Z-win64-portable-Lite.zip`** | Windows 10/11 (x64) | ~66 MB | **Lite Portable Bundle**: Zero preinstalled engines; first-launch wizard downloads only what you need from official upstream sources (with optional mirror prefix or offline `.zip` import) |
| **`Shiori-DCIM-vX.Y.Z-android-release.apk`** | Android 8.0+ (API 26+) | ~4.4 MB | **Signed R8-Minified APK**: Package ID `io.github.nanodaovo.shioridcim`, zero heavy native binaries |

---

## 🏗️ Tech Stack & Project Layout

```text
ShioriDCIM/                       # Package: io.github.nanodaovo.shioridcim
├── shared/                       # Kotlin Multiplatform core (timestamp parsers, Mp4BoxPatcher, MotionPhotoMuxer, WGS84↔GCJ02, Ktor DTOs, M3 theme & 4-lang strings)
├── desktopApp/                   # Windows portable desktop app (Compose Desktop, JNA Win32/COM native dialogs/shortcuts, engine manager, area-averaging thumbnails)
└── androidApp/                   # Android app (minimalist gallery, external picker, Coil 2.7 dual-lane cache, Media3 ExoPlayer, Ktor CIO phone bridge service)
```

---

## 🛠️ Building from Source

### Prerequisites
- **JDK 17** (Azul Zulu 17 / Eclipse Temurin 17 recommended)
- **Android SDK** (Compile SDK 34; set `ANDROID_HOME` or provide `sdk.dir` in `local.properties`)
- Windows 10 / 11 for portable desktop packaging (`jpackage` / `jlink`)

### Gradle Commands

```powershell
# 1. Run full unit test suite (:shared + :desktopApp + :androidApp)
.\gradlew.bat :shared:jvmTest :desktopApp:test :androidApp:testDebugUnitTest

# 2. Run Windows desktop app in dev mode
.\gradlew.bat :desktopApp:run

# 3. Build Windows portable Full + Lite zips (output: desktopApp/build/releases/)
.\gradlew.bat :desktopApp:packagePortableDual

# 4. Build Android R8 release APK (output: androidApp/build/releases/)
.\gradlew.bat :androidApp:packageReleaseApk
```

> **Android Release Signing**: Signing credentials are loaded from external `../Shiori DCIM FILE/keystore/signing.properties` or environment variables (`SHIORI_KEYSTORE_PATH`, `SHIORI_KEYSTORE_PASSWORD`, `SHIORI_KEY_ALIAS`, `SHIORI_KEY_PASSWORD`), gracefully falling back to debug signing when absent.

---

## 🙏 Acknowledgments

Shiori DCIM optionally integrates or builds upon these outstanding projects (each under its respective license):
- [ExifTool](https://exiftool.org/) by Phil Harvey
- [FFmpeg](https://ffmpeg.org/)
- [ImageMagick](https://imagemagick.org/)
- [Android SDK Platform Tools (ADB)](https://developer.android.com/tools/releases/platform-tools)
- [Kotlin Multiplatform](https://kotlinlang.org/multiplatform/) / [Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/) / [Ktor](https://ktor.io/) / [Coil](https://coil-kt.github.io/coil/) / [AndroidX Media3](https://developer.android.com/media/media3) / [Material Symbols](https://fonts.google.com/icons)

---

## 📄 License

This project is licensed under the **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**.
