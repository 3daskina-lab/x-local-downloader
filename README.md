<div align="center">
  <img src="docs/assets/logo.png" alt="X Local DL Logo" width="140" />
  <h1>X Local DL</h1>
  <p><strong>Reklamsız, %100 yerel ve güvenlik odaklı Android X (Twitter) video indirici.</strong></p>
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

**X Local DL**, X (Twitter) üzerinde gezinirken uygulamadan çıkmadan doğrudan Android **Paylaş** menüsü üzerinden videoları cihazına indirmeni sağlar. Üçüncü parti indirme siteleri, reklam SDK'ları, takipçiler veya bulut sunucuları **yoktur**; tüm çözümleme ve indirme işlemleri tamamen telefonunda gerçekleşir.

<p align="center">
  <img src="docs/assets/launcher-preview.png" alt="X Local DL Adaptive Launcher Icon Preview" width="600" />
</p>

---

## ✨ Özellikler

- **X'ten Çıkmadan İndirme (Share Sheet Overlay):** X'te videonun altındaki **Paylaş → X Local DL** seçeneğine dokunduğunda şeffaf bir alt panel (`ModalBottomSheet`) açılır; akıştaki yerini kaybetmezsin.
- **Hibrit Yerel Motor:**
  1. **Direkt CDN (`cdn.syndication.twimg.com`):** Hızlı, hafif, sıfır ek işlemci kullanımı.
  2. **Cihaz İçi `yt-dlp` + FFmpeg Fallback:** Direkt CDN sonuç döndüremezse veya kısıtlı/HLS akışlarda otomatik olarak cihaz içi `yt-dlp` motoruna (`youtubedl-android`) geçer.
- **Çoklu Medya Desteği:** Tek gönderideki birden fazla video, `animated_gif` ve alıntılanan tweet (`quoted_tweet`) videolarını destekler.
- **Kalite Seçimi & Otomatik İndirme:** Mevcut tüm MP4 çözünürlüklerini yüksekten düşüğe sıralar (`1080p`, `720p`, `480p` vb.). İstersen ayarlardan paylaşımda otomatik indirmeyi açabilirsin.
- **Yerel Geçmiş:** İndirilen videoların listesi yalnızca uygulamanın özel alanında (`SharedPreferences`) tutulur; oynatma, paylaşma ve temizleme seçenekleri içerir.
- **Modern Arayüz & İkon:** Koyu OLED Material 3 tema, özel Adaptive Icon ve Android 13+ Material You tek renk (`monochrome`) ikon desteği.
- **Türkçe Arayüz:** Baştan sona sade ve anlaşılır Türkçe kullanım.

---

## 🛡️ Güvenlik ve Gizlilik Mimarisi

Detaylı denetim adımları ve ağ politikası için [`SECURITY.md`](SECURITY.md) (English: [`SECURITY.en.md`](SECURITY.en.md)) dosyasına göz atabilirsin.

| Koruma | Uygulama Detayı |
| --- | --- |
| **Sadece HTTPS (TLS 1.2+)** | `usesCleartextTraffic="false"`, `network_security_config.xml` ve `ConnectionSpec.MODERN_TLS` ile şifresiz HTTP tamamen engellenir. |
| **Katı Alan Adı Kilidi (Allowlist)** | Her giden istek OkHttp interceptor tarafından kontrol edilir: yalnızca `x.com`, `twitter.com`, `t.co`, `cdn.syndication.twimg.com` ve `*.twimg.com`. |
| **İzleme Parametresi Temizliği** | Paylaşılan linklerdeki `?s=`, `?t=`, `?ref_src=` gibi takip parametreleri istek atılmadan önce silinir (`https://x.com/i/status/<id>`). |
| **Sıfır Çerez & Sıfır Önbellek** | `CookieJar.NO_COOKIES`, `cache(null)`, `followRedirects(false)` ve `yt-dlp` için `--no-cookies --no-cache-dir --no-playlist`. |
| **Sıfır Reklam / Analitik** | AdMob, Firebase, Crashlytics veya herhangi bir 3. parti telemetri / aracı sunucu yoktur. |
| **Hesap & Erişilebilirlik İzni Yok** | X hesabına giriş gerekmez; `AccessibilityService`, konum, rehber, kamera, mikrofon veya tüm dosyalara erişim izni istenmez. |
| **Bulut Yedekleme Kapalı** | `android:allowBackup="false"` ve `data_extraction_rules.xml` ile tüm alanlar bulut/cihaz aktarımından hariç tutulur. |
| **Scoped Storage (`MediaStore`)** | Videolar yalnızca `Movies/XLocalDL` klasörüne kaydedilir; diğer uygulamalara ait dosyalar okunmaz. |
| **Manuel Güncelleme Politikası** | Uygulama açılışta asla otomatik indirme/güncelleme yapmaz; `yt-dlp` yalnızca kullanıcı **Güvenlik** sekmesinden isterse güncellenir. |

### Derlenmiş APK İzinleri
`aapt2 dump permissions` çıktısında yalnızca şu izinler bulunur:
- `android.permission.INTERNET` — X/Twitter medya sunucularına bağlanmak için
- `android.permission.POST_NOTIFICATIONS` — Opsiyonel indirme tamamlandı bildirimi (Android 13+)
- `android.permission.WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`) — Yalnızca Android 8/9 cihazlarda galeri kaydı için

---

## 📲 Kurulum ve Kullanım

### Hazır APK ile Kurulum (Önerilen)
1. [**Releases**](https://github.com/3daskina-lab/x-local-downloader/releases/latest) sayfasından `app-arm64-v8a-release.apk` dosyasını indir (güncel Android telefonların neredeyse tamamı `arm64-v8a` kullanır).
2. İndirdiğin dosyaya dokunup kurulumu tamamla (gerekirse *"Bu kaynaktan yüklemeye izin ver"* seçeneğini aç).
3. İstersen USB + ADB ile de kurabilirsin:
   ```bash
   adb install -r app-arm64-v8a-release.apk
   ```

### Kullanım
1. **Direkt X içinden:** Bir videonun altındaki **Paylaş** simgesine dokun → **X Local DL** seç → kaliteyi belirle → **İndir**.
2. **Manuel link ile:** Uygulamayı aç, X bağlantısını yapıştır ve **Analiz Et / İndir** düğmesine dokun.
3. İndirilen videolar galerinde **`Movies/XLocalDL`** albümüne kaydedilir.

---

## 🛠️ Kaynak Koddan Derleme

### Gereksinimler
- **JDK 17** (örn. Eclipse Temurin 17)
- **Android SDK** (`compileSdk = 36`, `targetSdk = 35`, `minSdk = 26`, `build-tools 35.0.0` / `36.0.0`)

### Test ve Debug Derlemesi
```bash
git clone https://github.com/3daskina-lab/x-local-downloader.git
cd x-local-downloader
./gradlew testDebugUnitTest assembleDebug
```
Windows PowerShell:
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

### İmzalı Release APK Derlemesi
Güvenlik nedeniyle bu depoda **hiçbir imzalama anahtarı (`.jks`) bulunmaz**. Kendi anahtarınla imzalamak için `keystore/local-release.jks` oluşturup `keystore/keystore.properties` dosyasına şu bilgileri ekle (ikisi de `.gitignore` içindedir):
```properties
storeFile=keystore/local-release.jks
storePassword=SENIN_SIFREN
keyAlias=xlocaldl
keyPassword=SENIN_SIFREN
```
Ardından:
```bash
./gradlew assembleRelease
```
Çıktılar `app/build/outputs/apk/release/` altında `arm64-v8a`, `armeabi-v7a` ve `universal` olarak üretilir.

---

## 📁 Proje Yapısı

```text
app/src/
├── main/kotlin/com/local/xdownloader/
│   ├── XLocalApp.kt                 # Bildirim kanalı + arka planda yt-dlp başlatma
│   ├── MainActivity.kt              # 3 sekmeli ana ekran (İndir / Geçmiş / Güvenlik)
│   ├── ShareReceiverActivity.kt     # Şeffaf ACTION_SEND Bottom Sheet arayüzü
│   ├── security/
│   │   ├── UrlSecurity.kt           # HTTPS, host allowlist, tracking temizliği, dosya adı güvenliği
│   │   └── HardenedHttpClient.kt    # TLS 1.2+, çerezsiz/önbelleksiz OkHttp, manuel t.co çözümleyici
│   ├── engine/
│   │   ├── SyndicationExtractor.kt  # Direkt CDN (cdn.syndication.twimg.com) motoru
│   │   ├── YtDlpEngine.kt           # Cihaz içi yt-dlp + FFmpeg motoru (manuel güncelleme)
│   │   └── HybridDownloadManager.kt # Motor seçimi, indirme akışı ve yerel bildirim yönetimi
│   ├── storage/
│   │   ├── MediaStoreSaver.kt       # Scoped Storage (Movies/XLocalDL) kayıt katmanı
│   │   └── LocalPrefsRepository.kt  # Yerel ayarlar ve geçmiş (yedeklemeye kapalı)
│   ├── model/Models.kt              # Veri modelleri ve tercih enumları
│   └── ui/
│       ├── theme/Theme.kt           # Koyu OLED Material 3 tema
│       ├── components/DownloadSheetContent.kt
│       └── util/FormatUtils.kt
└── test/kotlin/com/local/xdownloader/
    ├── UrlSecurityTest.kt           # Allowlist, güvensiz URL reddi, path traversal testleri
    └── SyndicationExtractorTest.kt  # Token algoritması ve JSON ayrıştırma testleri
```

---

## ⚖️ Sorumluluk Reddi

Bu uygulama yalnızca kişisel ve çevrimdışı kullanım için, herkese açık medyaların doğrudan cihazına kaydedilmesi amacıyla geliştirilmiştir. DRM koruması aşmaz, kimlik doğrulama veya özel hesap erişimini bypass etmez. İndirilen içeriklerin telif hakları ilgili içerik üreticilerine aittir; içerik kullanımından doğan sorumluluk kullanıcıya aittir.

## Lisans

Bu proje [MIT Lisansı](LICENSE) ile lisanslanmıştır.
