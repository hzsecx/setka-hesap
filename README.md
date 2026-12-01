# Setka Hesap

Betonarme tor (beton setka) və çeper setka (rabitsa) metrajı və qiymət
hesablayıcısı. Oflayn işləyir, Azərbaycan dilində, tək valyuta — manat (₼),
tətbiq daxilində yenilənmə.

## Özellikler

- **Beton setka:** uzun atma sayı, qısa atma sayı, setkanın uzunu/eni, məftil
  qalınlığı (mm), məftil qiyməti (₼/kq), usta pulu (₼). Nəticə: uzun/qısa
  atmaların metri, cəmi metr, çəki (0,00617 × məftil²), məftil xərci, yekun.
- **Çeper setka:** 13,4 × məftil² (mm) ÷ göz (mm) = 1 m² çəki (kq); × tor
  hündürlüyü × tor uzunluğu = 1 top çəkisi; məftil qiyməti (₼/kq) ilə 1 top
  qiyməti; hasar uzunluğuna görə top sayı, ümumi çəki, məftil xərci, usta pulu
  (₼/m²), əlavə xərc, qeyd və yekun təmiz qiymət.
- **Kilid:** 4 rəqəmli PIN (PBKDF2), 5 səhv cəhddən sonra 30 saniyə blok; Android 9+ barmaq izi (platform `BiometricPrompt`); 60 saniyə arxa planda qalanda avtomatik kilid.
- **Ayarlar:** PIN dəyişmə, barmaq izi açarı, açılışda yeniləmə yoxlaması, versiya, GitHub linki.
- **Güncelleme:** `version.json` okunur, yeni `versionCode` varsa "Güncelle"
  düğmesi APK'yı indirir ve `PackageInstaller` ile kurar. Aynı imza anahtarı
  kullanıldığı için uygulama silinip yeniden kurulmaz, üzerine güncellenir.

## İndir

[Son APK](https://github.com/hzsecx/setka-hesap/releases/latest)

## Derleme (Gradle yok)

Gereken: JDK 17+, Android SDK (platform 34, build-tools 35.0.0).

```bash
./test.sh           # düstur testleri (All tests passed)
./build.sh          # -> dist/setka-hesap-<sürüm>.apk
```

Betik sırası: `aapt2 compile` → `aapt2 link` → `javac --release 8` → `d8` →
`zipalign` → `apksigner`. İmza anahtarı `keystore/setka-release.jks`
(alias `setka`, parola `setka2026`, `SETKA_KS_PASS` ile değiştirilebilir).

> **Önemli:** Güncellemelerin çalışması için her sürüm aynı keystore ile
> imzalanmalı ve `versionCode` artırılmalıdır.

## Sürüm yayınlama

1. `version.properties` içinde `VERSION_CODE` ve `VERSION_NAME` artır.
2. `./build.sh`
3. `gh release create v<ad> dist/setka-hesap-<ad>.apk --title ... --notes ...`
4. `version.json` içindeki `versionCode`, `versionName`, `apkUrl` ve `notes`
   alanlarını güncelle, commit + push.

Uygulama `version.json` dosyasını `main` dalından okur:
`https://raw.githubusercontent.com/hzsecx/setka-hesap/main/version.json`

## Yapı

```
AndroidManifest.xml
res/                     # strings (az), tema, ikonlar
src/com/hzsetka/setka/
  MainActivity.java      # sekmeler, girişler, nəticələr, yeniləmə axını
  Calc.java              # təmiz hesablama (kq/m², top, qiymət)
  Updater.java           # version.json, indirme, PackageInstaller
  InstallReceiver.java   # kurulum sonucu
  Prefs.java  Ui.java
build.sh                 # Gradle'sız derleme
version.properties       # sürüm kaynağı
version.json             # istemcilere sunulan güncelleme bilgisi
keystore/                # kalıcı imza anahtarı
```

## Notlar

- Minimum Android 8.0 (API 26), hedef API 34.
- Kurulum onayı Android tarafından gösterilir; tamamen sessiz güncelleme için
  cihaz sahibi (device owner) veya root gerekir.
- Keystore herkese açık repoda tutulur; buna karşılık gelen paket adı yalnızca
  bu uygulamaya aittir.
