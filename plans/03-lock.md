# 03 — Kilid / Giriş (PIN + barmaq izi) planı

Repo: `/root/hesab` · paket `com.hzsetka.setka` · saf Java, AndroidX yox,
Gradle yox (`build.sh`), minSdk 26, targetSdk 34, `--release 8`, d8.
Bu sənəd yalnız OXU nəticəsində hazırlanmış PLANDIR; `src/` dəyişdirilməyib,
heç nə qurulmayıb və build edilməyib.

Mövcud vəziyyət (oxundu): `MainActivity` tək `Activity`-dir (731 sətir),
3 sekme (`buildTabs`), ayarlar sekmesi `buildSettings()` içində qurulur;
`Prefs` `SharedPreferences("setka")` üzərində `float`/`bool`/`prefs_version`
saxlayır və versiya dəyişəndə `resetValues()` **hər şeyi silir**; `Ui` əl ilə
qurulan dark UI köməkçiləridir; `Updater` fon `Thread` + `runOnUiThread` üslubunda;
manifest-də `allowBackup="true"`, `MainActivity` `exported="true"` (LAUNCHER).

---

## 1. Özet

Hədəf: tətbiq açılanda və ya seçilmiş fasilədən sonra geri qayıdanda
**PIN (4–8 rəqəm)** və ya **barmaq izi** ilə giriş tələb etmək. Bütün məntiq
AndroidX olmadan, platform API-ları ilə qurulur; yeni asılılıq, yeni `.jar`,
yeni `d8` bayrağı lazım deyil.

Əsas qərarlar:

1. **Ayrı `LockActivity`** (yeni launcher) + `MainActivity` daxili (`exported=false`).
   Toxunulmaz "kilid qatı" və təmiz `onStart`/`onStop` nəzarəti verir.
2. **PIN heşi**: `PBKDF2WithHmacSHA256`, 16 bayt təsadüfi salt, ~210 000 iterasiya
   (ilk qurulumda cihazda kalibrlənir, 150k–400k aralığında saxlanır), nəticə
   **AndroidKeyStore-da saxlanan, ixrac olunmayan HMAC açarı ilə sarılır**.
   Səbəb: 4 rəqəmli PIN-in sadə heşi oflayn olaraq 10 000 cəhddə açılır.
3. **Cəhd limiti**: qalıcı sayğac + artan gözləmə (5/7/10/15 cəhd), divar saatı
   geri qaytarılsa da kilidi açmayan qoruma; səssiz məlumat silmə YOXDUR.
4. **Barmaq izi**: API 28+ üçün platform `BiometricPrompt` (`CryptoObject` ilə,
   `KeyStore` açarı istifadəçi autentifikasiyasına bağlı), API 26/27 üçün
   `FingerprintManager` + öz kilid ekranımız. Hər iki halda PIN fallback-dir.
5. **Auto-lock**: `onStop` zaman damğası + `autoLockMs` (default 30 san),
   `ACTION_SCREEN_OFF` dərhal kilidləyir, proses ölümü = kilidli başlanğıc.
6. `FLAG_SECURE`, `allowBackup="false"`, tapjacking qoruması, PIN üçün öz
   rəqəm klaviaturası (IME yox).

Qoruma modeli dürüst şəkildə: bu, **fiziki ələ keçirmə / "telefonu ver, bir
baxım" ssenarisi**nə qarşı qoruyur. Root və ya Frida olan cihazda lokal
autentifikasiya prinsipial olaraq yan keçilə bilər (bax: Riskler R1).
Tətbiqdə saxlanan dəyər yalnız qiymət/metraj rəqəmləridir, ona görə də
müdafiə səviyyəsi "bank tətbiqi" deyil, "məxfilik + təsadüfi baxış"dır.

P0/P1/P2 icmalı bölmə 5-dədir.

---

## 2. Platforma imkanları

### 2.1 Üç variantın müqayisəsi

| | androidx.biometric | platform `BiometricPrompt` | `FingerprintManager` |
|---|---|---|---|
| API | 23+ (androidx) | **28+** | 23+ (28-də deprecated) |
| Asılılıq | AndroidX + Fragment + lifecycle (bir neçə yüz KB, `d8`/`--lib` dəyişikliyi) | yox | yox |
| UI | vahid, bizim temaya uyğunlaşdırıla bilən | sistem dialoqu (28–29-da az fərdiləşdirmə) | UI yoxdur, özümüz qururuq |
| `CryptoObject` | var | var | var |
| Cihaz kilidi (PIN/naxış) fallback | `DEVICE_CREDENTIAL` | yalnız API 29 `setDeviceCredentialAllowed`; API 30+ `setAllowedAuthenticators` | yox |
| `BIOMETRIC_STRONG/WEAK` anlayışı | var (1.1.0+) | API 30+ | yox |
| OEM səhvlərinin düzəldilməsi | var | yox | yox |
| Bizim layihəyə uyğunluq | ✗ (AndroidX qadağandır) | ✓ (28+) | ✓ (26/27 fallback) |

**Nəticə:** AndroidX olmadan tam mümkündür, sadəcə API 26/27 üçün ayrı yol
lazımdır və UI vahidliyi platformanın sistem dialoqu ilə məhdudlaşır.

### 2.2 API səviyyələri (dəqiq)

- `android.hardware.fingerprint.FingerprintManager` — API 23; `authenticate(
  CryptoObject, CancellationSignal, int flags, AuthenticationCallback, Handler)`;
  `isHardwareDetected()`, `hasEnrolledFingerprints()`. API 28-də deprecated,
  amma 26/27-də yeganə seçimdir. `USE_FINGERPRINT` **normal** icazədir
  (runtime sorğu lazım deyil).
- `android.hardware.biometrics.BiometricPrompt` — API 28. `Builder(Context)`,
  `setTitle/setSubtitle/setDescription`, `setNegativeButton` (API 28-də
  **məcburidir**, yoxsa `IllegalArgumentException`),
  `setConfirmationRequired(false)`, `authenticate(CryptoObject, CancellationSignal,
  Executor, AuthenticationCallback)`. `setDeviceCredentialAllowed` API 29,
  `setAllowedAuthenticators` API 30. `USE_BIOMETRIC` normal icazə.
- `android.hardware.biometrics.BiometricManager` — API 29 (`canAuthenticate()`),
  `canAuthenticate(int)` və `BIOMETRIC_STRONG` API 30. API 28 üçün
  `BiometricManager` yoxdur → `FingerprintManager` ilə yoxlama.
- `KeyGenParameterSpec` — API 23; `setInvalidatedByBiometricEnrollment` API 24;
  `setUnlockedDeviceRequired` API 28; `setIsStrongBoxBacked` API 28;
  `setUserAuthenticationParameters` API 30. API 26–29 üçün
  `setUserAuthenticationRequired(true)` + `setUserAuthenticationValidityDurationSeconds(-1)`
  (hər istifadə üçün autentifikasiya; `CryptoObject` məcburidir).
- `KeyguardManager.createConfirmDeviceCredentialIntent` — API 21, API 29-da
  deprecated, amma hələ işləyir (cihaz kilidi ilə bərpa üçün P2 variantı).
- `PBKDF2WithHmacSHA256` — `SecretKeyFactory` ilə **API 26+**-da mövcuddur
  (minSdk 26 buna tam uyğundur). `PBKDF2WithHmacSHA1` həmişə var.
- **Argon2 / scrypt platformada YOXDUR.** Platformdakı BouncyCastle (Conscrypt)
  Argon2 təqdim etmir; ayrı BC jar əlavə etmək `d8` axınına yeni jar, ~2–4 MB
  dex və attestasiya riski gətirir. 4–8 rəqəmli PIN üçün qazanc kiçikdir →
  **Argon2 istifadə edilmir** (qərar sənədləşdirilir).
- `androidx.security:security-crypto` (`EncryptedSharedPreferences`) — AndroidX
  və Tink tələb edir → istifadə edilmir.

### 2.3 API 26/27 fallback-in konkret forması

`FingerprintManager` sistem dialoqu göstərmir, ona görə:
- `LockActivity` ekranında barmaq izi ikonu + "Barmağınızı toxundurun" mətni;
- `authenticate(gateCrypto, signal, 0, cb, new Handler(Looper.getMainLooper()))`;
- `onAuthenticationError` → PIN-ə keçid; `onAuthenticationHelp` → mətn yenilə;
  `onAuthenticationFailed` → titrəmə + "Oxunmadı, yenidən cəhd edin";
- `FINGERPRINT_ERROR_LOCKOUT` (7) → barmaq izini bu sessiya üçün söndür, PIN göstər;
- `FINGERPRINT_ERROR_LOCKOUT_PERMANENT` (9) → cihaz kilidi açılana qədər söndür
  (`KeyguardManager.isKeyguardLocked()` yoxlanır);
- digər kodlar: `ERROR_HW_UNAVAILABLE` (1), `ERROR_UNABLE_TO_PROCESS` (2),
  `ERROR_TIMEOUT` (3), `ERROR_NO_SPACE` (4), `ERROR_CANCELED` (5),
  `ERROR_VENDOR` (8), `ERROR_HW_NOT_PRESENT` (12), `ERROR_NO_FINGERPRINTS` (11).
- Eyni `CryptoObject` (Keystore "gate" açarı) 28+ yolunda da istifadə olunur,
  yəni iki yol arasında yalnız prompt qatı fərqlənir.

### 2.4 Nə üçün `CryptoObject` (sadəcə "barmaq oxundu" kifayət deyil)

`CryptoObject` olmadan barmaq izi yalnız UI qapısıdır; root/Frida ilə
`onAuthenticationSucceeded` çağırmaq kifayətdir. `CryptoObject` ilə uğur
**Keystore-un açarı buraxması** deməkdir: açar `setUserAuthenticationRequired(true)`
və `-1` müddətlə yaradılıb, yəni hər əməliyyat üçün canlı autentifikasiya tələb
edir. Uğur callback-ində `Cipher.doFinal()` çağırılır; `UserNotAuthenticatedException`
o deməkdir ki, autentifikasiya həqiqətən olmayıb.

Açar spesifikasiyası (təxmini kod):

```java
new KeyGenParameterSpec.Builder("setka_gate",
        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
    .setKeySize(256)
    .setUserAuthenticationRequired(true)
    .setUserAuthenticationValidityDurationSeconds(-1)   // 26–29
    // API 30+: .setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG)
    .setInvalidatedByBiometricEnrollment(true)          // 24+
    // API 28+: .setUnlockedDeviceRequired(true)
    .build();
```

`KeyPermanentlyInvalidatedException` (yeni barmaq izi əlavə edilib / kilid
sıfırlanıb) → barmaq izi söndürülür, istifadəçi PIN ilə girir, sonra açar
yenidən yaradılır. Bu, təhlükəsizlik xüsusiyyətidir (attacker öz barmağını
əlavə edib giriş əldə edə bilməz), amma UX-də "barmaq izi birdən işləmir"
kimi görünür → mesaj mütləqdir.

### 2.5 PIN heşi: parametrlər və saxlama

`LockStore` (ayrı fayl `SharedPreferences("setka_lock")`, `MODE_PRIVATE`):

| açar | tip | məna |
|---|---|---|
| `schema` | int | 1 |
| `pin_algo` | String | `PBKDF2WithHmacSHA256` (fallback `...SHA1`) |
| `pin_iter` | int | 210000 (kalibrlənmiş) |
| `pin_salt` | String (Base64) | 16 bayt `SecureRandom` |
| `pin_verifier` | String (Base64) | HMAC-SHA256(keystoreKey, PBKDF2(pin,salt,iter)) 32 bayt |
| `pin_len` | int | 4–8 (nöqtələrin sayı üçün) |
| `fails` | int | ardıcıl uğursuz cəhd |
| `fails_total` | int | ümumi (statistika) |
| `lock_until_wall` | long | epox ms |
| `lock_until_elapsed` | long | `elapsedRealtime()` |
| `lock_boot_elapsed` | long | kilid qoyulan andakı `elapsedRealtime()` |
| `biometric_on` | boolean | istifadəçi seçimi |
| `auto_lock_ms` | long | 0/15000/30000/60000/300000/-1 (heç vaxt) |
| `rec_salt`, `rec_verifier` | String | bərpa kodu (P1) |
| `rec_used` | boolean | bərpa kodu bir dəfəlikdir |

Qaydalar:
- `pin_verifier` yazılarkən **heç vaxt** PIN özü, onun MD5/SHA1-i, yaxud
  şifrələnmiş açıq mətni saxlanmır.
- Müqayisə `MessageDigest.isEqual(...)` ilə (sabit vaxt).
- PIN `char[]`-də tutulur və istifadədən sonra `Arrays.fill(pin, '\0')`.
- Heş hesablanması **UI thread-də deyil** (`new Thread`, mövcud `Updater`
  üslubu); nəticə `runOnUiThread`.
- `pin_iter` heş ilə birlikdə saxlanılır → gələcəkdə artırmaq köhnə PIN-ləri
  pozmur (uğurlu girişdən sonra yeni iterasiya ilə yenidən heşlənir).
- Alqoritm mövcud deyilsə (`NoSuchAlgorithmException`) `SHA1` variantına
  düş və `pin_algo`-ya yaz (API 26-da SHA256 olmalıdır; fallback müdafiədir).
- **`Prefs.resetValues()` bu fayla toxunmur.** Bu, kritikdir: hazırda hər
  versiya artımında `prefs` təmizlənir; kilid məlumatı ayrı faylda olduğu
  üçün istifadəçi yeniləmədən sonra PIN-ni itirmir.

Bərpa kodu (P1): 12 simvol Crockford-Base32 (60 bit), ekranda **bir dəfə**
göstərilir, istifadəçi yazmalıdır; saxlanan dəyər eyni PBKDF2+HMAC sxemi ilə
heşlənir; istifadə edildikdən sonra `rec_used=true` və yeni kod təklif olunur.

### 2.6 Cəhd limiti (dəqiq qayda)

Hesablama `AttemptLimiter` (saf Java, saat inyeksiyası ilə test edilə bilər):

| ardıcıl uğursuz cəhd | gözləmə |
|---|---|
| 1–4 | 0 |
| 5 | 30 san |
| 6 | 1 dəq |
| 7 | 5 dəq |
| 8–9 | 15 dəq |
| 10–14 | 30 dəq |
| 15+ | 60 dəq (hər cəhddə artır, maks 24 saat) |

- Gözləmə zamanı PIN sahəsi və klaviatura **deaktiv**, geri sayım göstərilir.
- Barmaq izi cəhdləri bu sayğaca **düşmür** (sistem öz limitini qoyur), amma
  `BIOMETRIC_ERROR_LOCKOUT` alındıqda barmaq izi sessiya üçün söndürülür.
- Saat manipulyasiyası: kilid `lock_until_wall` + `lock_until_elapsed` cütü ilə
  saxlanır. `elapsedRealtime() < lock_boot_elapsed` → cihaz reboot olub;
  bu halda divar saatı istifadə olunur, lakin `now < lock_until_wall - 60s`
  (saat geri çəkilib) → kilid **tam müddət** yenidən qoyulur.
- Uğurlu giriş `fails`-i sıfırlayır, `fails_total` qalır.
- 20 uğursuz cəhddən sonra **səssiz silmə yoxdur**: "PIN-i unutmusunuz?"
  ekranı açılır, orada "Tətbiq məlumatlarını sıfırla" (qiymətlər də silinir)
  ayrıca təsdiq tələb edir (iki addım: "Sil" yazmaq və ya 3 san basıb saxlama).
  Səbəb: tətbiqin yeganə dəyəri istifadəçinin saxladığı qiymətlərdir; avtomatik
  silmə istifadəçiyə zərər verərdi.

### 2.7 Auto-lock modeli

`LockManager` (statik, prosesdə):

```
static volatile boolean unlocked;      // proses ölümündə false olur
static long lastBackgroundAt;          // onStop-da
static boolean inExternalFlow;         // P1 grace
```

- `MainActivity.onStart()`: `unlocked` deyilsə və ya
  `autoLockMs >= 0 && now - lastBackgroundAt > autoLockMs` → `LockActivity`
  `startActivityForResult` ilə açılır, kök view `INVISIBLE`.
- `MainActivity.onStop()`: `lastBackgroundAt = SystemClock.elapsedRealtime()`;
  `isChangingConfigurations()` halında toxunma (fırlatma kilid açmasın).
- `LockActivity` `ACTION_SCREEN_OFF` yayımını dinamik qəbul edir və dərhal
  kilidləyir; `ACTION_USER_PRESENT` gələndə PIN/barmaq ekranı hazırdır.
- `autoLockMs = -1` ("heç vaxt") yalnız ekran sönəndə kilidləyir; ayarda
  "tövsiyə olunmur" işarəsi var.
- Xarici axınlar (naməlum mənbə ayarları, quraşdırıcı, GitHub linki) P0-da
  sadəcə kilidləyir (təhlükəsiz default). P1-də `inExternalFlow` bayrağı ilə
  **bir dəfəlik, maks 5 dəqiqə** güzəşt: `onStop` zamanı bayraq varsa
  `lastBackgroundAt` yenilənmir, bayraq `onResume`-da sıfırlanır. Bu, yeniləmə
  axınını (`pendingUpdate`, `canInstallPackages()`) pozmur, çünki
  `MainActivity` bitmir, sadəcə üstünə `LockActivity` gəlir.
- Kilidləmə `unlocked=false` + `LockActivity` göstərməkdir; **data silmək,
  activity-ni finish etmək lazım deyil** → istifadəçinin daxil etdiyi rəqəmlər
  itmir (amma ekran `FLAG_SECURE` ilə gizlədilir).

### 2.8 Ekran görüntüsü və recents

- `LockActivity` pəncərəsinə `FLAG_SECURE` → screenshot, ekran yazısı və
  recents thumbnail-ı bloklanır.
- `MainActivity`-yə də `FLAG_SECURE` (default; ayarda söndürülə bilər, P2).
  Qeyd: bəzi OEM-lər recents-də boş kadr göstərir, bəziləri son kadrı göstərir;
  API 33+ üçün əlavə `setRecentsScreenshotEnabled(false)`.
- `FLAG_SECURE` casting/ekran paylaşımını da bloklayır → ayarda izah lazımdır.

### 2.9 Manifest və icazələr

```xml
<uses-permission android:name="android.permission.USE_BIOMETRIC" />   <!-- 28+ -->
<uses-permission android:name="android.permission.USE_FINGERPRINT" /> <!-- 26/27 -->
<uses-feature android:name="android.hardware.fingerprint"
              android:required="false" />
```

- Hər ikisi `normal` protection level-dir → runtime sorğu yoxdur, `d8`/aapt
  dəyişikliyi yoxdur. `USE_FINGERPRINT` 28+-da deprecated-dır, amma zərərsizdir
  və 26/27 üçün lazımdır.
- `android:allowBackup="false"` (P0). Hazırda `true`-dur: `adb backup` / bulud
  bərpası `setka_lock` faylını (salt + verifier) başqa cihaza köçürür və
  oflayn brute force üçün material verir. `allowBackup=false` həm də köhnə
  `prefs`-in "qəribə" bərpasının qarşısını alır.
- `android:dataExtractionRules` (API 31+) yalnız `allowBackup=true` saxlanılarsa
  lazımdır; P0-da `false` seçildiyi üçün əlavə XML tələb olunmur. (P2-də
  "istifadəçi qiymətlərini köçürmək" istənilsə, o zaman `dataExtractionRules`
  ilə yalnız `setka` faylı, `setka_lock` **xaric** buraxılır.)
- `LockActivity` `exported="true"` + MAIN/LAUNCHER; `MainActivity`
  `exported="false"` (intent-filter silinir). Başqa tətbiq `MainActivity`-ni
  birbaşa aça bilməz.
- `LockActivity`: `launchMode="singleTop"`, `excludeFromRecents="true"`,
  `configChanges="orientation|screenSize|keyboardHidden|uiMode|smallestScreenSize|screenLayout"`,
  `windowSoftInputMode="stateAlwaysHidden"` (öz klaviaturamız var).

### 2.10 KeyStore istifadəsinin iki açarı

| açar | məqsəd | user auth | invalidation |
|---|---|---|---|
| `setka_gate` | barmaq izi sübutu (`CryptoObject`) | `required`, `-1` (hər istifadə) | barmaq izi dəyişəndə ləğv |
| `setka_pin_hmac` | PIN verifier-in sarılması | `required=false` | yox |

`setka_pin_hmac`: `HmacSHA256`, ixrac olunmur. PIN yoxlaması =
`HMAC(key, PBKDF2(pin, salt, iter))` → saxlanan `pin_verifier` ilə sabit vaxt
müqayisəsi. Açar itibsə (factory reset, bəzi OEM-lərdə kilid sıfırlama)
verifier oxunmur → istifadəçiyə "təhlükəsizlik açarı itdi, PIN-i yenidən təyin
et" axını, lakin bu, məlumat sıfırlaması tələb edir; bu **qəbul edilmiş
kompromisdir** və UI-də aydın yazılmalıdır. Alternativ (P2): sarğısız rejim
(`pin_hmac=0`) — köhnə cihazlarda uyğunluq üçün, təhlükəsizliyi aşağıdır.

---

## 3. Axın (UX)

### 3.1 İlk açılış (PIN təyini)

1. `LockActivity.onCreate` → `LockStore.schema == 0` → **Qurulum** rejimi.
2. Ekran: başlıq "Tətbiqi qoruyun", alt mətn "4–8 rəqəmli PIN seçin",
   `pin_len` sayda nöqtə göstəricisi (default 4; 5–8 rəqəm yazıldıqca artır),
   öz rəqəm klaviaturası, "Davam" düyməsi (4 rəqəmdən sonra aktiv).
3. Zəif PIN yoxlaması (`PinPolicy`): bütün rəqəmlər eyni (`0000`), ardıcıl
   (`1234`, `4321`), təkrarlanan (`1212`), `2580` kimi sütun → **xəbərdarlıq**
   ("Bu PIN asan təxmin olunur. Yenə də istifadə edilsin?") — bloklamır, çünki
   istifadəçi azaddır; amma "Bəli/Yox" dialoqu.
4. Təkrar daxil etmə → uyğun deyilsə "PIN-lər uyğun deyil", əvvələ qayıt.
5. `LockManager.setPin(char[])`: salt, iter kalibrləmə, PBKDF2, HMAC, yazma.
   Sonra **bərpa kodu** (P1): "Bu kodu kağıza yazın" + kopyalama düyməsi
   (kopyalama `ClipboardManager` ilə, `EXTRA_IS_SENSITIVE` API 33+).
   "Yazdım" təsdiqi olmadan davam yoxdur.
6. Barmaq izi təklifi (yalnız `BiometricGate.available()` isə):
   "Barmaq izi ilə sürətli giriş?" → `[Aktiv et]` `[Sonra]`.
   - `[Aktiv et]` → `gate` açarını yarat, `biometric_on=true`, dərhal bir
     sınaq promptu ("Barmağınızı yoxlayaq") göstər.
   - Cihazda barmaq izi yoxdur → təklif göstərilmir; ayarlarda "Barmaq izi
     əlavə edin" linki (`Settings.ACTION_BIOMETRIC_ENROLL` API 30+,
     `ACTION_SECURITY_SETTINGS` 26–29).
7. `LockManager.unlocked = true` → `setResult(RESULT_OK)` → `MainActivity` açılır.
8. Heç bir halda PIN ekranda açıq göstərilmir; son rəqəm də ulduzlanır.
   Öz klaviaturası IME-yə heç nə ötürmür → PIN klaviatura tarixçəsinə, təxmin
   lüğətinə və ya autofill xidmətinə düşmür.

### 3.2 Kilid ekranı (açılış / geri qayıdış)

1. Başlıq: "Setka Hesabı" + "Kilid açıqdır" mətni.
2. Barmaq izi aktivdirsə: ikon + "Barmağınızı toxundurun" və **avtomatik bir
   prompt** (`onWindowFocusChanged` sonrası, `onCreate`-də deyil).
3. Altda "PIN ilə daxil ol" düyməsi → nöqtələr + klaviatura.
4. Uğursuz PIN: nöqtələr titrəyir, "Yanlış PIN. Qalan cəhd: N".
   N=0 → geri sayım ("5 dəqiqə sonra yenidən cəhd edin"), klaviatura bağlı.
5. `[PIN-i unutdum]` → bərpa kodu ekranı (P1) / "Məlumatları sıfırla" (P0).
6. Uğur → `LockManager.unlocked = true`, `finish()`, `MainActivity` davam edir.

### 3.3 Ayarlar sekmesi — yeni "Təhlükəsizlik" kartı

`buildSettings()` içində `updCard`-dan əvvəl/sonra:

| element | davranış |
|---|---|
| "PIN dəyiş" | cari PIN → yeni PIN → təkrar (uğursuz cari PIN sayğacı artırır) |
| "Barmaq izi ilə giriş" `Switch` | mövcud deyilsə disabled + izah; aktivləşdirmə `gate` açarı yaradır |
| "Kilid vaxtı" | `AlertDialog` siyahısı: Dərhal / 15 san / 30 san / 1 dəq / 5 dəq / Heç vaxt |
| "İndi kilidlə" | `LockManager.lockNow(this)` → `LockActivity` |
| "Ekran görüntüsünü blokla" (P2) | `FLAG_SECURE` on/off, default on |
| "Bərpa kodu" (P1) | kodun mövcudluğu, "yenisini yarat" |

Bütün mətnlər `strings.xml`-ə (az) əlavə olunur; kodda hardcode yox.

### 3.4 "PIN-i unutdum" davranışı (rəsmi qərar)

- **P0:** bərpa yoxdur → "PIN-i unutmusunuzsa, tətbiq məlumatlarını sıfırlamaq
  lazımdır. Qiymətlər və ayarlar silinəcək." → iki addımlı təsdiq →
  `LockStore.wipe()` + `Prefs.resetValues()` + `LockManager.unlocked = false` → qurulum
  ekranı. Səssiz silmə yoxdur.
- **P1:** bərpa kodu ilə PIN yenidən təyin edilir (60 bit, bir dəfəlik);
  məlumatlar qalır.
- **P2:** cihaz kilidi ilə bərpa (`createConfirmDeviceCredentialIntent`) —
  yalnız cihazda ekran kilidi varsa; deprecated olduğu üçün aşağı prioritet.

### 3.5 Yeniləmə axını ilə qarşılıqlı əlaqə

- APK yeniləməsi imza dəyişmədiyi üçün `setka_lock` qalır → PIN və barmaq izi
  yeniləmədən sonra işləyir.
- `pendingUpdate` / `canInstallPackages()` axını `onResume`-da işləyir;
  `LockActivity` üstdə olanda `MainActivity.onResume` çağırılmır → quraşdırma
  kilid açılmadan başlamır (düzgün davranış).
- Versiya artımı `Prefs.resetValues()` çağırır, amma `setka_lock` ayrı fayldadır
  → PIN itmir. Bu, `LockStore` üçün ayrıca qorunmalı invariantdır (test).

---

## 4. Tətbiq addımları (fayl / API)

Aşağıdakı sıra ilə getmək tövsiyə olunur; hər addım öz-özünə build olunan
vəziyyətdə saxlanılır (`./build.sh` hər addımdan sonra işləməlidir).

### Addım 0 — hazırlıq (0.5 gün)

- `version.properties`: `VERSION_CODE=12`, `VERSION_NAME=2.1`.
- `MainActivity.VERSION_CODE` sabitini də 12 et (manifest ilə eyni saxla).
- `strings.xml`-ə kilid mətnlərinin karkası (~40 sətir).
- Heç bir yeni asılılıq, `build.sh` dəyişmir. `test.sh`-ə yeni test sinifləri
  əlavə olunacaq (yalnız `javac`, Android lazım deyil).

### Addım 1 — saf məntiq (P0, test-first)

**Yeni `src/com/hzsetka/setka/PinPolicy.java`** (Android importu YOXDUR):

```java
final class PinPolicy {
    static final int MIN = 4, MAX = 8;
    static boolean validLength(int n)
    static String weakness(char[] pin)   // null = yaxşı; "hamısı eyni" / "ardıcıl" ...
    static byte[] pbkdf2(char[] pin, byte[] salt, int iter, String algo, int outLen)
    static byte[] hmac(byte[] key, byte[] data)          // pure Java, javax.crypto
    static boolean equal(byte[] a, byte[] b)             // MessageDigest.isEqual
    static String b64(byte[] b) / static byte[] unb64(String s)
    static byte[] randomBytes(int n)                     // SecureRandom
    static int calibrateIterations(long targetMs)        // 150k..400k, ≥100k
}
```

**Yeni `src/com/hzsetka/setka/AttemptLimiter.java`** (saf Java, saat inyeksiyası):

```java
final class AttemptLimiter {
    static long delayMs(int fails)                       // cədvəl 2.6
    static final class State { int fails; long untilWall; long untilElapsed; long bootElapsed; }
    static boolean locked(State s, long nowWall, long nowElapsed)
    static State onFailure(State s, long nowWall, long nowElapsed)
    static State onSuccess()
    static long remainingMs(State s, long nowWall, long nowElapsed)
}
```

**Yeni `test/com/hzsetka/setka/LockPolicyTest.java`**:
- `PinPolicy.validLength(3/4/8/9)`.
- Zəiflik: `0000`, `1111`, `1234`, `9876`, `1212`, `2580`, `1357`.
- PBKDF2-HMAC-SHA256 vektoru: `PBKDF2("password","salt",1,32)` =
  `120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b`.
- `AttemptLimiter`: 4 cəhd → 0; 5 → 30000; 15 → ≥ 3600000; uğur sıfırlayır;
  saat geri qaytarılması kilidi açmır (reboot simulyasiyası:
  `untilElapsed=100000`, `nowElapsed=50` → hələ kilidli).
- `test.sh`: `javac PinPolicy.java AttemptLimiter.java LockPolicyTest.java` +
  `java ... LockPolicyTest`.

Qəbul: `./test.sh` "All tests passed"; `./build.sh` dəyişməz işləyir.

### Addım 2 — `LockStore` (P0)

**Yeni `src/com/hzsetka/setka/LockStore.java`** — yalnız `SharedPreferences`
(`"setka_lock"`), `org.json` yox, sadə tiplər; `Prefs`-dən tam ayrı.

```java
static boolean isConfigured(Context)
static void setPin(Context, char[] pin)              // internal: PBKDF2+HMAC
static boolean verifyPin(Context, char[] pin, String[] errOut)
static void changePin(Context, char[] oldPin, char[] newPin)
static void wipe(Context)
static AttemptLimiter.State state(Context)
static void saveState(Context, State)
static boolean biometricOn(Context) / setBiometricOn
static long autoLockMs(Context) / setAutoLockMs
static int pinLength(Context)
```

Detallar:
- `setPin`: `SecureRandom` salt 16B → `calibrateIterations(350)` →
  `pbkdf2` → `HmacSHA256(setka_pin_hmac)` → `pin_verifier`.
  Keystore açarı yoxdursa yarat (`KeyGenerator.getInstance("HmacSHA256",
  "AndroidKeyStore")` + `KeyGenParameterSpec.Builder(...,
  PURPOSE_SIGN|VERIFY)`).
- `verifyPin`: `fails`/`lock_until` yoxla → PBKDF2 (background thread) →
  HMAC → `isEqual` → uğur/uğursuzluq. Uğurda `iter` artırma (mövcud saxla),
  `fails=0`.
- `KeyPermanentlyInvalidatedException` / açar itkisi → `verifyPin` `"STORAGE"`
  xətası qaytarır; UI "PIN-i yenidən təyin etməlisiniz" axını.
- `wipe`: `edit().clear()` + `setka_pin_hmac`/`setka_gate` açarlarını
  `KeyStore.deleteEntry` ilə sil.

### Addım 3 — `LockActivity` UI (P0)

**Yeni `src/com/hzsetka/setka/LockActivity.java`** (`Activity`, tema `AppTheme`):

- Rejimlər: `MODE_SETUP`, `MODE_CONFIRM`, `MODE_UNLOCK`, `MODE_CHANGE`,
  `MODE_RECOVERY` (P1).
- Öz rəqəm klaviaturası: `GridLayout` 3×4 (1–9, `⌫`, 0, `OK`); hər düymə
  `TextView` + `Ui.box` fonu; `setOnClickListener`; `contentDescription`
  ("1 rəqəmi", "Silmə", "Təsdiq") — accessibility üçün.
- PIN göstəricisi: `pin_len` sayda dairə (`View` + `GradientDrawable`),
  dolu/boş; **rəqəm göstərilmir**.
- `FLAG_SECURE`; `getWindow().setStatusBarColor(Ui.BG)`.
- `setFilterTouchesWhenObscured(true)` kök view-də (tapjacking, API 31+
  default-dur, köhnələrdə əlavə).
- `onStop` → `Boolean lockedNow = true`; `onStart` → hələ `unlocked` deyilsə
  klaviaturanı sıfırla (yarımçıq PIN qalmasın).
- `onBackPressed` → heç nə etmə (kilid ekranından çıxış yoxdur); qurulum
  rejimində "Geri" tətbiqi bağlayır (`moveTaskToBack(true)`).
- Uğurda: `LockManager.unlock(this)`; `setResult(RESULT_OK)`; `finish()`.
- Geri sayım: `Handler.postDelayed` 1 saniyəlik `Runnable`; `onStop`-da
  `removeCallbacks` (sızma yox).
- Heş hesablaması `new Thread` + `runOnUiThread`; bu müddətdə input kilidli
  və spinner/mətn "Yoxlanılır…".

### Addım 4 — `LockManager` + auto-lock (P0)

**Yeni `src/com/hzsetka/setka/LockManager.java`**:

```java
static volatile boolean unlocked;
static long lastBackgroundAt;
static boolean inExternalFlow;          // P1
static void lockNow(Context)             // unlocked=false; LockActivity (NEW_TASK)
static void unlock(Context)              // unlocked=true; lastBackgroundAt=0
static boolean mustLock(Context, long nowElapsed)
static void onActivityStop(Activity)
static void onActivityStart(Activity)    // lazımsa LockActivity başlat
static void registerScreenOff(Context) / unregister()
```

- `ACTION_SCREEN_OFF` qəbuledicisi: `Context.RECEIVER_NOT_EXPORTED` (API 33+),
  `unlocked=false`; `LockActivity` görünmürsə `lockNow`.
  (Sistem yayımı olsa da, target 34 üçün açıq flag gələcək uyğunluq üçün.)
- `mustLock`: `!unlocked` → true; `autoLockMs < 0` → false; əks halda
  `now - lastBackgroundAt > autoLockMs`.
- `MainActivity` dəyişiklikləri:
  - `onCreate` əvvəlində: `LockManager.registerScreenOff(this)`; `FLAG_SECURE`.
  - `onCreate` sonunda `if (LockManager.mustLock(...)) content.setVisibility(INVISIBLE)`.
  - `onStart`: `LockManager.onActivityStart(this)`.
  - `onStop`: `LockManager.onActivityStop(this)`.
  - `onResume`: kiliddən sonra `content.setVisibility(VISIBLE)` və
    `recalcAll()`/`showTab` vəziyyəti qalır (view-lər məhv olmur).
  - `onActivityResult`: `RESULT_OK` → content görünür; `RESULT_CANCELED` →
    `finish()` (kilid ekranı geri qayıtmayıbsa tətbiqi bağla).
  - `startActivityForResult` (deprecated, amma AndroidX yoxdur → düzgün seçim).
- `onNewIntent`/`singleTop` halında kilid vəziyyəti yenidən yoxlanılır.

### Addım 5 — manifest və backup (P0)

- `AndroidManifest.xml`:
  - icazələr + `<uses-feature ... required="false" />`;
  - `allowBackup="false"`;
  - `LockActivity` (LAUNCHER, `exported=true`), `MainActivity`
    (`exported=false`, intent-filter silinir);
  - `LockActivity` üçün `excludeFromRecents="true"`.
- Yoxlama: `aapt2 link` xəbərdarlıq vermir; `apksigner verify` keçir;
  `adb shell dumpsys package com.hzsetka.setka | grep -i backup` →
  `ALLOW_BACKUP` yoxdur.
- `adb shell am start -n com.hzsetka.setka/.MainActivity` (exported=false) →
  `SecurityException` gözlənilir (təsdiq testi).

### Addım 6 — barmaq izi (P1)

**Yeni `src/com/hzsetka/setka/BiometricGate.java`**:

```java
interface Listener {
    void onReady();                    // prompt göstərilə bilər
    void onSuccess();
    void onFail(String msg);           // "Oxunmadı", "Kilidləndi" ...
    void onUnavailable(int reason);
}
static boolean hardwareAvailable(Context)
static boolean enrolled(Context)
static boolean available(Context)      // hər ikisi
static void authenticate(Activity a, Listener l)
static void cancel()
```

- API ≥ 28: `BiometricPrompt` + `CryptoObject` (`setka_gate`);
  `setNegativeButton("PIN")`, `setConfirmationRequired(false)`;
  `getMainExecutor()`; `onAuthenticationError(int, CharSequence)` xəritəsi:
  - `ERROR_LOCKOUT` → `onFail("Çox cəhd. PIN ilə daxil olun")`;
  - `ERROR_LOCKOUT_PERMANENT` → `onUnavailable(PERMANENT)`;
  - `ERROR_HW_UNAVAILABLE`, `ERROR_NO_SPACE`, `ERROR_TIMEOUT`, `ERROR_CANCELED`,
    `ERROR_USER_CANCELED`, `ERROR_UNABLE_TO_PROCESS`, `ERROR_VENDOR`.
- API 26/27: `FingerprintManager`; eyni `CryptoObject`; `AuthenticationCallback`
  + `CancellationSignal`; xətalarda rəqəm yox, `FingerprintManager.FINGERPRINT_ERROR_*`
  sabitləri istifadə olunur (bölmə 2.3-dəki siyahı).
- `available()`: 28+ → `BiometricManager.canAuthenticate(BIOMETRIC_STRONG)`
  (API 30+) / `canAuthenticate()` (29) / `FingerprintManager` (28);
  26/27 → `FingerprintManager.isHardwareDetected() && hasEnrolledFingerprints()`.
- `CryptoObject` hazırlığı: `Cipher.getInstance("AES/GCM/NoPadding")`,
  `init(ENCRYPT_MODE, gateKey)`; `KeyPermanentlyInvalidatedException` →
  açarı sil, `biometric_on=false`, `onUnavailable(INVALIDATED)`.
- Uğurda `cipher.doFinal(new byte[16])` → `UserNotAuthenticatedException`
  olsa uğur sayılmır (müdafiə dərinliyi).

`LockActivity` inteqrasiyası: barmaq izi aktivdirsə `onWindowFocusChanged`
sonrası bir dəfə `authenticate`; `onFail` mesajı göstər, PIN klaviaturası
həmişə əlçatan.

### Addım 7 — ayarlar kartı (P1)

`MainActivity.buildSettings()`-ə `sec_security` kartı: PIN dəyiş, barmaq izi
`Switch`, kilid vaxtı `AlertDialog` (radio siyahısı), "İndi kilidlə".
`Switch` mövcud `auto` nümunəsi ilə eyni üslubda. Barmaq izi mövcud deyilsə
`setEnabled(false)` + izah mətni + "Ayarlara get".

### Addım 8 — bərpa kodu (P1)

- `LockStore.genRecovery()`: 12 simvol Base32 → göstər → `rec_salt/rec_verifier`.
- `MODE_RECOVERY`: kod daxil et → yoxla → yeni PIN təyin et → `rec_used=true`
  → yeni kod təklif et.
- Uğursuz bərpa cəhdləri də `AttemptLimiter`-ə düşür (ayrı sayğac:
  `rec_fails`), çünki 60 bit olsa da onlayn cəhdi məhdudlaşdırmaq lazımdır.

### Addım 9 — cızıq/risk sərtləşdirməsi (P2)

- Root heuristikası (`/system/bin/su`, `/system/xbin/su`, `test-keys`,
  Magisk yolları) → yalnız **xəbərdarlıq banneri** ("Bu cihaz root-lanıb;
  kilid tam qoruma vermir"). Bloklama yoxdur (yanlış pozitivlər çoxdur,
  istifadəçi itirilir).
- `setRecentsScreenshotEnabled(false)` (API 33+).
- `onWindowFocusChanged` ilə overlay aşkarlama (P2, çox səs-küylüdür).
- Cihaz kilidi ilə bərpa (`createConfirmDeviceCredentialIntent`, deprecated).

### Addım 10 — sənədləşdirmə

- `README.md`: "Kilid" bölməsi — PIN qaydası, bərpa, barmaq izi, məlum
  məhdudiyyətlər (root, OEM fərqləri, `FLAG_SECURE` casting).
- `plans/03-lock.md` (bu sənəd) qərar jurnalı kimi qalır.

### Təxmini həcm

| addım | fayl | sətir (təxmini) |
|---|---|---|
| 1 | PinPolicy, AttemptLimiter, LockPolicyTest, test.sh | 250 + 90 + 160 |
| 2 | LockStore | 220 |
| 3 | LockActivity | 420 |
| 4 | LockManager + MainActivity diff | 150 + 60 |
| 5 | manifest | 25 |
| 6 | BiometricGate | 260 |
| 7 | settings diff | 120 |
| 8 | recovery | 120 |

Ümumi: ~1 900 sətir yeni kod, ~5 yeni fayl, 0 yeni asılılıq.

---

## 5. Risklər və P0/P1/P2 planı

### 5.1 Risk cədvəli

| # | risk | təsir | ehtimal | azaltma |
|---|---|---|---|---|
| R1 | Root/Frida ilə lokal autentifikasiyanın yan keçilməsi | yüksək (əgər cihaz ələ keçibsə) | orta | dürüst sənədləşdirmə; `CryptoObject`; root xəbərdarlığı (P2); məxfi məlumat saxlamamaq |
| R2 | `allowBackup=true` → prefs+bərpa kopyası, oflayn brute force | yüksək | yüksək (indiki default) | `allowBackup="false"` (P0), `FLAG_SECURE`, ayrı `setka_lock` |
| R3 | 4 rəqəmli PIN-in oflayn brute force-u (10^4) | yüksək | orta | PBKDF2 210k + Keystore HMAC sarğısı; 6+ rəqəm təşviqi; limit |
| R4 | Ekran görüntüsü / recents / ekran yazısı | orta | yüksək | `FLAG_SECURE`, `setRecentsScreenshotEnabled(false)` (33+) |
| R5 | Tapjacking / overlay ilə "PIN daxil et" oğurluğu | orta | aşağı | `setFilterTouchesWhenObscured(true)`, `HIDE_OVERLAY_WINDOWS` icazəsi (P2, normal) |
| R6 | Barmaq izi açarının ləğvi (yeni barmaq/kilit sıfırlama) → "işləmir" | orta (UX) | orta | `KeyPermanentlyInvalidatedException` → aydın mesaj + PIN + açarın yenidən yaradılması |
| R7 | API 26/27-də `FingerprintManager` OEM səhvləri (erkən `onAuthenticationError`, ikiqat callback) | orta | orta | `CancellationSignal` + `once` bayrağı; hər prompt üçün yeni obyekt; PIN həmişə fallback |
| R8 | PBKDF2-nin UI-ni dondurması (aşağı səviyyəli cihaz) | orta | orta | fon `Thread`; iterasiya kalibrləmə (350 ms hədəf); "Yoxlanılır…" |
| R9 | Saatın geri qaytarılması ilə kilid bypass | orta | aşağı | wall+elapsed cütü, reboot aşkarlama, geri qaytarmada tam müddət |
| R10 | `Prefs.resetValues()` / versiya artımı PIN-i silir | kritik (kilid yox olur) | orta | ayrı `setka_lock` faylı + test invariantı |
| R11 | Keystore açarının itməsi (factory reset, OEM kilid sıfırlama) → PIN oxunmur | orta | aşağı | aydın "yenidən təyin et" axını; bərpa kodu (P1); sənədləşdirmə |
| R12 | Barmaq izi olmayan cihazda təklifin görünməsi / crash | orta | orta | `available()` yoxlaması; `getSystemService` null yoxlaması |
| R13 | Fırlatma / `configChanges` zamanı yanlış kilid | aşağı (UX) | orta | `isChangingConfigurations()`; `configChanges`-ə `screenLayout` əlavə |
| R14 | Xarici axın (quraşdırıcı) zamanı kilid → yeniləmə itir | aşağı | orta | P1 grace (5 dəq), `pendingUpdate` sahəsi qalır |
| R15 | PIN-in log/`Intent`/`Clipboard` vasitəsilə sızması | yüksək | aşağı | PIN heç vaxt `Intent`-ə yazılmır, loglanmır; bərpa kodu üçün `EXTRA_IS_SENSITIVE` |
| R16 | Çoxlu `LockActivity` nüsxəsi (NEW_TASK) → geri düyməsi ilə bypass | orta | aşağı | `singleTop` + `FLAG_ACTIVITY_CLEAR_TOP`, `onBackPressed` no-op |
| R17 | `adb`/`run-as` debuggable build | yüksək | aşağı | release imza, `debuggable=false` (default), `allowBackup=false` |

### 5.2 P0 — v2.1-də mütləq (kilid onsuz buraxılmır)

1. `LockStore` (ayrı prefs faylı, `schema`, salt, PBKDF2-SHA256, HMAC sarğı).
2. `PinPolicy` + `AttemptLimiter` + `LockPolicyTest` (`test.sh` yaşıl).
3. `LockActivity` (qurulum + kilid açma + öz klaviaturası + `FLAG_SECURE`).
4. `LockManager` auto-lock (`onStop`/`onStart` + `autoLockMs`, default 30 san),
   `ACTION_SCREEN_OFF` kilidi.
5. Manifest: `USE_BIOMETRIC`, `USE_FINGERPRINT`, `uses-feature required=false`,
   `allowBackup=false`, `LockActivity` launcher, `MainActivity exported=false`.
6. Ayarlar: "PIN dəyiş", "İndi kilidlə", kilid vaxtı; `Prefs.resetValues`-in
   `setka_lock`-a toxunmaması testi.
7. "PIN-i unutdum" → iki addımlı təsdiqli məlumat sıfırlama.

### 5.3 P1 — v2.2 (barmaq izi və bərpa)

8. `BiometricGate`: 28+ `BiometricPrompt`, 26/27 `FingerprintManager`,
   `CryptoObject` + `setka_gate`, ləğv idarəsi.
9. İlk qurulumdan sonra barmaq izi təklifi + ayarlarda `Switch`.
10. Bərpa kodu (bir dəfəlik, 60 bit) + `MODE_RECOVERY`.
11. Xarici axınlar üçün 5 dəqiqəlik güzəşt (`inExternalFlow`).
12. Accessibility: `contentDescription`, geri sayım elanı, titrəmə (haptic).

### 5.4 P2 — növbəti (sərtləşdirmə)

13. Root heuristikası + xəbərdarlıq (bloklama yox).
14. `setRecentsScreenshotEnabled(false)`, overlay aşkarlama,
    `HIDE_OVERLAY_WINDOWS`.
15. Cihaz kilidi ilə bərpa (`createConfirmDeviceCredentialIntent`).
16. `FLAG_SECURE`-in ayarla idarəsi; istifadəçi qiymətlərinin ixracı
    (`dataExtractionRules` yalnız `setka`, `setka_lock` xaric).

### 5.5 Qəbul meyarları (Definition of Done)

- `./test.sh` → "All tests passed" (yeni `LockPolicyTest` daxil).
- `./build.sh` → APK; `apksigner verify` keçir; dex-də yeni jar yox.
- Manual matris (real cihaz/emulyator):
  - API 26, 27: barmaq izi `FingerprintManager` ilə işləyir; PIN fallback.
  - API 28, 29: `BiometricPrompt` + `CryptoObject` işləyir; ləğv ssenarisi.
  - API 30, 33, 34: `BiometricManager`/`BIOMETRIC_STRONG` yolu; `RECEIVER_NOT_EXPORTED`.
  - Barmaq izi olmayan cihaz: təklif yoxdur, crash yoxdur.
  - 5/7/10/15 uğursuz PIN: geri sayım düzgün, tətbiq yenidən başladıqda qalır.
  - Proses öldürmə (`adb shell am force-stop`) → açılışda kilid.
  - Ekran sönməsi → kilid; `autoLockMs` sınaqları (0/30s/5m/heç vaxt).
  - Screenshot cəhdi → boş/`FLAG_SECURE` davranışı.
  - Yeniləmə quraşdırıldıqdan sonra PIN qalır.
  - Fırlatma və çoxpəncərə rejimində kilid düzgün.

---

## 6. Qəbul edilmiş qərarlar (qısa jurnal)

1. AndroidX yoxdur → platform `BiometricPrompt` (28+) + `FingerprintManager`
   (26/27); vahid UI üçün öz kilid ekranımız əsas, sistem dialoqu yalnız 28+.
2. Argon2/scrypt istifadə edilmir (platformada yoxdur, dex/risk qazancı yox);
   PBKDF2-SHA256 + Keystore HMAC.
3. PIN uzunluğu 4–8; 6+ rəqəm təşviq olunur, zəif PIN yalnız xəbərdarlıqla.
4. Səssiz məlumat silmə YOX; "PIN-i unutdum" iki addımlı təsdiq.
5. Barmaq izi PIN-i əvəz etmir, yalnız sürətləndirir; PIN həmişə fallback.
6. `setka_lock` ayrı fayl → `Prefs.resetValues()` və bulud bərpası ona toxunmur.
7. `autoLockMs` default 30 san; "heç vaxt" opsiyası var, amma ekran sönəndə
   hər halda kilidlənir.
8. Root qarşısında tam müdafiə vəd edilmir və edilmir; sənədləşdirilir.
