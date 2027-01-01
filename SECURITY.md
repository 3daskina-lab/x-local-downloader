# Security Policy & Architecture

🌐 **English:** [SECURITY.md](SECURITY.md) · **Türkçe:** [SECURITY.tr.md](SECURITY.tr.md)

**X Local DL** is built around **zero trust, minimal permissions, and 100% on-device execution**.

## 1. Permission Inventory

The compiled `app-arm64-v8a-release.apk` requests only the following permissions:

| Permission | Purpose | Scope |
| --- | --- | --- |
| `android.permission.INTERNET` | HTTPS connections to X/Twitter media servers | Strictly allowlisted domains only |
| `android.permission.POST_NOTIFICATIONS` | Local download-complete notification | Optional (Android 13+); app works normally if declined |
| `android.permission.WRITE_EXTERNAL_STORAGE` | Saving to `Movies/XLocalDL` on legacy devices | `maxSdkVersion="28"` (unused on Android 10+) |

Permissions **not** requested include: Location, Camera, Microphone, Contacts, SMS, Phone State, `MANAGE_EXTERNAL_STORAGE`, `ACCESSIBILITY_SERVICE`, `SYSTEM_ALERT_WINDOW`, and `QUERY_ALL_PACKAGES`.

## 2. Network & Domain Restrictions

Every outbound HTTP request passes through `HardenedHttpClient`, enforcing:
- **HTTPS / TLS 1.2+ only** (`ConnectionSpec.MODERN_TLS`, `usesCleartextTraffic="false"`).
- Embedded credentials (`user:pass@...`), non-default ports, and raw IP literals are rejected.
- Automatic redirects are disabled (`followRedirects(false)`); `t.co` short links are expanded manually up to 3 hops with allowlist validation at every step.
- `CookieJar.NO_COOKIES` and `cache(null)` prevent cookie/session tracking.

### Allowlisted Domains
| Category | Allowed Hosts |
| --- | --- |
| Post URLs | `x.com`, `www.x.com`, `mobile.x.com`, `twitter.com`, `www.twitter.com`, `mobile.twitter.com` |
| Short links | `t.co` |
| Metadata API | `cdn.syndication.twimg.com` |
| Media CDN | `video.twimg.com`, `pbs.twimg.com`, and `*.twimg.com` subdomains |

## 3. File & Data Isolation

- **Path Traversal Protection:** Output filenames are sanitized by `UrlSecurity.sanitizeFilename()` to `[a-zA-Z0-9_-]` characters only, with a capped length.
- **Scoped Storage:** On Android 10+, writes go exclusively through `MediaStore` (`IS_PENDING = 1` → write → `IS_PENDING = 0`); failed or cancelled rows are deleted immediately.
- **Backups Disabled:** `android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml` exclude all app preferences and history from cloud backup and device transfer.
- **Temp File Cleanup:** Temporary `yt-dlp` working directories (`cacheDir/ytdlp_tmp/<uuid>`) are deleted inside a `finally` block after every job.

## 4. Dependency & Update Policy

- Zero advertising, analytics, crash-reporting, or cloud SDKs.
- Core dependencies: AndroidX / Jetpack Compose, `okhttp3`, `kotlinx-coroutines-android`, and open-source `io.github.junkfood02.youtubedl-android` (`library` + `ffmpeg`).
- `yt-dlp` is **never auto-updated on startup**; updates run only when explicitly triggered by the user from the **Security** tab (`STABLE` channel).

## 5. Audit the APK Yourself

You can independently inspect the APK permissions, manifest flags, and checksum using Android SDK tools:

```bash
# Inspect declared permissions
aapt2 dump permissions app-arm64-v8a-release.apk

# Inspect manifest security flags (allowBackup, usesCleartextTraffic, networkSecurityConfig)
aapt2 dump xmltree app-arm64-v8a-release.apk --file AndroidManifest.xml

# Verify SHA-256 integrity (compare against GitHub Release notes)
sha256sum app-arm64-v8a-release.apk
```

## Reporting a Vulnerability

If you discover a security issue, please avoid posting sensitive exploit details publicly and report it responsibly via GitHub Security Advisories or private contact channels.
