# Dosya Paylaşım — Yerel Ağ (Wi-Fi / Hotspot) Dosya Sunucusu ve Yöneticisi

![Kapak Görseli](docs/screenshots/kapak-gorseli.jpg)

**Dosya Paylaşım**, Termux üzerinde `python -m uploadserver` çalıştırma ihtiyacını ortadan kaldırmak için geliştirilmiş; ek paket, Python veya kurulum gerektirmeyen yerel ağ (Wi-Fi / Mobil Hotspot) dosya paylaşım ve yönetim Android uygulamasıdır.

Telefonunuzda tek dokunuşla gömülü HTTP sunucusunu başlatır; aynı ağdaki bilgisayar, tablet veya başka bir telefondan tarayıcı üzerinden dosya indirmenizi, **sürükle-bırak** ile çoklu dosya yüklemenizi, klasör yönetmenizi ve cihaz içinden dosyaları açıp düzenlemenizi sağlar.

---

## Özellikler

### Sunucu, Güvenlik ve Hızlı Bağlantı
- **Gömülü HTTP Sunucusu (`ServerSocket`):** Harici sunucu veya Python bağımlılığı olmadan doğrudan Kotlin ile akış (streaming) tabanlı yüksek performanslı dosya transferi.
- **Tek Seferlik 6 Haneli PIN Koruması:** Her bağlantıda tek kullanımlık PIN üretir. Bir cihaz giriş yaptığında eski PIN otomatik iptal edilir ve bir sonraki cihaz için anında yeni PIN oluşturulur. 5 hatalı denemede 15 saniye geçici kilitleme uygular.
- **QR Kod ile Tek Tıkla Bağlantı:** Telefon ekranındaki QR kod okutulduğunda başka bir cihaz tek seferlik PIN'i otomatik kullanarak doğrudan bağlanır.
- **Arka Plan Desteği (`Foreground Service` + `WifiLock`):** Ekran kapansa bile bağlantının kopmaması için bildirim çubuğunda canlı durum ve tek dokunuşla **Durdur** butonu sunar.
- **Esnek Klasör Erişimi:** Android **SAF (Storage Access Framework)** ile istediğiniz klasörü seçebilir veya doğrudan `Downloads` klasörünü paylaşabilirsiniz.

### Web Arayüzü (Bilgisayar / Tarayıcı Tarafı)
- **Sürükle-Bırak ve Çoklu Yükleme:** Dosyaları tarayıcıya sürükleyip bırakarak veya seçerek gerçek zamanlı yüzde ilerleme çubuğu ile yükleme.
- **Sıralama ve Kategori Filtreleme:** İsme, tarihe, boyuta ve türe göre artan/azalan sıralama; Klasör, Resim, Video, Müzik, APK ve Belge filtreleri ile anlık arama.
- **3 Görünüm Modu ve Gerçek Ön İzlemeler:** Ayrıntılı Liste, Küçük Simge ve Büyük Simge görünümlerinde resimler, videolar, PDF ilk sayfaları ve APK simgeleri için `/api/thumb` üzerinden LRU önbellekli önizleme.
- **Çoklu Seçim ve Dosya İşlemleri:** Çoklu silme, hedef klasör seçerek taşıma, yeniden adlandırma, yeni klasör oluşturma ve tarayıcı içi önizleme.

### Uygulama İçi Dosya Gezgini (**Dosyalar** Sekmesi)
- **Ayrı Sekme ve Ayrı İşlem Pencereleri:** Paylaşım kontrollerinden bağımsız **Dosyalar** sekmesi; her dosya için ayrı alt menü (`⋮` veya uzun basma), **Taşı** hedef klasör penceresi ve **Metin Düzenleyici** tam ekran penceresi.
- **Her Dosya Türünü Açma:** Resim, müzik, video, PDF, belge ve `.apk` dosyalarını doğrudan cihazdan açma veya kurma (`FileProvider` + `REQUEST_INSTALL_PACKAGES`).
- **Uygulama İçi Metin Düzenleyici:** `.txt`, `.md`, `.json`, `.csv`, `.xml`, `.log`, `.py`, `.sh`, `.html` gibi metin dosyalarını doğrudan uygulama içinden düzenleyip kaydetme ve yeni metin dosyası oluşturma.

---

## Ekran Görüntüleri

### Android Uygulaması
| Paylaşım ve QR / Tek Seferlik PIN | Uygulama İçi Dosya Gezgini |
| :---: | :---: |
| <img src="docs/screenshots/android-paylasim-ekrani.jpg" width="290" alt="Paylaşım Ekranı" /> | <img src="docs/screenshots/android-dosyalar-ekrani.jpg" width="290" alt="Dosyalar Ekranı" /> |

### Web Arayüzü
| Tek Seferlik PIN Girişi | Büyük Simge ve Ön İzleme Modu |
| :---: | :---: |
| ![Web PIN Girişi](docs/screenshots/web-pin-girisi.png) | ![Web Büyük Simge](docs/screenshots/web-buyuk-simge.png) |

| Ayrıntılı Liste Görünümü |
| :---: |
| ![Web Ayrıntılı Liste](docs/screenshots/web-ayrintili-liste.png) |

---

## Kurulum ve Kullanım

### Hazır APK ile Kurulum
Hazır APK dosyasını GitHub **Releases** bölümünden indirip Android cihazınıza kurabilirsiniz.

### Kaynak Koddan Derleme
Projeyi Android Studio ile açabilir veya terminal üzerinden derleyip USB hata ayıklama açık cihaza yükleyebilirsiniz:

```bash
git clone https://github.com/mehmettotann/DosyaPaylasim.git
cd DosyaPaylasim
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Kullanım Notu (Yerel Ağ / Hotspot)
- Telefon ve bilgisayar **aynı Wi-Fi ağına** bağlı olmalıdır.
- Ev Wi-Fi ağı yoksa telefonunuzdan **Mobil Erişim Noktası (Hotspot)** açıp bilgisayarı telefonun Wi-Fi ağına bağlayabilirsiniz (yerel transfer mobil veri kotanızdan harcamaz).
- GSM operatörlerinin CGNAT ve güvenlik duvarı kısıtlamaları nedeniyle mobil veri IP'si üzerinden doğrudan dışarıdan bağlantı kurulamaz.

---

## Proje Yapısı

```text
app/src/main/java/com/mehmet/dosyapaylasim/
├── MainActivity.kt                  # Jetpack Compose ana ekranı, alt sekme yapısı, QR/PIN ve ayarlar
├── data/
│   └── AppPrefs.kt                  # SharedPreferences tabanlı klasör, port ve PIN ayarları
├── server/
│   ├── AuthManager.kt               # Tek seferlik 6 haneli PIN, oturum token'ı ve kilitleme koruması
│   ├── FileShareHttpServer.kt       # Gömülü HTTP sunucusu (list, upload, download, thumb, move, rename, delete)
│   └── WebAssets.kt                 # Gömülü modern karanlık tema HTML/CSS/JS web arayüzü
├── service/
│   ├── FileShareService.kt          # Foreground Service (dataSync), WifiLock ve bildirim kontrolleri
│   └── ServerStateHolder.kt         # StateFlow tabanlı canlı durum ve hareket geçmişi yönetimi
├── storage/
│   └── ShareStorageProvider.kt      # SAF (DocumentFile) ve doğrudan Downloads dosya erişim soyutlaması
├── ui/
│   ├── FileBrowserScreen.kt         # Uygulama içi dosya gezgini, sıralama, grid önizleme, taşıma ve metin editörü
│   └── theme/Theme.kt               # Material 3 açık/koyu tema tanımları
└── util/
    ├── FileOpenHelper.kt            # FileProvider ile dosya açma, paylaşma ve APK yükleme yardımcısı
    ├── NetworkUtils.kt              # Yerel Wi-Fi / Hotspot IPv4 tespiti ve formatlayıcılar
    ├── QrCodeGenerator.kt           # ZXing tabanlı çevrimdışı QR kod üretici
    └── ThumbnailLoader.kt           # Resim, video, PDF ve APK için LRU önbellekli önizleme üretici
```

---

## Gereksinimler

- **Minimum SDK:** Android 8.0 (API 26)
- **Hedef SDK:** Android 15 (API 35)
- **Dil & Teknolojiler:** Kotlin, Jetpack Compose (Material 3), Coroutines, ZXing Core, DocumentFile, Foreground Service
- **Lisans:** [MIT License](LICENSE)
