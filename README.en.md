<div align="center">
  <img src="docs/assets/logo.png" alt="X Local DL Logo" width="140" />
  <h1>X Local DL</h1>
  <p><strong>Ad-free, 100% on-device, privacy-hardened X (Twitter) video downloader for Android.</strong></p>
  <p>🌐 <strong>Türkçe:</strong> <a href="README.md">README.md</a> · <strong>English:</strong> <a href="README.en.md">README.en.md</a></p>

  <p>
    <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-10B981?style=flat-square&logo=android&logoColor=white" />
    <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.3-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
    <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-1D9BF0?style=flat-square" />
    <img alt="Local Only" src="https://img.shields.io/badge/Privacy-100%25%20Local%20%7C%20Ad--Free-0E1118?style=flat-square" />
    <img alt="License: MIT" src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" />
  </p>
</div>

---

**X Local DL** lets you download X (Twitter) videos directly to your phone via the Android **Share** menu without leaving your X feed. There are **no** third-party downloader servers, ad SDKs, trackers, or cloud backends — all extraction and downloading happen strictly on your device.

> **Note:** The app interface is currently in **Turkish** (`İndir`, `Geçmiş`, `Güvenlik`). All documentation and security audits are provided in both English and Turkish.

<p align="center">
  <img src="docs/assets/launcher-preview.png" alt="X Local DL Adaptive Launcher Icon Preview" width="600" />
</p>

---

## ✨ Features

- **Download Without Leaving X (Share Sheet Overlay):** Tap **Share → X Local DL** under any video post to open a transparent `ModalBottomSheet` overlay — keep your exact scroll position in X.
- **Hybrid On-Device Engine:**
  1. **Direct CDN (`cdn.syndication.twimg.com`):** Fast, lightweight, minimal CPU overhead.
  2. **Local `yt-dlp` + FFmpeg Fallback:** Automatically falls back to the bundled on-device `yt-dlp` engine (`youtubedl-android`) for restricted or HLS/DASH streams.
- **Multi-Media Support:** Handles multiple videos in a single post, `animated_gif` clips, and quoted-tweet (`quoted_tweet`) videos.
- **Quality Selection & Auto-Download:** Lists all available MP4 resolutions sorted highest-first (`1080p`, `720p`, `480p`, etc.), with an optional auto-download-on-share toggle.
- **Local History:** Stores downloaded items strictly inside private app `SharedPreferences` with quick open, share, and clear controls.
- **Modern Dark UI & Adaptive Icon:** Dark OLED Material 3 theme, custom Adaptive Icon, and Android 13+ Material You `monochrome` themed icon support.

---

## 🛡️ Security & Privacy Architecture

See [`SECURITY.en.md`](SECURITY.en.md) (Türkçe: [`SECURITY.md`](SECURITY.md)) for full details, threat model notes, and APK verification commands.

| Safeguard | Implementation Detail |
| --- | --- |
| **HTTPS Only (TLS 1.2+)** | `usesCleartextTraffic="false"`, `network_security_config.xml`, and `ConnectionSpec.MODERN_TLS` block all unencrypted HTTP traffic. |
| **Strict Domain Allowlist** | An OkHttp interceptor checks every outbound request: only `x.com`, `twitter.com`, `t.co`, `cdn.syndication.twimg.com`, and `*.twimg.com`. |
| **Tracking Parameter Stripping** | `?s=`, `?t=`, `?ref_src=`, and other tracking parameters are stripped before any request is made (`https://x.com/i/status/<id>`). |
| **Zero Cookies & Zero Cache** | `CookieJar.NO_COOKIES`, `cache(null)`, `followRedirects(false)`, and `--no-cookies --no-cache-dir --no-playlist` for `yt-dlp`. |
| **Zero Ads / Analytics** | No AdMob, Firebase, Crashlytics, telemetry, or third-party proxy servers. |
| **No Account / Accessibility Access** | No X login required; zero `AccessibilityService`, location, contacts, camera, microphone, or all-files permissions. |
| **Cloud Backup Disabled** | `android:allowBackup="false"` and `data_extraction_rules.xml` exclude all app data from cloud backups and device transfers. |
| **Scoped Storage (`MediaStore`)** | Videos are written strictly to `Movies/XLocalDL`; files belonging to other apps are never accessed. |
| **Manual-Only Updates** | Never auto-updates on startup; `yt-dlp` updates only when explicitly triggered by the user from the **Security** tab. |

### Compiled APK Permissions
Verified via `aapt2 dump permissions`:
- `android.permission.INTERNET` — Direct HTTPS requests to X/Twitter media servers
- `android.permission.POST_NOTIFICATIONS` — Optional completion notification (Android 13+)
- `android.permission.WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) — Gallery saving on Android 8/9 only

---

## 📲 Installation & Usage

### Install Pre-built APK (Recommended)
1. Download `app-arm64-v8a-release.apk` from [**Releases**](https://github.com/3daskina-lab/x-local-downloader/releases/latest) (recommended for almost all modern Android phones).
2. Open the APK on your device and approve *"Install from this source"* if prompted.
3. Or install via USB + ADB:
   ```bash
   adb install -r app-arm64-v8a-release.apk
   ```

### Usage
1. **Directly from X:** Tap **Share** on a video post → pick **X Local DL** → choose quality → tap **İndir** (Download).
2. **Manual URL paste:** Open the app, paste an X link, and tap **Analiz Et / İndir**.
3. Videos are saved directly to **`Movies/XLocalDL`** in your gallery.

---

## 🛠️ Building from Source

### Requirements
- **JDK 17** (e.g., Eclipse Temurin 17)
- **Android SDK** (`compileSdk = 36`, `targetSdk = 35`, `minSdk = 26`, `build-tools 35.0.0` / `36.0.0`)

### Unit Tests & Debug Build
```bash
git clone https://github.com/3daskina-lab/x-local-downloader.git
cd x-local-downloader
./gradlew testDebugUnitTest assembleDebug
```
Windows PowerShell:
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

### Signed Release Build
For security reasons, **no signing keystore (`.jks`) is committed** to this repository. To sign your own release APK, generate `keystore/local-release.jks` and create `keystore/keystore.properties` (both are gitignored):
```properties
storeFile=keystore/local-release.jks
storePassword=YOUR_PASSWORD
keyAlias=xlocaldl
keyPassword=YOUR_PASSWORD
```
Then run:
```bash
./gradlew assembleRelease
```
Outputs are generated under `app/build/outputs/apk/release/` (`arm64-v8a`, `armeabi-v7a`, and `universal`).

---

## 📁 Project Structure

```text
app/src/
├── main/kotlin/com/local/xdownloader/
│   ├── XLocalApp.kt                 # Notification channel + async yt-dlp initialization
│   ├── MainActivity.kt              # 3-tab main UI (Download / History / Security)
│   ├── ShareReceiverActivity.kt     # Transparent ACTION_SEND Bottom Sheet overlay
│   ├── security/
│   │   ├── UrlSecurity.kt           # HTTPS enforcement, host allowlist, tracking strip, filename sanitizer
│   │   └── HardenedHttpClient.kt    # TLS 1.2+, cookieless/cacheless OkHttp, manual t.co resolver
│   ├── engine/
│   │   ├── SyndicationExtractor.kt  # Direct CDN (cdn.syndication.twimg.com) extractor
│   │   ├── YtDlpEngine.kt           # On-device yt-dlp + FFmpeg wrapper (manual updates only)
│   │   └── HybridDownloadManager.kt # Hybrid routing, download pipeline, local notifications
│   ├── storage/
│   │   ├── MediaStoreSaver.kt       # Scoped Storage (Movies/XLocalDL) writer
│   │   └── LocalPrefsRepository.kt  # Private local prefs & history (backup disabled)
│   ├── model/Models.kt              # Data models & preference enums
│   └── ui/
│       ├── theme/Theme.kt           # Dark OLED Material 3 theme
│       ├── components/DownloadSheetContent.kt
│       └── util/FormatUtils.kt
└── test/kotlin/com/local/xdownloader/
    ├── UrlSecurityTest.kt           # Allowlist, malicious URL rejection & path traversal tests
    └── SyndicationExtractorTest.kt  # Token algorithm & JSON parsing tests
```

---

## ⚖️ Disclaimer

This project is intended solely for personal, offline saving of publicly accessible media. It does not bypass DRM, authentication, or private-account restrictions. Copyrights belong to their respective creators; users are responsible for how they use downloaded media.

## License

Licensed under the [MIT License](LICENSE).
