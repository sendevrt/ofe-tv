# OFE TV (`ofe-tv`)

A native Kotlin Android IPTV & live media player designed for **Android TV, Google TV, Chromecast with Google TV**, as well as **Android phones and tablets** — distributed directly as a standalone sideloadable APK.

> [!IMPORTANT]
> **Legal Disclaimer:** OFE TV is strictly a media player. It **does not** provide, host, or include any channels, playlists, EPG feeds, or media content. Users must supply their own legal playlists and are solely responsible for complying with applicable copyright laws. Read [DISCLAIMER.md](DISCLAIMER.md) in full before using or distributing this software.

---

## Supported Devices

- **Google TV & Chromecast:** Chromecast with Google TV (HD & 4K), Google TV Streamer, and Google TV smart TVs (native D-Pad / remote UI).
- **Android TV & Set-Top Boxes:** Nvidia Shield TV, ONN 4K boxes, Mi Box, Fire TV (sideloaded), and Android TV 7.0+ devices (`minSdk 24`).
- **Android Phones & Tablets:** Touch-optimized Material 3 interface with Picture-in-Picture and planned Google Cast sender support for classic Chromecast receivers.

---

## Planned & Implemented Capabilities

- **Playlist & Source Management:** Multi-playlist support for M3U/M3U8, Xtream Codes API, and Stalker Portals.
- **Electronic Program Guide (EPG):** Low-memory streaming XMLTV (`.xml` / `.xml.gz`) parser with grid view, channel preview, and background sync.
- **High-Performance Playback:** Native AndroidX Media3 (ExoPlayer) engine supporting HLS, DASH, RTSP, MPEG-TS, hardware/software decoding fallback, audio/subtitle tracks, and aspect ratio controls.
- **Advanced Viewing:** Multiview (multiple simultaneous streams), Catch-up playback, live Timeshift buffering, and local/network DVR recording.
- **Personalization & Controls:** Favorites, custom channel/group ordering, instant full-text search, PIN-based parental controls, backup/restore, themes, and in-app GitHub Release updates.

---

## Architecture

OFE TV is organized as a modular Kotlin + Jetpack Compose project:

```text
ofe-tv/
├── app/                # Application entry point, DI graph, adaptive TV/Mobile shell
├── core/
│   ├── data/           # Models, repositories, Room database, DataStore preferences
│   ├── epg/            # Streaming XMLTV parser & EPG synchronization
│   └── player/         # Media3 ExoPlayer wrapper, track & playback controllers
├── feature/
│   ├── tv/             # Android TV / Google TV D-Pad Compose UI (androidx.tv)
│   └── mobile/         # Phone & tablet Material 3 Compose UI
└── .github/workflows/  # Automated APK builds & releases
```

---

## Building from Source

### Prerequisites
- JDK 17+
- Android SDK (`compileSdk 36`, `minSdk 24`)

### Build Commands
```bash
# Build a debug APK
./gradlew assembleDebug

# Build a release APK (unsigned unless signing env vars are configured)
./gradlew assembleRelease

# Run unit tests
./gradlew testDebugUnitTest
```

The output APK will be located at `app/build/outputs/apk/debug/app-debug.apk` (or `release/`).

---

## Sideloading the APK (No App Store Required)

### Option 1: Via ADB (Chromecast with Google TV / Android TV / Phone)
1. Enable **Developer Options** and **USB / Wireless Debugging** on your device.
2. Connect over ADB:
   ```bash
   adb connect <DEVICE_IP>:5555
   adb install -r ofe-tv.apk
   ```

### Option 2: Direct Install on Device
1. Download the latest APK from **GitHub Releases** (verify its SHA-256 checksum).
2. On Android TV / Chromecast with Google TV, use a file manager or downloader app and allow **Install unknown apps** for that app in system settings.
3. Open the APK to install.

---

## License & Legal

- Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).
- Legal & content disclaimer — see [DISCLAIMER.md](DISCLAIMER.md).
- Third-party attributions — see [NOTICE](NOTICE).
