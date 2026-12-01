# 05. Platforma və texniki məhdudiyyətlər

**Repo:** `/root/hesab`  
**Tarix:** 2026-12-01  
**Rejim:** yalnız oxu və plan. `src/` fayllarına toxunulmayıb, build aparılmayıb.  
**Konteks:** saf Java, Gradle yox, AndroidX yox, minSdk 26, targetSdk 34, `aapt2` + `javac` + `d8` + `apksigner`.

---

## Özet

- Tətbiq tamamilə platform API üzərindədir: `Activity`, proqramatik `View`, `SharedPreferences`, `HttpURLConnection`, `PackageInstaller`. Bu, `build.sh`-ın AAR/Gradle dəstəyi olmaması ilə uyğundur və saxlanmalıdır.
- 64 modernləşdirmə ideyası qiymətləndirildi: **43 mümkün**, **14 qismən**, **7 kitabxana lazım**. Kitabxana tələb edənlərin hamısı P2-dir və ya "etmə" kateqoriyasındadır.
- Platform-only dəstlə əldə edilə bilən əsas dəyər: CSV/PDF ixracı + SAF, PIN + KeyStore, JSON tarixçə və bakap, bildiriş, custom-scheme dərin link, AZ rəqəm formatı. Bunların heç biri AndroidX tələb etmir.
- Kitabxana tələb edənlər: AppCompat/Material, Room, WorkManager, `EncryptedSharedPreferences`, barkod skanı, bulud sinxronizasiyası. Bunlar ya P2, ya da texniki olaraq tövsiyə edilmir.
- Cari APK 378 KB, `classes.dex` 44.6 KB, ikon resursları təxminən 344 KB (xam). Platform-only əlavələr +20-60 KB DEX verir. AndroidX isə +3-6 MB və `build.sh`-ın yenidən qurulması deməkdir.
- **P0 siyahısı:** `versionCode` üçün tək mənbə, keystore məxfiliyi və endirilən APK-nın yoxlanması, AZ rəqəm formatı, `classes2.dex` zip problemi, `dataExtractionRules`/backup qaydaları, AndroidX-siz qərarın rəsmiləşdirilməsi.
- Ən böyük texniki risk: `versionCode` 4 yerdə əl ilə saxlanılır və keystore açıq repodadır. Bu ikisi yeniləmə zəncirini sındıra bilər.

---

## Məhdudiyyətlər

### M1. Build zənciri və asılılıq siyasəti

`build.sh` ardıcıllığı:

`aapt2 compile` -> `aapt2 link` -> `javac --release 8` -> `d8` -> `zip classes.dex` -> `zipalign` -> `apksigner`.

Faktlar:

- Gradle, AAR emalı, manifest merge, R sinfi merge, resource shrink, R8 shrink yoxdur.
- `versionCode`/`versionName` yalnız `version.properties`-dən oxunur və `aapt2 link`-ə ötürülür (`build.sh:12-13, 27-31`).
- APK-ya yalnız `build/dex/classes.dex` əlavə olunur (`build.sh:45-46`). DEX 64K metod həddini keçərsə, `d8` `classes2.dex` yaradacaq, amma `build.sh` onu APK-ya qoymayacaq. Bu, səssiz qırılmadır.
- `javac --release 8`: Java 8 sintaksisi və API səviyyəsi. `record`, `sealed`, `var`, text block yoxdur. `java.time`, lambda, default metodlar API 26 üçün d8 tərəfindən desugar olunur.
- Hər build `rm -rf build` ilə tam təmizlənir, inkremental deyil.
- `apksigner` yalnız v1/v2-ni açıq verir, v3/v4 default davranışa buraxılır (`build.sh:50-52`).

**Nəticə:** platform API ilə həll olunan funksiyalar üçün build dəyişikliyi tələb olunmur. Təmiz Java jar-ları (məsələn ZXing core) `libs/` qovluğu, `javac -cp` və `d8` giriş siyahısı ilə 5-10 sətirlik dəyişikliklə mümkündür. AndroidX AAR-ları üçün isə ayrıca "mini-Gradle" lazımdır: AAR unpack, `res/` birləşməsi, `AndroidManifest.xml` merge, `R.txt`/`R.java` merge, Kotlin stdlib, manifest placeholders. Bu, ayrı layihədir və P2-dən yuxarı tövsiyə olunmur.

**Asılılıq qərar qaydası (təklif):**

1. Əvvəl platform API axtarılır. API 26+ üçün mövcuddursa, kitabxana əlavə edilmir.
2. Təmiz Java, AAR-sız, manifest/resurs tələb etməyən jar yalnız o halda əlavə olunur ki, ölçüsü <300 KB olsun və funksiya kritik olsun.
3. AAR, Kotlin və ya manifest merge tələb edən hər şey yalnız `build.sh` ayrıca modernləşdirildikdən sonra müzakirə olunur.
4. Rəng, ikon, tipografiya üçün platform resursları kifayətdir. Material Components tələb olunmur.

### M2. Runtime platforması və API boşluqları

- minSdk 26, targetSdk 34, compileSdk 34 (`android.jar`).
- API 26/27-də `BiometricPrompt` yoxdur, `FingerprintManager` var. API 28+ `BiometricPrompt`, API 29+ `BiometricManager`, API 30+ `setAllowedAuthenticators`.
- API 29+ `MediaStore.Downloads`, API 33+ `POST_NOTIFICATIONS`, API 33+ `localeConfig` və per-app language, API 31+ splash və `dataExtractionRules`, API 34 foreground service type məcburidir.
- `android:configChanges="orientation|screenSize|keyboardHidden|uiMode"` (`AndroidManifest.xml:22`) fırlatmada activity-ni yenidən yaratmır. `screenLayout`, `smallestScreenSize`, `density` yoxdur, ona görə qatlanan cihaz, multi-window və density dəyişməsi activity-ni yenidən yarada bilər.
- `android:supportsRtl="true"` (`AndroidManifest.xml:17`), amma UI-da `setPadding(left, right)` və `leftMargin`/`rightMargin` istifadə olunur (`Ui.java`, `MainActivity.java`). AZ LTR olsa da, RTL cihazda natamam güzgülənmə yaranır.

### M3. Yaddaş, backup və cache

- Hazırda yalnız `SharedPreferences` (`Prefs.java`, fayl `setka`) və `version.json` var. SQLite, tarixçə faylı, backup qaydası yoxdur.
- `allowBackup="true"` (`AndroidManifest.xml:13`). `fullBackupContent` və `dataExtractionRules` yoxdur. Gələcəkdə PIN, token və ya şəxsi qeydlər əlavə olunarsa, bu, sızma riskidir.
- `Prefs.resetValues` hər `VERSION_CODE` dəyişikliyində bütün qiymətləri silir (`MainActivity.java:57-58`, `Prefs.java:35-42`). Bu, məhsul davranışıdır, amma versiya mənbəyi dəyişəndə diqqət tələb edir.
- `Updater.download` faylı `getCacheDir()/update.apk`-a yazır (`Updater.java:83`). Cache sistem tərəfindən təmizlənə bilər. Yer yoxlaması (`StatFs`) və köhnə fayl təmizliyi yoxdur.
- `PackageInstaller` sessiyasına yazılan APK sistem tərəfindən kopyalanır, ona görə `apk.delete()` çağırışı quraşdırmanı pozmur (`Updater.java:142-159`).

### M4. UI, ölçülər və lokallaşdırma

- Bütün UI proqramatikdir (`Ui.java`, `MainActivity.java`), layout XML yoxdur. Tema platform `Theme.Material.NoActionBar`, tünd sabit rənglər (`res/values/styles.xml`).
- `Ui.n` və `Ui.money` `NumberFormat.getNumberInstance(Locale.getDefault())` istifadə edir (`Ui.java:132-145`). Cihaz dili `az` deyilsə, onluq və minlik ayırıcıları dəyişir. `Ui.num` yalnız vergülü nöqtəyə çevirir, minlik ayırıcısını qəbul etmir (`Ui.java:124-130`).
- `strings.xml` yalnız default `values/`-dədir, yəni bütün cihazlarda AZ görünür. "AZ tək dil" qərarı ilə uyğundur.
- Ölçülər `dp`/`sp` ilə verilir, amma iki sütunlu sətirlər sabit `weight` ilədir. 320dp enində və ya 200% font ölçüsündə sıxılma riski var.
- Status/navigation bar rəngləri proqramatik verilir (`MainActivity.java:60-61`). Edge-to-edge və insets idarəsi yoxdur.

### M5. İmzalama və yeniləmə

- `versionCode` 4 yerdə: `AndroidManifest.xml:5` (11), `version.properties:1` (11), `MainActivity.java:29` (11), `version.json` (11). Yalnız `version.properties` build-a təsir edir. `MainActivity` müqayisə üçün öz sabitini istifadə edir (`MainActivity.java:499`). Biri unudularsa, yeniləmə tapılmır və ya tətbiq özünü köhnə sayır.
- `Updater` üç mənbədən `version.json` oxuyur: release asset, raw GitHub, jsDelivr (`Updater.java:19-24`). HTTPS var, lakin endirilən APK-nın paket adı, versiya və imzası quraşdırmadan əvvəl yoxlanmır. `PackageInstaller` yalnız eyni imza sahibini qəbul edir.
- Keystore `keystore/setka-release.jks`, default parol `setka2026` və README-də açıqdır. Repo ictimaidir. Bu o deməkdir ki, istənilən şəxs eyni sertifikatla yüksək `versionCode`-lu APK imzalayıb yaya bilər. `PackageInstaller` onu "eyni imza" kimi qəbul edər.
- `REQUEST_INSTALL_PACKAGES` və `canRequestPackageInstalls` axını işləyir (`MainActivity.java:528-556`). Android 14-də istifadəçi təsdiqi qalır.
- `versionCode` azaldıla bilməz. Rollback və "bad update" geri qaytarma strategiyası yoxdur.

### M6. Ölçü və build büdcəsi

Cari ölçmələr (`build/`, `dist/setka-hesap-2.0.apk`):

| Element | Ölçü |
|---|---:|
| APK | 378 KB |
| `classes.dex` | 44.6 KB |
| `res/drawable-nodpi/icon_fg.png` | 173.5 KB |
| mipmap ikonları (5 sıxlıq, 2 variant) | ~170 KB |
| `resources.arsc` | 7.7 KB |
| `AndroidManifest.xml` | 2.9 KB |

- Platform-only əlavələr (CSV/PDF/PIN/biometrika/deep link/bildiriş) DEX-i təxminən 20-60 KB, resursları 5-20 KB artırır. APK praktiki olaraq 400-450 KB qalır.
- AndroidX `core` + `appcompat` + `material` + Kotlin stdlib: təxminən 3-6 MB APK, 15-30K metod. R8 olmadan bu, 64K həddinə yaxınlaşma və yuxarıdaki `classes2.dex` zip problemi deməkdir.
- Təmiz Java jar: jar ölçüsü qədər DEX, sıxılmış APK-da təxminən 50-60%. Məsələn 500 KB ZXing core -> ~300 KB APK.
- Build vaxtı: cari tam build saniyələrlədir. AAR/Kotlin əlavəsi ilə 10-60 saniyə, R8 ilə daha çox. İnkremental olmadığı üçün hər dəyişiklik tam builddir.

---

## İdeya-qiymətləndirmə cədvəli

**İşarələr:**  
✅ **Mümkün**: platform API kifayətdir.  
◐ **Qismən**: platform ilə mümkündür, amma fallback, əlavə kod və ya məhdudiyyət var.  
📚 **Kitabxana lazım**: AAR/Kotlin və ya `build.sh` dəyişikliyi tələb edir.

**Prioritet:** P0 = indi, funksional düzgünlük və təhlükəsizlik. P1 = növbəti məhsul artımı. P2 = gələcək və ya opsional.

### A. Memarlıq və asılılıqlar

| ID | İdeya | Qiymət | Səbəb / platform API | Ölçü, build təsiri | P |
|---|---|---|---|---|---|
| A1 | AndroidX-siz platform-only arxitekturada qalmaq | ✅ | Hazırkı 6 Java faylı və `build.sh` bununla tam uyğundur. Heç bir AndroidX sinfi yoxdur. | 0 | **P0** |
| A2 | AppCompat/Material Components-a keçid | 📚 | AAR, resurs merge, manifest merge, Kotlin stdlib tələb edir. `build.sh` AAR emal etmir. | +3-6 MB APK, +15-30K metod, build +10-60 s | P2 |
| A3 | Təmiz Java jar kitabxanaları (`libs/`) | ◐ | `build.sh`-a `libs/*.jar` əlavə etmək 5-10 sətir. AAR deyilsə, manifest/resurs merge lazım deyil. | Jar ölçüsü qədər DEX | P1 |
| A4 | Kotlin dilinə keçid | 📚 | Kotlin compiler, stdlib, Gradle və ya ayrı `kotlinc` addımı tələb edir. Mövcud toolchain-də yoxdur. | +1.5 MB stdlib, build + | P2 |
| A5 | R8/ProGuard ilə kiçiltmə | ✅ | `build-tools` daxilində R8 var, `d8` əvəzinə R8 çağırışı mümkündür. Kod refleksiyadan istifadə etmir. | APK -10-30%, build + | P2 |
| A6 | Çoxdex (`classes2.dex`) dəstəyi | ✅ | `build.sh` yalnız `classes.dex` zip edir. `build/dex/*.dex` zip etmək kifayətdir. | 0, kritik düzəliş | **P0** |

### B. Fayl ixracı, SAF, cache

| ID | İdeya | Qiymət | Səbəb / platform API | Ölçü, build təsiri | P |
|---|---|---|---|---|---|
| B1 | CSV ixracı | ✅ | Saf Java generasiyası + `ACTION_CREATE_DOCUMENT` (API 19+) + `ContentResolver.openOutputStream`. | +5-10 KB DEX | P1 |
| B2 | PDF hesabat | ✅ | `android.graphics.pdf.PdfDocument` (API 19+) + `Canvas` + `Paint`. Sistem fontu AZ simvollarını dəstəkləyir. | +10-20 KB DEX, fayl 10-50 KB | P1 |
| B3 | Çap (`PrintManager`) | ✅ | `PrintManager` + `PrintDocumentAdapter` (API 19+). PDF-i çap axınına ötürmək olar. | +5 KB DEX | P1 |
| B4 | Fayl paylaşımı (`ACTION_SEND` + `content://`) | ◐ | `FileProvider` AndroidX-dir. Platform ekvivalenti: kiçik `ContentProvider` (`openFile`, `query`) + `grantUriPermissions`. `file://` API 24+ qadağandır. | +60-100 sətir, +5 KB | P1 |
| B5 | `Downloads`-a birbaşa yazma | ◐ | `MediaStore.Downloads` yalnız API 29+. API 26-28 üçün `WRITE_EXTERNAL_STORAGE` runtime icazəsi lazımdır. SAF daha təmizdir. | İcazə + branch | P1 |
| B6 | Excel `.xlsx` ixracı | ◐ | OOXML əl ilə ZIP+XML kimi yazıla bilər, amma xəta riski yüksəkdir. Apache POI bir neçə MB və Java 8 uyğunsuzluğu gətirir. | +0 və ya +5 MB | P2 |
| B7 | SAF ilə bakap faylı (export/import) | ✅ | `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`, JSON formatı. İcazə tələb etmir. | +5-10 KB | P1 |
| B8 | Cache təmizliyi və yer yoxlaması | ✅ | `getCacheDir()`, `StatFs.getAvailableBytes()`, köhnə `update.apk` silinməsi. | +2 KB | P1 |
| B9 | İkonların kiçildilməsi (WebP/vektor) | ✅ | `aapt2` WebP və vektor drawable dəstəkləyir. `icon_fg.png` 173 KB-ı kiçiltmək APK-nı ~100 KB azaldır. | APK -50-150 KB | P2 |

### C. Təhlükəsizlik, PIN, biometrika

| ID | İdeya | Qiymət | Səbəb / platform API | Ölçü, build təsiri | P |
|---|---|---|---|---|---|
| C1 | PIN kilidi | ✅ | `PBKDF2WithHmacSHA256` + təsadüfi salt + sabit vaxtlı müqayisə. `javax.crypto` platformadır. | +5-10 KB | P1 |
| C2 | KeyStore ilə AES-GCM şifrələmə | ✅ | `AndroidKeyStore`, `KeyGenerator`, `Cipher` (API 23+). `setUserAuthenticationRequired` biometrikeyə bağlamaq üçün. | +5 KB | P1 |
| C3 | Biometrik giriş | ◐ | API 28+ `BiometricPrompt`. API 26-27 üçün `FingerprintManager` fallback. `USE_BIOMETRIC` (28+) / `USE_FINGERPRINT` (26-27). | +100-150 sətir | P1 |
| C4 | `EncryptedSharedPreferences` | 📚 | `androidx.security:security-crypto` AAR və Keystore wrapper tələb edir. Kitabxana deprecated-dır. Platformda əl ilə eyni funksiya mümkündür. | +1 MB, AAR | P2 |
| C5 | App lock timeout, cəhd limiti, backoff | ✅ | `onPause`/`onResume`, `SystemClock.elapsedRealtime`, `SharedPreferences` sayğacı. | +3 KB | P1 |
| C6 | Endirilən APK-nın imza yoxlanması | ✅ | `PackageManager.getPackageArchiveInfo` + `GET_SIGNING_CERTIFICATES` (API 28+) / `GET_SIGNATURES` (26-27), SHA-256 müqayisəsi. | +20-40 sətir | **P0** |
| C7 | Keystore-un repo-dan çıxarılması, CI secret | ✅ | Proses və konfiqurasiya işi. Kod dəyişikliyi tələb etmir, amma buraxılış axını dəyişir. | 0 | **P0** |
| C8 | Root/tamper aşkarlanması | ◐ | Sadə `su`/debug yoxlaması mümkündür, etibarlı deyil. Play Integrity API kitabxana və Google Play xidməti tələb edir. | +2 KB / kitabxana | P2 |

### D. Yaddaş: SQLite, JSON, backup

| ID | İdeya | Qiymət | Səbəb / platform API | Ölçü, build təsiri | P |
|---|---|---|---|---|---|
| D1 | SQLite tarixçə | ✅ | `SQLiteOpenHelper` platformadır. Kiçik sxem, indekslər, axtarış. Room lazım deyil. | +10-20 KB | P2 |
| D2 | JSON/JSONL tarixçə | ✅ | `org.json` platformadır. Yaddaş kiçikdirsə, fayl + atomik yazma (`tmp` + `rename`) kifayətdir. | +5 KB | P1 |
| D3 | Room | 📚 | Annotation processor, AndroidX, Gradle/KAPT tələb edir. Mövcud `javac` axınında praktiki deyil. | +1-2 MB | P2 |
| D4 | Auto Backup | ✅ | `allowBackup=true` artıq var. `fullBackupContent` (API 23-30) və `dataExtractionRules` (API 31+) ilə idarə olunur. | 0 | P1 |
| D5 | Backup-dan secret/cache çıxarma | ✅ | XML qaydaları ilə `shared_prefs` və fayllar seçilir. Cache onsuz da backup-dan kənardır. | 0 | P1 |
| D6 | Portativ şifrəli bakap | ✅ | İstifadəçi parolu + PBKDF2 + AES-GCM. Keystore-a bağlı açarla edilən bakap başqa cihazda açılmaz. | +10 KB | P1 |

### E. Bildirişlər, background, deep link, widget

| ID | İdeya | Qiymət | Səbəb / platform API | Ölçü, build təsiri | P |
|---|---|---|---|---|---|
| E1 | Yeniləmə bildirişi | ✅ | `NotificationChannel` (API 26+), `Notification.Builder`, `PendingIntent`. | +5 KB | P1 |
| E2 | `POST_NOTIFICATIONS` icazəsi | ✅ | API 33+ runtime icazə. İmtina halında daxili banner saxlanmalıdır. | +2 KB | P1 |
| E3 | `JobScheduler` ilə dövri yoxlama | ✅ | API 21+. Minimum dövr 15 dəqiqə. `setPersisted` üçün `RECEIVE_BOOT_COMPLETED`. | +5 KB | P2 |
| E4 | WorkManager | 📚 | AndroidX AAR, Room/sqlite əlavələri, manifest merge. Platformda `JobScheduler` kifayətdir. | +1 MB | P2 |
| E5 | Dəqiq xatırlatma (`AlarmManager`) | ◐ | API 31+ `SCHEDULE_EXACT_ALARM` istifadəçi tərəfindən verilməlidir. `canScheduleExactAlarms()` yoxlanmalıdır. | +3 KB | P2 |
| E6 | Boot receiver | ✅ | `RECEIVE_BOOT_COMPLETED` + `BOOT_COMPLETED` receiver. Yalnız lazım olan işi yenidən qur. | +2 KB | P2 |
| E7 | Uzun background iş üçün foreground service | ✅ | API 26+ notification, API 34 `foregroundServiceType` məcburi. İxrac qısa olduğu üçün tövsiyə edilmir. | +5 KB, risk | P2 |
| E8 | Custom-scheme dərin link (`setka://...`) | ✅ | `intent-filter` + `BROWSABLE`, `launchMode=singleTop`, `onNewIntent`. Parametrlər yoxlanmalıdır. | +2 KB | P1 |
| E9 | HTTPS App Links (autoVerify) | ◐ | `assetlinks.json` domen kökündə olmalıdır. `raw.githubusercontent.com` bunu verə bilmir, GitHub Pages lazımdır. | +1 KB + hostinq | P2 |
| E10 | Ana ekran widget-ı | ◐ | `AppWidgetProvider` + `RemoteViews`. Yalnız məhdud view dəsti, 30 dəqiqə minimum yenilənmə. Glance/Compose mümkün deyil. | +15-25 KB + layout XML | P2 |
| E11 | Bildiriş düymələri (Yenilə/Sonra) | ✅ | `Notification.Action` + `PendingIntent`. API 31+ trampoline qadağasına diqqət: birbaşa activity PendingIntent istifadə et. | +2 KB | P1 |

### F. Lokallaşdırma, RTL, ölçülər, orientation

| ID | İdeya | Qiymət | Səbəb / platform API | Ölçü, build təsiri | P |
|---|---|---|---|---|---|
| F1 | AZ tək dil, default `values/` | ✅ | Artıq belədir. `values-az` əlavə etmək məcburi deyil, çünki default AZ-dir. | 0 | **P0** |
| F2 | Açıq AZ rəqəm formatı | ✅ | `Locale.forLanguageTag("az")` + `DecimalFormatSymbols` + `DecimalFormat`. Cihaz dilindən asılılığı aradan qaldırır. | +2 KB | **P0** |
| F3 | Onluq ayırıcı girişinin normallaşdırılması | ✅ | `InputFilter` və ya `TextWatcher` ilə yalnız bir ayırıcı, minlik ayırıcısı olmadan. Həm `,` həm `.` qəbul edilsin. | +2 KB | **P0** |
| F4 | RTL dəstəyi | ◐ | `supportsRtl=true`, amma `left/right` padding və margin-lər qarışıq mirror verir. AZ LTR-dir, `supportsRtl=false` daha təmizdir. | 0 | P2 |
| F5 | Kiçik/böyük ekran uyğunluğu | ◐ | Proqramatik UI-da `smallestScreenWidthDp` yoxlanışı və tək sütuna keçid mümkündür. Resurs qualifier-ləri də işləyir. | +5 KB | P1 |
| F6 | Font ölçüsü və əlçatanlıq | ✅ | `sp` artıq istifadə olunur. `contentDescription`, 48dp toxunma sahəsi, kontrast yoxlanmalıdır. | +2 KB | P1 |
| F7 | Orientation və `configChanges` auditi | ✅ | Hazırda fırlatma activity-ni yenidən yaratmır. `screenLayout|smallestScreenSize|density` əlavə etmək və ya `configChanges`-i çıxarıb state saxlamaq lazımdır. | 0 | P1 |
| F8 | `localeConfig` / per-app language | ✅ | API 33+ üçün `res/xml/locales_config.xml`. Tək dil olduğu üçün indi lazım deyil. | +1 KB | P2 |
| F9 | API 31 splash screen | ✅ | `windowSplashScreenBackground`/`windowSplashScreenAnimatedIcon` theme atributları. | +1 KB | P2 |
| F10 | Edge-to-edge və insets | ◐ | API 30+ `WindowInsets`. Target 34-də məcburi deyil, target 35-də məcburi olacaq. | +3 KB | P2 |

### G. İmzalama, versiya, yeniləmə

| ID | İdeya | Qiymət | Səbəb / platform API | Ölçü, build təsiri | P |
|---|---|---|---|---|---|
| G1 | `versionCode` üçün tək mənbə | ✅ | `build.sh` `BuildInfo.java` yarada bilər və ya kod `PackageManager.getPackageInfo().versionCode` oxuya bilər. | 0 | **P0** |
| G2 | `version.json` uyğunluq yoxlaması | ✅ | Build/CI addımı: `version.properties` ilə `version.json` və manifest müqayisəsi. Uyğunsuzluqda build dayanır. | 0 | **P0** |
| G3 | Endirilən APK-nın paket/versiya/imza yoxlanması | ✅ | `getPackageArchiveInfo`, `GET_SIGNING_CERTIFICATES`/`GET_SIGNATURES`, SHA-256 pin. `PackageInstaller`-dən əvvəl. | +30 sətir | **P0** |
| G4 | Keystore-un oflayn backup-ı və CI secret | ✅ | JKS repo-dan çıxarılmalı, parol default olmamalı, oflayn nüsxə saxlanmalıdır. | 0 | **P0** |
| G5 | v3/v4 imza və açar rotasiyası | ✅ | `apksigner` v3/v4 dəstəkləyir. Rotasiya `--lineage` və API 28+ tələb edir, köhnə açarla imzalanmış lineage lazımdır. | 0 | P2 |
| G6 | targetSdk 35-ə keçid | ◐ | API 35 edge-to-edge məcburi edir, insets işi tələb olunur. Native lib yoxdur, 16 KB səhifə problemi yoxdur. | +3 KB | P2 |
| G7 | Beta/kanal (stable/beta) | ✅ | `version.json`-a `channel` sahəsi və ayrı URL. Kod dəyişikliyi kiçikdir. | +1 KB | P2 |
| G8 | Rollback və "bad update" qoruması | ✅ | `versionCode` monotonluğu, son işlək versiyanın saxlanması, `version.json`-da minimum versiya. Tam rollback Android-də mümkün deyil. | +2 KB | P1 |

### H. Digər modernləşdirmə ideyaları

| ID | İdeya | Qiymət | Səbəb / platform API | Ölçü, build təsiri | P |
|---|---|---|---|---|---|
| H1 | Hesablama tarixçəsi ekranı | ✅ | JSON və ya SQLite + sadə siyahı. `ListView`/`LinearLayout` kifayətdir. | +10 KB | P1 |
| H2 | Qrafik/cədvəl vizuallaşdırması | ✅ | `View.onDraw` + `Canvas` ilə sadə bar/xətt qrafiki. Kitabxana lazım deyil. | +10-20 KB | P2 |
| H3 | QR kod ilə paylaşım | ◐ | ZXing core təmiz Java jar kimi əlavə oluna bilər. Öz QR encoder-i yazmaq da mümkündür, amma risklidir. | +300 KB APK | P2 |
| H4 | Barkod/kamera skanı | 📚 | CameraX və ya ML Kit AAR, kamera icazəsi, Kotlin. Platform-only praktiki deyil. | +5-10 MB | P2 |
| H5 | Lokal crash log | ✅ | `Thread.setDefaultUncaughtExceptionHandler` + fayl. Növbəti açılışda paylaşma təklifi. | +3 KB | P1 |
| H6 | Bulud sinxronizasiyası | 📚 | Backend, autentifikasiya, konflikt həlli, şəbəkə. Kitabxana və ya server tələb edir. | böyük | P2 |

---

## Seçilmiş ideyalar üçün texniki qeydlər

### 1. CSV ixracı (B1)

- `Intent ACTION_CREATE_DOCUMENT`, `type="text/csv"`, `EXTRA_TITLE="setka-YYYY-MM-DD.csv"`.
- Nəticə `onActivityResult` ilə alınır. `ActivityResultContracts` AndroidX-dir, mövcud `Activity` üçün klassik API istifadə olunur.
- Format: UTF-8 BOM (`EF BB BF`) + `;` ayırıcı + onluq vergül. Bu, AZ/TR Excel üçün ən uyğun kombinasiyadır. Başqa alətlər üçün `,` seçimi təklifi verilə bilər.
- Dırnaq escape: `"` -> `""`, sahə daxilində `;`, `"` və sətir keçidi varsa dırnağa alın.
- Sətirlər: başlıq, girişlər, nəticələr, düstur qeydi, tarix/versiya.
- Fayl adı və məzmun istifadəçi tərəfindən seçilir, heç bir storage icazəsi tələb olunmur.

### 2. PDF hesabat (B2)

- `PdfDocument`, A4 ölçüsü 595x842 point, 36-48 point margin.
- `Paint` ilə başlıq, cədvəl sətirləri, altlıq. AZ hərfləri (`ə`, `ı`, `ş`, `ç`, `ğ`, `ö`, `ü`) sistem fontunda var, ayrıca font faylı lazım deyil.
- Mətn ölçmə: `Paint.measureText`, sətir bölmə: `StaticLayout` (API 23+) və ya əl ilə `breakText`.
- Çox səhifə: hər səhifə üçün yeni `PageInfo.Builder(...).create()`, `page.getCanvas()`.
- Yazma: SAF `openOutputStream(uri)` və ya `getExternalFilesDir` + paylaşım. Fayl ölçüsü adətən 10-50 KB.
- `PrintManager` ilə eyni PDF birbaşa çapa verilə bilər (B3). `PrintDocumentAdapter.onWrite` PDF-i `ParcelFileDescriptor`-a yazır.

### 3. Fayl paylaşımı və FileProvider (B4)

- `file://` URI API 24+ `FileUriExposedException` verir.
- Variant 1: `androidx.core.content.FileProvider`, lakin AAR lazımdır.
- Variant 2: öz `ContentProvider`-i:
  - `openFile(uri, mode)` -> `ParcelFileDescriptor.open(file, MODE_READ_ONLY)`;
  - `query` -> `OpenableColumns.DISPLAY_NAME`, `SIZE`;
  - `getType` -> `application/pdf` / `text/csv`;
  - manifest: `android:exported="false"`, `android:grantUriPermissions="true"`;
  - `Intent.FLAG_GRANT_READ_URI_PERMISSION`.
- Təhlükəsizlik: yalnız `cache/export` qovluğuna icazə ver, `..` path traversal yoxla, fayl adını sanitizasiya et.
- Bu, 60-100 sətir kod və AndroidX-siz tam həll deməkdir.

### 4. PIN, KeyStore, biometrika (C1-C5)

- PIN:
  - 4-8 rəqəm, `PBKDF2WithHmacSHA256`, 120.000 iterasiya, 16 bayt salt, 32 bayt hash.
  - Sabit vaxtlı müqayisə (`MessageDigest.isEqual`).
  - Uğursuz cəhd sayğacı: 5 cəhddən sonra 30 saniyə, sonra eksponensial artım. Sayğac `SharedPreferences`-də, `elapsedRealtime` ilə.
  - PIN özü heç vaxt saxlanmır, yalnız hash + salt.
- KeyStore:
  - `KeyGenParameterSpec` + `AES/GCM/NoPadding`, 12 bayt IV, 128 bayt tag.
  - `setUserAuthenticationRequired(true)` və `setInvalidatedByBiometricEnrollment(true)`.
  - `KeyPermanentlyInvalidatedException` tutulmalı, istifadəçiyə "biometrika dəyişdi, PIN ilə daxil ol" mesajı verilməlidir.
- Biometrika:
  - API 28+ `BiometricPrompt` (`android.hardware.biometrics.BiometricPrompt`), `CancellationSignal`, `Executor`.
  - API 29+ `BiometricManager.canAuthenticate()`.
  - API 30+ `setAllowedAuthenticators(BIOMETRIC_STRONG | DEVICE_CREDENTIAL)`.
  - API 26-27: `FingerprintManager.authenticate(CryptoObject)`, `USE_FINGERPRINT`.
  - `ERROR_LOCKOUT`, `ERROR_LOCKOUT_PERMANENT`, `ERROR_NO_SPACE`, `ERROR_UNABLE_TO_PROCESS` halları ayrıca idarə olunmalıdır.
- App lock:
  - `onPause`-da vaxt qeyd et, `onResume`-da 30-120 saniyə keçibsə kilid göstər.
  - Ekran görüntüsünü bloklamaq üçün `FLAG_SECURE` istəyə bağlıdır.

### 5. Yaddaş seçimi: SQLite vs JSON (D1-D6)

- Mövcud məlumat həcmi: ayarlar (10-20 float) + istifadəçi tarixçəsi (gündə 5-50 hesablama). Bu həcm üçün JSON/JSONL kifayətdir.
- JSON üstünlükləri: sadə, asan bakap, `org.json` platformadır, sxem miqrasiyası asandır, fayl ölçüsü kiçikdir.
- JSON riskləri: atomik yazma lazımdır (`tmp` + `fsync` + `rename`), paralel yazma yoxdur, böyük tarixçədə yaddaşa tam oxunur.
- SQLite üstünlükləri: indeksli axtarış, filtr, səhifələmə, çökməyə davamlılıq. 5.000+ qeyd və ya tarixçə axtarışı tələb olunarsa keçilməlidir.
- Tövsiyə: ayarlar `SharedPreferences`-də qalsın, tarixçə əvvəlcə JSONL olsun. Tarixçə böyüyəndə `SQLiteOpenHelper`-ə keçid asandır, çünki `Calc` təmiz Java-dır və saxlanan model ayrıca `Calculation` obyekti kimi çıxarıla bilər.
- Room yalnız AndroidX/Gradle ilə mümkündür, bu repoda tövsiyə edilmir.

**Backup/restore sxemi (təklif):**

```json
{
  "schema": 1,
  "app": "2.1",
  "exportedAt": "2026-12-01T10:00:00Z",
  "settings": { "price_kg": 1.65, "labor_beton": 0.15 },
  "history": [
    { "type": "beton", "payload": { }, "total": 12.34, "note": "" }
  ]
}
```

- `schema` yoxlanılır, naməlum sahələr ignore edilir, ədədlər aralıqda yoxlanılır.
- İdxal rejimi: "əvəz et" və ya "birləşdir". Birləşdirmədə təkrarlanan qeydlər `id`/`timestamp` ilə atılır.
- Bakap faylı istifadəçinin seçdiyi yerə SAF ilə yazılır. Avtomatik bulud bakapı üçün `dataExtractionRules` ayrıca konfiqurasiya olunur.
- Şifrəli bakap istifadəçi parolu ilə edilirsə, PBKDF2 + AES-GCM istifadə et. Keystore açarı ilə şifrələmə başqa cihazda açılmaz, ona görə portativ bakap üçün yaramır.

### 6. Bildirişlər, background, deep link, widget (E1-E11)

- Bildiriş:
  - `NotificationChannel("updates", ...)` API 26+ məcburidir.
  - API 33+ `POST_NOTIFICATIONS` runtime icazəsi. İmtina olunarsa, tətbiq daxilindəki banner və "Yeniləməni yoxla" düyməsi işləməyə davam etsin.
  - Yeniləmə bildirişinə "Yenilə" action-u: birbaşa `MainActivity`-yə `PendingIntent` (immutable), broadcast -> activity trampoline etmə.
- Background:
  - `JobScheduler` dövri yoxlama üçün kifayətdir. Minimum 15 dəqiqə, `setRequiredNetworkType(NETWORK_TYPE_ANY)`, `setPersisted(true)` + `RECEIVE_BOOT_COMPLETED`.
  - `WorkManager` yalnız AAR ilə mümkündür, əlavə dəyəri bu tətbiq üçün azdır.
  - Dəqiq vaxt tələb edən xatırlatma yoxdursa, `AlarmManager` istifadə etmə.
  - API 34-də foreground service yalnız `foregroundServiceType` və uyğun icazə ilə işləyir. Qısa ixrac üçün lazım deyil.
- Deep link:
  - Custom scheme: `setka://calc?kind=ceper&cell=5&wire=2.5&rolls=10`.
  - Manifest: `VIEW`, `BROWSABLE`, `DEFAULT`, `scheme="setka"`, `host="calc"`.
  - `launchMode="singleTop"` + `onNewIntent`; yoxdursa, hər link yeni activity yaradar.
  - Bütün parametrlər `try/catch` ilə parse olunmalı, mənfi və həddindən böyük dəyərlər rədd edilməlidir. Link heç vaxt avtomatik yeniləmə/quraşdırma tetikləməməlidir.
  - HTTPS App Links üçün `https://<domen>/.well-known/assetlinks.json` lazımdır. `raw.githubusercontent.com` kök səviyyədə bu faylı verə bilməz. GitHub Pages və ya öz domeni istifadə oluna bilər, amma bu, P2-dir.
- Widget:
  - `AppWidgetProvider` + `RemoteViews`. Yalnız `TextView`, `Button`, `ImageView`, `LinearLayout` kimi məhdud view-lər.
  - `updatePeriodMillis` minimum 30 dəqiqədir. Daha tez yeniləmə üçün `AlarmManager` (inexact) və ya prefs dəyişikliyində manual update.
  - Klik: `PendingIntent` ilə `setka://...` deep link və ya `MainActivity`.
  - Widget məlumatı `SharedPreferences`-dən oxunur, çünki background-da DB açmaq risklidir.
  - API 31+ widget pinning və preview üçün əlavə metadata tələb olunur.

### 7. Lokallaşdırma və format (F1-F3)

- Tək dil qərarı düzgündür: `values/strings.xml` default AZ-dir. `values-az` əlavə etmək yalnız gələcəkdə EN/RU əlavə olunarsa məna kəsb edir.
- Rəqəm formatı üçün cihaz dilinə güvənmə:
  - `Locale az = Locale.forLanguageTag("az");`
  - `DecimalFormatSymbols s = DecimalFormatSymbols.getInstance(az);`
  - `DecimalFormat f = new DecimalFormat("#,##0.00", s);`
  - `f.setGroupingUsed(true)` və ya maliyyə üçün minlik ayırıcısı seçimi.
- Giriş:
  - `Ui.num` həm `,` həm `.` qəbul etsin, amma hər ikisi varsa, sonuncunu onluq ayırıcı say.
  - Boşluq, apostrof, minlik ayırıcısı kimi simvolları sil.
  - `NaN`, `Infinity`, mənfi və çox böyük dəyərləri rədd et.
- `toUpperCase(Locale.getDefault())` yerinə `toUpperCase(az)` istifadə et. AZ/TR-də `i -> İ` fərqi var.
- Tarix formatı: `SimpleDateFormat("dd.MM.yyyy", az)` və ya `DateTimeFormatter` (API 26+). Azərbaycanda tarix adətən `dd.MM.yyyy`-dir.

### 8. Versiya və imza axını (G1-G4)

- `versionCode` üçün tək mənbə:
  - Variant A: `build.sh` `BuildInfo.java` generasiya etsin (`VERSION_CODE`, `VERSION_NAME`), `javac` siyahısına əlavə olunsun. `MainActivity` bu sabitləri istifadə etsin.
  - Variant B: kod `getPackageManager().getPackageInfo(getPackageName(), 0).versionCode` oxusun. API 28+ `longVersionCode`, API 26-27 `versionCode`. Bu, ən sadə və ən az səhv mənbəyidir.
  - `AndroidManifest.xml`-dəki `versionCode`/`versionName` build zamanı `aapt2` tərəfindən üstələnir, amma manifest dəyərləri yenə də sinxron saxlanmalıdır.
- `version.json` build/CI yoxlaması:
  - `VERSION_CODE` == manifest == `MainActivity` (əgər saxlanılırsa) == `version.json.versionCode`.
  - `versionName` uyğunluğu.
  - `apkUrl` mövcud release-ə işarə edir.
  - Uyğunsuzluqda build uğursuz olsun.
- Endirilən APK yoxlaması:
  - `PackageManager.getPackageArchiveInfo(apkPath, flags)`.
  - Paket adı `com.hzsetka.setka` olmalıdır.
  - `versionCode` gözlənilən `version.json` dəyəri ilə üst-üstə düşməlidir.
  - İmza SHA-256 barmaq izi pin edilmiş dəyərlə müqayisə olunmalıdır. API 28+ `SigningInfo.getApkContentsSigners()`, API 26-27 `PackageInfo.signatures`.
  - Bu yoxlama `PackageInstaller`-dən əvvəl edilməlidir. `PackageInstaller` özü fərqli imzanı rədd edir, amma pin aydın xəta mesajı və müdafiə qatı verir.
- Keystore:
  - JKS repo-dan çıxarılmalı, `keystore/` `.gitignore`-a əlavə olunmalı, parol `SETKA_KS_PASS` mühit dəyişəni ilə verilməlidir.
  - Default parol `setka2026` silinməlidir.
  - Oflyayn iki nüsxə (fiziki və şifrəli bulud) saxlanmalıdır. Açar itirilsə, mövcud istifadəçilər yeni APK-nı quraşdıra bilməz, yalnız silib yenidən quraşdıra bilər.
  - Açar sızıbsa, rotasiya `apksigner --lineage` ilə mümkündür, amma köhnə açarla imzalanmış lineage faylı tələb olunur və API 28+ lazımdır. Bu, P2 səviyyəli bərpa planıdır.

### 9. AndroidX qərarı: nə vaxt və nə üçün

**AndroidX-ə keçmək lazım deyil, çünki:**

- Tətbiqin bütün UI-ı proqramatikdir, RecyclerView, ViewBinding, Navigation, Lifecycle, ViewModel istifadə etmir.
- Bildiriş üçün `NotificationCompat` əvəzinə `Notification.Builder` + `NotificationChannel` kifayətdir (API 26+).
- Fayl paylaşımı üçün `FileProvider` əvəzinə 60-100 sətirlik `ContentProvider` kifayətdir.
- Biometrika üçün platform `BiometricPrompt` (API 28+) + `FingerprintManager` fallback (26-27) kifayətdir.
- Backup üçün `androidx.work` lazım deyil, `JobScheduler` var.
- Tema üçün Material Components lazım deyil, platform `Theme.Material` var.

**AndroidX yalnız o halda məna kəsb edir ki:**

- Komanda Material 3, dark/light dinamik tema, Compose və ya mürəkkəb naviqasiya tələb etsin.
- `build.sh` AAR emalı, manifest merge və R8 ilə tamamlansın.
- APK ölçüsü +3-6 MB qəbul edilsin.
- Bu, ayrıca 1-2 həftəlik texniki borc layihəsidir. Mövcud məhsul üçün ROI aşağıdır.

---

## Tövsiyələr

### 1. P0: ilk növbədə edilməli olanlar

1. **`versionCode` tək mənbəyə salınsın.** Runtime `PackageInfo` oxunuşu və ya `build.sh` tərəfindən `BuildInfo.java` generasiyası. `MainActivity.java:29` sabiti silinsin. `version.json` build/CI yoxlaması əlavə olunsun.
2. **Keystore repo-dan çıxarılsın.** `keystore/setka-release.jks` git tarixçəsindən silinsin, parol default-u ləğv edilsin, oflayn backup yaradılsın. Bu, ən kritik təhlükəsizlik işidir.
3. **Endirilən APK yoxlanılsın.** Paket adı, `versionCode`, imza SHA-256. `Updater.install`-dan əvvəl.
4. **AZ rəqəm formatı açıq şəkildə təyin olunsun.** `Locale.forLanguageTag("az")` + `DecimalFormatSymbols`. Girişdə həm `,` həm `.` qəbul edilsin, minlik ayırıcısı rədd edilsin. Bu, pul hesablamalarında səhv riskini azaldır.
5. **`build.sh` bütün DEX fayllarını zip etsin.** `classes.dex` yerinə `build/dex/*.dex`. Gələcəkdə kitabxana əlavə olunarsa, səssiz qırılmanın qarşısını alır.
6. **Backup qaydaları.** `android:fullBackupContent` (API 23-30) və `android:dataExtractionRules` (API 31+) əlavə olunsun. PIN/secret əlavə edilməzdən əvvəl bunlar hazır olmalıdır.
7. **AndroidX-siz qərar rəsmiləşdirilsin.** `README` və ya `docs/architecture.md`-də "platform-first, AAR yox" qaydası yazılsın. Gələcək töhfələr üçün meyar olsun.

### 2. P1: məhsul dəyəri verən platform-only dəst

1. **CSV + PDF ixracı və SAF.** `ACTION_CREATE_DOCUMENT`, UTF-8 BOM, `;` ayırıcı, AZ onluq vergül. PDF üçün `PdfDocument`, A4, margin, səhifələmə.
2. **Çap dəstəyi.** `PrintManager` ilə eyni PDF-i çap et.
3. **Fayl paylaşımı.** Kiçik öz `ContentProvider`-i ilə `content://` paylaşımı. `FileProvider` AAR-ı əlavə etmə.
4. **JSON bakap/restore.** `schema` versiyası, validasiya, "əvəz et/birləşdir", SAF ilə export/import.
5. **Hesablama tarixçəsi.** Əvvəlcə JSONL, sonra lazım olsa SQLite. `Calc` təmiz qalır, saxlanan model ayrıca sinif.
6. **PIN + KeyStore + biometrika.** PIN hash PBKDF2, AES-GCM KeyStore, API 26-27 fingerprint fallback. `KeyPermanentlyInvalidatedException` və lockout idarəsi.
7. **Bildiriş.** `NotificationChannel`, API 33+ icazə, yeniləmə action-u. İcazə verilməsə, daxili banner qalsın.
8. **Custom-scheme deep link.** `setka://calc?...`, `singleTop`, `onNewIntent`, ciddi parametr validasiyası.
9. **Cache və yer idarəsi.** `StatFs` yoxlaması, köhnə `update.apk` təmizliyi, endirmə xətasında fayl silinməsi.
10. **Kiçik ekran, böyük font, əlçatanlıq.** `smallestScreenWidthDp` yoxlaması, tək sütun fallback, `contentDescription`, 48dp toxunma sahəsi.
11. **Orientation/configChanges auditi.** `screenLayout|smallestScreenSize|density` əlavə et və ya state saxla.
12. **Lokal crash log.** `setDefaultUncaughtExceptionHandler`, növbəti açılışda "xəta hesabatını paylaş" təklifi.

### 3. P2: gələcək, yalnız tələb olunarsa

- Widget (`AppWidgetProvider`, `RemoteViews`), HTTPS App Links (GitHub Pages/öz domen), SQLite-ə keçid (tarixçə 5.000+), R8 kiçiltmə, v3/v4 imza və açar rotasiyası, targetSdk 35 + edge-to-edge, beta kanal, `.xlsx`, qrafiklər, QR (ZXing core), splash screen, per-app language.
- AndroidX/Compose/Material 3 keçidi yalnız `build.sh` tam modernləşdirildikdən sonra. Bu, məhsulun əsas funksiyaları üçün tələb deyil.

### 4. `build.sh` üçün təklif olunan dəyişikliklər (icra deyil, plan)

```bash
# 1) Təmiz Java jar dəstəyi
mkdir -p "$ROOT/libs"
LIB_CP="$(find "$ROOT/libs" -name '*.jar' -printf '%p:' 2>/dev/null)"
javac ... -cp "$PLATFORM:$LIB_CP" ...
find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
find "$ROOT/libs" -name '*.jar' >> "$BUILD/classes.txt"   # d8 girişi
# 2) Bütün DEX faylları
(cd "$BUILD/dex" && zip -q -j "$BUILD/unsigned.apk" ./*.dex)
# 3) Versiya generasiyası (alternativ)
# BuildInfo.java yarat: public final class BuildInfo { public static final int CODE=...; }
# 4) R8 (opsional)
# "$BT"/lib/r8.jar ilə shrink, sonra zipalign/apksigner
```

Bu dəyişikliklər `src/`-ə toxunmadan, yalnız build zəncirini genişləndirir. AAR dəstəyi bura daxil deyil.

### 5. Test matrisi (platform dəyişiklikləri üçün)

| Ssenari | API 26 | API 28 | API 29 | API 31 | API 33 | API 34 |
|---|---|---|---|---|---|---|
| PIN/biometrika | fingerprint fallback | BiometricPrompt | BiometricManager | lockout | lockout | lockout |
| SAF export/import | + | + | + | + | + | + |
| Bildiriş | kanal | kanal | kanal | kanal | icazə | icazə |
| Deep link | + | + | + | + | + | + |
| Widget | + | + | + | pinning | + | + |
| Backup qaydaları | fullBackupContent | + | + | dataExtractionRules | + | + |
| Edge-to-edge | yox | yox | yox | yox | yox | target 34-də məcburi deyil |

Əlavə: 320dp ekran, 200% font, RTL cihaz (AZ LTR olduğu üçün yalnız yoxlama), qatlanan cihaz, multi-window, az qalan disk sahəsi, şəbəkəsiz yeniləmə yoxlaması, yarımçıq endirmə.

---

## Risklər

| # | Risk | Ehtimal | Təsir | Azaltma |
|---|---|---|---|---|
| R1 | Keystore ictimai repoda olduğu üçün kimsə eyni açarla zərərli yeniləmə imzalayar | Orta | Kritik | JKS-ı repo-dan çıxar, parolu dəyiş, oflayn backup, APK imza pin yoxlaması, release-ləri ikiaddımlı təsdiqlə |
| R2 | `versionCode` 4 yerdə fərqlənər, yeniləmə tapılmaz | Yüksək | Yüksək | Tək mənbə, build/CI uyğunluq yoxlaması, `version.json` testi |
| R3 | AndroidX/AAR əlavə olunar, `build.sh` sınar | Orta | Yüksək | "Platform-first, AAR yox" qaydası, ayrıca mini-Gradle layihəsi olmadan AAR qadağası |
| R4 | DEX 64K keçər, `classes2.dex` APK-ya düşməz | Aşağı (indi) / Orta (kitabxana ilə) | Kritik | `build/dex/*.dex` zip, build yoxlaması, R8 |
| R5 | AZ rəqəm formatı cihaz dilindən asılı olar, qiymət səhv görünər | Yüksək | Yüksək | Açıq `Locale("az")`, `DecimalFormatSymbols`, vahid testləri |
| R6 | PIN/biometrika lockout, istifadəçi tətbiqə girə bilməz | Orta | Yüksək | PIN fallback, "PIN-i unutdum" axını (data silmə xəbərdarlığı ilə), lockout müddəti |
| R7 | `KeyPermanentlyInvalidatedException` biometrika dəyişəndə baş verər | Yüksək | Orta | Try/catch, PIN ilə yenidən qurma, istifadəçiyə aydın mesaj |
| R8 | Keystore-a bağlı şifrəli bakap başqa cihazda açılmaz | Orta | Yüksək | Portativ bakap üçün parol əsaslı AES-GCM, Keystore bakapını export etmə |
| R9 | `allowBackup=true` secret-ları buluda/adb-yə sızdırar | Orta | Yüksək | `dataExtractionRules`/`fullBackupContent`, secret-ları backup-dan çıxar, `allowBackup=false` opsiyası |
| R10 | SAF URI icazəsi itər, export/import yarımçıq qalar | Orta | Orta | `takePersistableUriPermission` (open üçün), xəta mesajı, yenidən seçim |
| R11 | API 33+ bildiriş icazəsi verilməz, yeniləmə səssiz qalar | Yüksək | Orta | Daxili banner, "Yeniləməni yoxla" düyməsi, icazə izahı |
| R12 | Dəqiq alarm icazəsi verilməz, xatırlatma gecikər | Orta | Aşağı | `canScheduleExactAlarms()` yoxlaması, inexact fallback |
| R13 | Widget məlumatı köhnələr, istifadəçi yanlış rəqəm görər | Orta | Orta | Son yenilənmə vaxtını göstər, prefs dəyişikliyində manual update, "yenilə" düyməsi |
| R14 | HTTPS App Links `assetlinks.json` olmadığı üçün işləməz | Yüksək | Aşağı | Custom scheme istifadə et, App Links-i P2 saxla |
| R15 | Deep link parametrləri zərərli/yanlış olar | Orta | Orta | Ciddi parse, aralıq yoxlaması, avtomatik əməliyyat yoxdur |
| R16 | `targetSdk 35` keçidində edge-to-edge UI-ı örtsə | Orta | Orta | İnsets işi, target 35-i ayrı buraxılışda et |
| R17 | R8 refleksiya ilə işləyən kodu silsə | Aşağı | Orta | `-keep` qaydaları, `org.json`/serializasiya yoxlaması, smoke test |
| R18 | CSV-də `;`/`,` seçimi Excel-də səhv sütunlara səbəb olsa | Orta | Orta | UTF-8 BOM + `;` + sənədləşmə, alternativ `,` seçimi |
| R19 | PDF-də AZ hərfləri çap olunmasa | Aşağı | Orta | Sistem fontu ilə smoke test, `StaticLayout`, fallback font |
| R20 | `PackageInstaller` axını Android 14-də dəyişsə | Aşağı | Yüksək | Hər buraxılışda real cihazda quraşdırma testi, xəta mesajı |

### Qəbul edilən risklər

- **Sıfır AndroidX:** UI komponentləri əl ilə yazılır, bəzi müasir görünüş effektləri (Material 3, dinamik rəng, hazır animasiyalar) olmayacaq. Bu, məhsulun sadəliyi və kiçik APK üçün qəbul edilir.
- **Tək dil AZ:** EN/RU tələbi gələnə qədər resurs strukturu sadə qalır. Gələcəkdə `values-en`, `values-ru` və `localeConfig` əlavə etmək asandır.
- **Bulud sinxronizasiyası yoxdur:** offline-first məhsul fəlsəfəsinə uyğundur. Backup/restore istifadəçi faylı ilə həll olunur.
- **Widget və App Links P2:** əsas dəyər hesablama və ixracdadır, bu iki funksiya olmadan da məhsul tamdır.

---

## Yekun qərar

Bu texnologiya ilə modernləşdirmənin **platform-only 90%-i mümkündür**. Ən yüksək ROI verən işlər bunlardır:

1. Versiya və keystore axınını düzəltmək (P0).
2. CSV/PDF/SAF ixracını əlavə etmək (P1).
3. PIN + KeyStore + biometrika ilə məlumatı qorumaq (P1).
4. JSON bakap/restore və tarixçə əlavə etmək (P1).
5. AZ rəqəm formatını bütün cihazlarda sabitləşdirmək (P0).

AndroidX, Room, WorkManager, Material 3 və bulud sinxronizasiyası bu məhsul üçün **tələb deyil**. Onlar yalnız `build.sh` ayrıca modernləşdirildikdə və məhsul tələbi yarandıqda gündəmə gəlməlidir.
