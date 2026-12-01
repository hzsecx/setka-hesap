# Setka Hesap

Betonarme hasır (beton setka) ve tel örgü / panel çit (çeper setka) metrajı ve
maliyet hesaplayıcı. Çevrimdışı çalışır, Türkçe ve Rusça arayüz, uygulama içi
güncelleme.

## Özellikler

- **Beton setka:** en × boy, kat sayısı, göz aralığı (10/15/20 cm), tel çapı
  (6/8/10/12 mm), fire %. Sonuç: alan, kg/m², toplam ağırlık, fire dahil ağırlık,
  2.15 × 5.00 m panel adedi, maliyet.
- **Çeper setka:** çevre, yükseklik, panel genişliği, gergi sırası, kapı adedi ve
  genişliği, panel/direk fiyatı. Sonuç: panel, direk, tel örgü m², gergi teli,
  maliyet.
- **Ayarlar:** TR/RU dil, para birimi (₺ $ € ₽ so'm), açılışta güncelleme kontrolü.
- **Güncelleme:** `version.json` okunur, yeni `versionCode` varsa "Güncelle"
  düğmesi APK'yı indirir ve `PackageInstaller` ile kurar. Aynı imza anahtarı
  kullanıldığı için uygulama silinip yeniden kurulmaz, üzerine güncellenir.

## İndir

[Son APK](https://github.com/hzsecx/setka-hesap/releases/latest)

## Derleme (Gradle yok)

Gereken: JDK 17+, Android SDK (platform 34, build-tools 35.0.0).

```bash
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
res/                     # strings (tr, ru), tema, ikonlar
src/com/hzsetka/setka/
  MainActivity.java      # sekmeler, girişler, sonuçlar, güncelleme akışı
  Calc.java              # saf hesaplama (kg/m², panel, maliyet)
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
