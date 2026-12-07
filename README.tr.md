<div align="center">

# Kodmak

Android geliştiricileri için Shizuku tabanlı, hızlı ve hafif APK yükleyici.  
Shizuku · Doğrudan `pm` Akışı · Geliştirici Bayrakları · Material 3 · Android 8–16

![status](https://img.shields.io/static/v1?label=durum&message=aktif&color=22c55e&style=flat-square)
![license](https://img.shields.io/static/v1?label=lisans&message=MIT&color=0284c7&style=flat-square)
![platform](https://img.shields.io/static/v1?label=platform&message=Android%208.0%2B&color=3ddc84&style=flat-square&logo=android&logoColor=white)
![backend](https://img.shields.io/static/v1?label=altyapi&message=Shizuku&color=6366f1&style=flat-square)
![built with](https://img.shields.io/static/v1?label=teknoloji&message=Kotlin%20%2B%20Compose&color=18181b&style=flat-square&logo=kotlin&logoColor=white)

[English](README.md) · [Türkçe](README.tr.md)

</div>

---

## Genel Bakış

Kodmak, [Shizuku](https://shizuku.rikka.app/) (`ADB / Shell` UID 2000 veya `Root` UID 0) yetkisini kullanarak Android cihazlarda yerel APK kurulumunu hızlandıran açık kaynaklı bir geliştirici aracıdır. Kırılgan hidden `IPackageInstaller` reflection çağrıları veya Android 16 üzerinde Shizuku 13.6.0 ile çökebilen (`LoadedApk.makeApplicationInner` NPE) `UserService` süreçleri yerine, APK verisini doğrudan `IShizukuService.newProcess` üzerinden `cmd package install -S` komutuna aktarır.

Bu mimari **depolama izni gerektirmez**, `UserService` başlatma gecikmesi olmadan anında bağlanır ve Android 8'den Android 16'ya (SDK 36) kadar kararlı çalışır.

## Özellikler

- **Doğrudan Shell Akışı:** APK dosyalarını gerçek zamanlı aktarım ilerlemesi ve 120 saniyelik zaman aşımı korumasıyla `cmd package install -S <boyut>` üzerinden kurar.
- **Geliştirici Kurulum Bayrakları:**
  - `-r` — Uygulama verilerini koruyarak mevcut paketin üzerine yazma
  - `-t` — `testOnly` (debug / Android Studio) paketlerine izin verme
  - `--bypass-low-target-sdk-block` — Android 14+ düşük `targetSdk` engelini aşma
  - `-d` — Sürüm düşürme izni (eski sürüm algılandığında otomatik seçilir)
  - `-g` — İstenen tüm çalışma zamanı izinlerini kurulumda otomatik verme
  - `-i <paket>` — Opsiyonel özel yükleyici paket adı belirleme
- **Paket İnceleme:** Kurulum öncesinde uygulama simgesi, paket kimliği, sürüm karşılaştırması (`Yeni Kurulum`, `Güncelleme`, `Yeniden Kurulum`, `Sürüm Düşürme`), `minSdk` / `targetSdk`, dosya boyutu ve SHA-256 imza özetini gösterir.
- **Sistem Entegrasyonu:** `ACTION_VIEW` ve `ACTION_SEND` desteği sayesinde dosya yöneticisi, tarayıcı veya mesajlaşma uygulamalarındaki `.apk` dosyaları doğrudan Kodmak ile açılabilir.
- **Anlaşılır Hata Tanılama:** Yaygın `INSTALL_FAILED_*` kodlarını (Xiaomi/HyperOS `INSTALL_FAILED_USER_RESTRICTED`, Play Protect engelleri, ABI ve imza uyumsuzlukları dahil) açıklarken ham terminal çıktısını da gösterir.
- **Çoklu Dil Desteği:** Dahili İngilizce ve Türkçe (`values-tr`) dil desteği.

## Mimari

| Bileşen | Görev |
| --- | --- |
| `ShizukuManager` | Shizuku binder yaşam döngüsü, izin yönetimi, `IShizukuService.newProcess` akışı, zaman aşımı kontrolü ve `pm` hata ayrıştırma |
| `ApkMetadataReader` | APK metadata okuma, kurulu sürüm karşılaştırması, SHA-256 sertifika özeti ve otomatik geçici önbellek temizliği |
| `MainViewModel` | Tek yönlü arayüz durumu (`StateFlow`), eşzamanlı kurulum koruması ve yaşam döngüsü güvenli intent yönetimi |
| `KodmakApp` | Tek ekranlı Jetpack Compose + Material 3 (Dynamic Color) arayüzü |

## Gereksinimler

- Android 8.0+ (API 26+) — PC'siz Kablosuz Hata Ayıklama için Android 11+ önerilir
- Cihazda kurulu ve aktif çalışan [Shizuku](https://shizuku.rikka.app/)

## Kaynaktan Derleme

```bash
git clone https://github.com/ApoBen/Kodmak.git
cd Kodmak
./gradlew assembleDebug
```

Debug APK dosyası `app/build/outputs/apk/debug/app-debug.apk` konumunda oluşturulur.

İmzalı release APK derlemek için:

```bash
KEYSTORE_PATH=/path/to/release.keystore \
KEYSTORE_PASSWORD=store_sifresi \
KEY_ALIAS=alias_adi \
KEY_PASSWORD=key_sifresi \
./gradlew assembleRelease
```

## Lisans

Kodmak, [MIT Lisansı](LICENSE) altında dağıtılmaktadır.
