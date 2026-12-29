# OFE TV (`ofe-tv`)

A native Kotlin Android IPTV & live media player designed for **Android TV, Google TV, Chromecast with Google TV**, as well as **Android phones and tablets** — distributed directly as a standalone sideloadable APK.

> [!IMPORTANT]
> **Legal Disclaimer:** OFE TV is strictly a media player. It **does not** provide, host, or include any channels, playlists, EPG feeds, or media content. Users must supply their own legal playlists and are solely responsible for complying with applicable copyright laws. Read [DISCLAIMER.md](DISCLAIMER.md) in full before using or distributing this software.

---

## Supported Devices

- **Google TV & Chromecast:** Chromecast with Google TV (HD & 4K), Google TV Streamer, and Google TV smart TVs (native D-Pad / remote UI with 320×180 banner).
- **Android TV & Set-Top Boxes:** Nvidia Shield TV, ONN 4K boxes, Mi Box, Fire TV (sideloaded), and Android TV 7.0+ devices (`minSdk 24`).
- **Android Phones & Tablets:** Touch-optimized Material 3 interface with swipe gestures (brightness & volume), Picture-in-Picture, and **Google Cast sender** support for classic Chromecast receivers.
- **macOS & Windows Desktop:** Native Compose Multiplatform desktop app (`:desktop`) with embedded VLC (`vlcj`) playback, Multiview, EPG, Catch-up, and local DVR, distributed as unsigned `.dmg` (macOS) and `.msi` (Windows) installers.

---

## Features (v1.0.0)

- **Multi-Source Playlists:** M3U / M3U8 (URL & local file), Xtream Codes API (Live & VOD), and Stalker / Ministra MAC Portals with background WorkManager sync.
- **Electronic Program Guide (EPG):** Low-memory SAX streaming XMLTV (`.xml` / `.xml.gz`) parser, interactive TV timeline grid, `-12h..+12h` timezone offset adjustment, and pre-air program reminders.
- **Native Media3 Playback Engine:** HLS, DASH, RTSP, MPEG-TS, per-stream custom `User-Agent` & `Referer`, selectable **Decoder Mode** (Auto / Hardware / Software), tunable **Buffer Profiles** (Fast Zap / Balanced / Anti-Stutter), audio & subtitle track switching, aspect ratio modes, and **Auto Frame Rate (AFR)** matching on Android TV.
- **Multiview (Up to 4 Streams):** Watch 2–4 live channels simultaneously with independent single-tile audio focus.
- **Catch-up & Timeshift:** Play past programs directly from the EPG grid (Xtream, Flussonic, shift/append, and template formats) plus live `±15s` seek and live-edge jump.
- **DVR Recording (Local & SMB/NAS):** Instant and EPG-scheduled recordings saved locally or uploaded automatically to an SMB2/SMB3 network share.
- **Extras & Personalization:** Google Cast sender, external player handoff (VLC / Nova / MX), watch history & VOD resume-watching, optional TMDB VOD metadata enrichment, playback sleep timer, PIN-based parental controls, portable JSON backup/restore, Start on Boot, Auto-Play Last Channel, African Gold + 5 custom accent themes, and an in-app GitHub Releases updater.

---

## Sideloading the APK (No App Store Required)

### Option 1: Install on Chromecast with Google TV / Android TV via ADB
1. On your Chromecast / Android TV, go to **Settings → System → About** and tap **Android TV OS build** 7 times to enable **Developer Options**.
2. Enable **USB / Wireless Debugging** and note the device's IP address.
3. From your computer:
   ```bash
   adb connect <DEVICE_IP>:5555
   adb install -r ofe-tv-v1.0.0.apk
   ```

### Option 2: Direct Install on Phone, Tablet, or TV
1. Download the latest `.apk` from **GitHub Releases** (and verify against `SHA256SUMS.txt`).
2. Allow **Install unknown apps** for your browser or file manager (or Downloader app on Android TV / Fire TV).
3. Tap the APK to install. Future updates can be installed directly from **Settings → App Updates**.

### Option 3: macOS & Windows Desktop (Unsigned Installers)
- **macOS (`.dmg`):** Download `ofe-tv-vX.Y.Z-macos.dmg` from GitHub Releases, drag **OFE TV** to Applications. On first launch, approve under **System Settings → Privacy & Security → Open Anyway**. *(Install free [VLC](https://www.videolan.org/vlc/) for embedded playback.)*
- **Windows (`.msi`):** Download `ofe-tv-vX.Y.Z-windows.msi` from GitHub Releases. If Windows SmartScreen appears, click **More info → Run anyway**.

---

## Building from Source

### Prerequisites
- JDK 17+
- Android SDK (`compileSdk 36`, `minSdk 24`)

### Commands
```bash
# Run all unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build signed R8-minified release APK (see RELEASING.md for keystore setup)
./gradlew assembleRelease
```

---

## Architecture

```text
ofe-tv/
├── app/                # Application entry point, BootReceiver, adaptive TV/Mobile shell
├── core/
│   ├── data/           # Room DB, DataStore, M3U/Xtream/Stalker parsers, TMDB, backup, updater
│   ├── epg/            # Streaming SAX XMLTV parser, sync worker, EPG offset & reminders
│   └── player/         # Media3 ExoPlayer, Multiview, Catch-up, DVR, SMB uploader, Cast, AFR
├── feature/
│   ├── tv/             # Android TV / Google TV D-Pad Compose UI (androidx.tv)
│   └── mobile/         # Phone & tablet Material 3 Compose UI + touch gestures
└── .github/workflows/  # Automated test & APK release pipeline
```

---

## License & Legal

- Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).
- Legal & content disclaimer — see [DISCLAIMER.md](DISCLAIMER.md).
- Third-party attributions — see [NOTICE](NOTICE).
- Release signing & distribution guide — see [RELEASING.md](RELEASING.md).
