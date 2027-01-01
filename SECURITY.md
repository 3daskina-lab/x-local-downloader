# Güvenlik Politikası ve Mimarisi

🌐 **Türkçe:** [SECURITY.md](SECURITY.md) · **English:** [SECURITY.en.md](SECURITY.en.md)

**X Local DL**, "sıfır güven, minimum izin, %100 yerel çalışma" prensibiyle tasarlanmıştır.

## 1. İzin Envanteri

Derlenmiş `app-arm64-v8a-release.apk` dosyası yalnızca aşağıdaki izinleri içerir:

| İzin | Amaç | Kapsam |
| --- | --- | --- |
| `android.permission.INTERNET` | X/Twitter medya sunucularına HTTPS bağlantısı | Yalnızca izin listesindeki alan adları |
| `android.permission.POST_NOTIFICATIONS` | İndirme tamamlandığında yerel bildirim | Opsiyonel (Android 13+); reddedilse de uygulama çalışır |
| `android.permission.WRITE_EXTERNAL_STORAGE` | Eski cihazlarda `Movies/XLocalDL` klasörüne kayıt | `maxSdkVersion="28"` (Android 10+ cihazlarda kullanılmaz) |

İstenmeyen izinlerden bazıları: Konum, Kamera, Mikrofon, Rehber, SMS, Telefon Durumu, `MANAGE_EXTERNAL_STORAGE`, `ACCESSIBILITY_SERVICE`, `SYSTEM_ALERT_WINDOW`, `QUERY_ALL_PACKAGES`.

## 2. Ağ ve Alan Adı Kısıtlamaları

Tüm HTTP istekleri `HardenedHttpClient` üzerinden geçer ve şu kontroller uygulanır:
- Yalnızca **HTTPS / TLS 1.2+** (`ConnectionSpec.MODERN_TLS`, `usesCleartextTraffic="false"`).
- Gömülü kullanıcı bilgisi (`user:pass@...`), standart dışı portlar ve doğrudan IP adresleri reddedilir.
- Otomatik yönlendirmeler kapalıdır (`followRedirects(false)`); `t.co` kısaltmaları en fazla 3 adımda manuel olarak doğrulanır.
- `CookieJar.NO_COOKIES` ve `cache(null)` ile oturum/çerez takibi engellenir.

### İzin Verilen Alan Adları
| Kategori | İzinli Host |
| --- | --- |
| Gönderi bağlantıları | `x.com`, `www.x.com`, `mobile.x.com`, `twitter.com`, `www.twitter.com`, `mobile.twitter.com` |
| Kısaltılmış bağlantılar | `t.co` |
| Meta veri API | `cdn.syndication.twimg.com` |
| Medya CDN | `video.twimg.com`, `pbs.twimg.com` ve `*.twimg.com` alt alan adları |

## 3. Dosya ve Veri İzolasyonu

- **Path Traversal Koruması:** İndirilen dosya adları `UrlSecurity.sanitizeFilename()` ile yalnızca `[a-zA-Z0-9_-]` karakterlerine filtrelenir ve uzunluğu sınırlandırılır.
- **Scoped Storage:** Android 10+ cihazlarda `MediaStore` (`IS_PENDING = 1` → yaz → `IS_PENDING = 0`) kullanılır; hata veya iptal durumunda yarım kayıt silinir.
- **Yedekleme Kapalı:** `android:allowBackup="false"`, `backup_rules.xml` ve `data_extraction_rules.xml` ile tüm yerel tercih ve geçmiş verileri bulut yedeklemeden ve cihaz aktarımından hariç tutulur.
- **Geçici Dosya Temizliği:** `yt-dlp` geçici çalışma klasörü (`cacheDir/ytdlp_tmp/<uuid>`) her işlem sonunda `finally` bloğunda silinir.

## 4. Bağımlılık ve Güncelleme Politikası

- Uygulamada reklam, analitik, hata raporlama veya bulut SDK'sı yoktur.
- Kullanılan temel bağımlılıklar: AndroidX/Compose, `okhttp3`, `kotlinx-coroutines-android`, açık kaynak `io.github.junkfood02.youtubedl-android` (`library` + `ffmpeg`).
- `yt-dlp` motoru uygulama açılışında **otomatik güncellenmez**; yalnızca kullanıcı **Güvenlik** sekmesindeki düğmeye bastığında `STABLE` kanaldan güncellenir.

## 5. APK'yı Kendin Nasıl Doğrularsın?

İndirdiğin APK'nın izinlerini ve manifest güvenlik bayraklarını Android SDK araçlarıyla kontrol edebilirsin:

```bash
# İzin listesi
aapt2 dump permissions app-arm64-v8a-release.apk

# Güvenlik bayrakları (allowBackup, usesCleartextTraffic, networkSecurityConfig)
aapt2 dump xmltree app-arm64-v8a-release.apk --file AndroidManifest.xml

# SHA-256 bütünlük doğrulaması (Release notlarındaki değerle karşılaştır)
sha256sum app-arm64-v8a-release.apk
```

## Güvenlik Açığı Bildirimi

Bir güvenlik açığı tespit edersen lütfen hassas detayları herkese açık paylaşmadan önce GitHub deposu üzerinden özel bildirim veya sorumlulukla raporlama (Issues / Security Advisories) kanallarını kullan.
