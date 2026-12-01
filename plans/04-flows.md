# 04 — Funksional axınlar: boşluqlar və plan

Repo: `/root/hesab` · Buraxılış: 2.0 (VERSION_CODE 11) · min API 26 · saf Java, AndroidX yox,
Gradle yox (`build.sh`: aapt2 → javac → d8 → zipalign → apksigner).

Bu sənəd **yalnız plan**dır. Heç bir `src/` faylı dəyişdirilməyib.

---

## 1. Özet

Tətbiq hazırda iki "canlı kalkulyator"dur: (a) beton armatur toru, (b) çeper rabitsa.
Hər ikisi giriş sahələrini real vaxtda hesablayır və `Share` düyməsi ilə **yalnız mətn**
paylaşır. Bundan başqa heç bir iş axını yoxdur:

- Girişlər yadda saxlanmır → tətbiq bağlananda bütün ölçmələr itir.
- Müştəri, layihə, hesab, tarixçə, axtarış anlayışları yoxdur.
- Smeta (bir neçə iş + endirim + ƏDV) yoxdur.
- CSV/PDF/WhatsApp ixracı, şirkət adı/logo yoxdur.
- Qiymət "siyahısı" yoxdur: istifadəçi hər dəfə qiyməti əl ilə yazır, dəyər
  `SharedPreferences`-ə yazılır, lakin hər yeni `VERSION_CODE`-da `Prefs.resetValues`
  tərəfindən **silinir** (`MainActivity.java:57-59`).

**Hədəf:** "Müştəri → layihə → hesab(lar) → smeta → paylaş" tam dövrünü oflayn,
tək APK daxilində, AndroidX və xarici kitabxana olmadan işlək etmək.

**Prioritet xülasəsi**

| Səviyyə | Məzmun | Təxmini həcm |
|---|---|---|
| P0 | Daimi yaddaş (SQLite), müştəri/layihə, hesabın saxlanması, siyahı + axtarış, redaktə/silmə/kopyalama, mətn+WhatsApp paylaşımı, qiymət siyahısından sürətli seçim, giriş validasiyası və manat formatı | 6-8 iş günü |
| P1 | Çoxsətirli smeta, endirim, ƏDV, CSV, PDF (logo ilə), şirkət profili, qiymət siyahısı redaktoru | 6-9 iş günü |
| P2 | JSON backup/restore, PDF şablonları, foto qeydlər, FTS axtarış, iş statusu/CRM-lite | 5-8 iş günü |

Texniki prinsip: bütün pul məbləğləri **tam ədəd qəpik (`long`)** kimi saxlanır və
hesablanır; `double` yalnız fiziki kəmiyyətlər (m, m², kq) üçün qalır. Bu, float
yığılma xətalarını və "1,49 vs 1,48" tipi şikayətləri aradan qaldırır.

---

## 2. Hazırkı axın (kod səviyyəsində)

### 2.1 Ekran xəritəsi

```mermaid
flowchart TD
  A[MainActivity.onCreate] --> B[buildRoot: header + banner + 3 tab]
  B --> C[0 Beton tab]
  B --> D[1 Çeper tab]
  B --> E[2 Ayarlar tab]
  C --> C1[girişlər: 7 EditText] --> C2[recalcBeton: hər hərfdə] --> C3[nəticə cədvəli 10 sətir]
  C3 --> C4[Paylaş: ACTION_SEND text/plain]
  D --> D1[girişlər: 11 EditText] --> D2[recalcCeper] --> D3[nəticə cədvəli 10 sətir]
  D3 --> D4[Paylaş: ACTION_SEND text/plain]
  E --> E1[Yeniləmə: version.json, APK endir, PackageInstaller]
  E --> E2[auto-check Switch, GitHub linki]
```

`MainActivity.java` 731 sətir, tək fayl, tamamilə proqram UI (`Ui.java` köməkçiləri ilə).
`Calc.java` 93 sətir təmiz funksiyalar. `Prefs.java` 43 sətir, yalnız `float` və `boolean`.
`res/values/strings.xml` 95 sətir.

### 2.2 Faktiki davranış

| Addım | Kod | Nəticə |
|---|---|---|
| Açılış | `onCreate` → `buildBeton/buildCeper` | Girişlər **sərt kodlanmış default**larla doldurulur (`"4"`, `"12"`, `"3"`, `"0,75"`, `"2,5"`, `"1,5"`, `"10"`, `"1"`) |
| Qiymətlər | `Prefs.f("price_kg",1.65f)`, `"labor_beton"`, `"wire_price"`, `"labor_total"`, `"extra"` | Yalnız 5 ədəd `float` yaddaşda |
| Hesablama | `watchAll(...)` → hər `afterTextChanged`-də `recalcBeton/Ceper` | Nəticə dərhal yenilənir; "Hesabla" düyməsi yoxdur |
| Prefs yazma | `recalcBeton` içində `Prefs.setF("price_kg", price)` | **Hər klaviatura vuruşunda** yazılır; səhv/yarımçıq dəyər də yazılır |
| Versiya dəyişməsi | `if (Prefs.prefsVersion != VERSION_CODE) Prefs.resetValues(...)` | Bütün qiymətlər **silinir** (yalnız `auto` qalır) → gələcəkdə saxlanan hesablar burada saxlanmamalıdır |
| Paylaşım | `shareText(bShareText/cShareText)` | `ACTION_SEND`, `text/plain`, chooser. Fayl, CSV, PDF, WhatsApp paketi yoxdur |
| Yeniləmə | `Updater` + `InstallReceiver` | İşləyir; biznes axınına aid deyil |

### 2.3 Hesablama düsturları (dəyişməz qalmalı)

- Beton: `kg = (uzunSayı×uzunluq + qısaSayı×en) × 0,00617 × d²` (`Calc.REBAR_KG_PER_M_MM2`)
- Çeper: `kg/m² = 13,4 × d² / 2 × (1/göz_x_mm + 1/göz_y_mm)`; `top kg = kg/m² × h × L`
  (`Calc.GALV_CONST`); məlum top çəkisi verilərsə `kg/m²` yenidən hesablanır
- Pul: `yekun = məftil + usta + əlavə` — indiki yerdə `double`, yuvarlaqlaşdırma yoxdur,
  ekranda `Ui.n(v,2)` ilə 2 onluq.

`test/com/hzsetka/setka/CalcTest.java` bu düsturları yoxlayır; hər dəyişiklikdən sonra
`./test.sh` ilə qorunmalıdır.

### 2.4 İstifadə olunmayan resurslar (əvvəlki niyyətin izi)

`strings.xml`-də var, kodda **istifadə olunmur**:
`width_m`, `length_m`, `layers` (qat), `waste` (itki %), `weight_waste`, `sec_mesh`,
`spacing`, `wire`, `price_kg`, `cost`, `cell_h`, `note_panel`, `retry`,
`update_done`, `update_failed`.

Bu o deməkdir ki, "itki %", "qat", "göz hündürlüyü" və "sıfırla" funksiyaları bir dəfə
planlaşdırılıb, sonra UI-dan çıxarılıb (git: `1.9: deyerleri sifirla duymesi`,
`2.0: avtomatik prefs sifirlama`) — yəni məhsul sahibi bunları gözləyir. Plan bunları
P0/P1-ə qaytarır.

### 2.5 Koddan tapılan konkret qüsurlar (planı əsaslandıran)

| # | Yer | Problem |
|---|---|---|
| B1 | `recalcCeper` | `cCellW` həm en, həm hündürlük kimi ötürülür → göz **kvadrat** fərz edilir; `cell_h` sahəsi yoxdur |
| B2 | `recalcCeper` | `laborPerM2` həmişə `0` ötürülür; "usta tarifi ₼/m²" UI-da yoxdur |
| B3 | `recalcCeper` | Top sayı əl ilə daxil edilir; hasar uzunluğundan `ceil(L / torUzunluğu)` hesabı yoxdur (README-də "hasar uzunluğuna görə top sayı" yazılıb — **reklamla kod uyğun deyil**) |
| B4 | `Calc.beton` | `area` yalnız `len×wid`; atma sayı ilə uzunluq uyğunsuzluğu yoxlanmır; itki/üst-üstə düşmə yoxdur |
| B5 | `Ui.num` | Parse xətasında səssizcə `def` qaytarır → istifadəçi "3,5,2" yazanda nəticə sıfıra düşür, heç bir işarə yoxdur |
| B6 | `Ui.n`, `Ui.money` | `Locale.getDefault()` — cihaz dilindən asılı rəqəm/ayırıcı (ərəb-fars rəqəmləri, fərqli qruplaşdırma) |
| B7 | `money()` | Həmişə 2 onluq; ticari yuvarlaqlaşdırma (0,05 / 0,10 / 1,00) seçimi yoxdur |
| B8 | `showTab` | Tab dəyişəndə `ScrollView` mövqeyi saxlanmır, klaviatura bağlanmır |
| B9 | `Prefs.resetValues` | Versiya artımında **bütün** prefs silinir; qiymət siyahısı burada saxlanıla bilməz |
| B10 | `buildBeton` | `bLong/bShort` onluq giriş qəbul edir, sonra `Math.round` — istifadəçi 4,4 yazsa 4 olur, xəbərdarlıq yox |
| B11 | `AndroidManifest` | `queries` yoxdur → Android 11+ `resolveActivity`/`setPackage("com.whatsapp")` üçün görünürlük problemi |
| B12 | `build.sh` | `aapt2 link` çağırışında `-A assets` yoxdur → `assets/` (font, şablon) APK-ya düşməyəcək |
| B13 | Bütün UI | "Geri" düyməsi davranışı idarə olunmur (`onBackPressed` yoxdur) → alt ekranlar üçün naviqasiya yoxdur |

---

## 3. Boşluqlar

Hər boşluq real istifadə ssenarisi ilə əlaqələndirilir.

### 3.1 Əsas ssenari (indiki hal)

> Usta telefonda tətbiqi açır, ölçüləri yazır, qiyməti yazır, "Paylaş"a basır,
> mətni WhatsApp-a atır. Sonra müştəri zəng edir: "keçən həftəki hesabı bir az
> dəyiş, 3 top yox 4 top". Usta **hər şeyi yenidən yazmalıdır**, çünki heç nə
> saxlanmayıb. Müştərinin adı, ünvanı heç yerdə yoxdur.

### 3.2 Boşluq cədvəli

| ID | Boşluq | İstifadəçi təsiri | Prioritet |
|---|---|---|---|
| G1 | Girişlərin saxlanmaması (app kill → itki) | Hər hesab yenidən yazılır | P0 |
| G2 | Müştəri obyekti yoxdur (ad, telefon, ünvan) | Kimə hesab verildiyi bilinmir | P0 |
| G3 | Layihə anlayışı yoxdur (bir müştəri, çox obyekt) | Obyekt üzrə qarışıqlıq | P1 |
| G4 | Hesab siyahısı yoxdur | Keçmiş hesab tapılmır | P0 |
| G5 | Axtarış/filtr yoxdur | 50 hesabdan sonra istifadəsiz | P0 |
| G6 | Redaktə/silmə/kopyalama yoxdur | Düzəliş üçün sıfırdan | P0 |
| G7 | Qiymət siyahısı yoxdur (məftil növləri, top ölçüləri, usta tarifi) | Hər dəfə əl ilə; səhv qiymət riski | P0 |
| G8 | Qiymət prefs-dədir və versiya ilə silinir | Dəyər itkisi | P0 |
| G9 | Smeta (çoxsətirli) yoxdur | Bir obyektdə 5 iş üçün 5 ayrı mətn | P1 |
| G10 | Endirim / ƏDV / yekun yoxdur | Rəsmi təklif verilə bilmir | P1 |
| G11 | CSV ixracı yoxdur | Mühasibat/Excel-ə köçürmə əl ilə | P1 |
| G12 | PDF təklif yoxdur | Müştəriyə "sənəd" getmir | P1 |
| G13 | Şirkət adı/logo/telefon yoxdur | Paylaşım şəxsi mesaj kimi görünür | P1 |
| G14 | WhatsApp-a birbaşa göndərmə yoxdur (yalnız chooser) | 2 əlavə klik | P0 |
| G15 | İtki (%) / üst-üstə düşmə yoxdur | Material az sifariş olunur | P0 |
| G16 | Göz hündürlüyü ayrı deyil (B1) | Düzbucaqlı göz üçün səhv çəki | P0 |
| G17 | Hasar uzunluğundan top sayı hesabı yoxdur (B3) | Əl ilə sayma səhvi | P0 |
| G18 | Usta tarifi ₼/m² yoxdur (B2) | Usta pulu əl ilə təxmin | P1 |
| G19 | Validasiya və xəta göstərimi yoxdur (B5) | Səssiz sıfır nəticə | P0 |
| G20 | Manat formatı/yuvarlaqlaşdırma siyasəti yoxdur (B6, B7) | Fərqli cihazda fərqli görünüş | P0 |
| G21 | "Sıfırla" / "Default" düyməsi yoxdur | Səhv girişi təmizləmək çətindir | P0 |
| G22 | Backup/restore yoxdur | Telefon dəyişəndə hər şey gedir | P2 |
| G23 | İş statusu (gözləmədə / təsdiqləndi / ödənildi) yoxdur | Hansı hesabın ödənildiyi bilinmir | P2 |
| G24 | Foto/qeyd əlavəsi yoxdur | Obyektin şəkli yoxdur | P2 |

---

## 4. Təklif olunan funksiyalar

Naviqasiya təklifi: mövcud 3 tab qalır, üstünə **"Hesablar"** tabı əlavə olunur
(4 tab: Hesablar · Beton · Çeper · Ayarlar). Smeta və müştəri detalları tab deyil,
"stack" ekranlarıdır (`showScreen()` + `onBackPressed` ilə geri).

```mermaid
flowchart LR
  H[Hesablar] -->|+ Yeni| N[Müştəri seç / yarat]
  N --> P[Layihə seç / yarat]
  P --> K[Kalkulyator: Beton | Çeper]
  K -->|Hesaba əlavə et| S[Smeta]
  S --> D[Endirim / ƏDV / Yekun]
  D --> X[Paylaş: Mətn | WhatsApp | CSV | PDF]
  H -->|axtarış| H
  S -->|kopyala / redaktə / sil| H
```

### 4.1 P0 — məhsulun "işlək" olması

**P0-1. Daimi yaddaş (SQLite).**
`SQLiteOpenHelper` ilə `setka.db`. Bütün biznes datası burada: müştəri, layihə, hesab,
sətir, qiymət siyahısı, şirkət profili. `SharedPreferences` yalnız UI bayraqları
(`auto`, `last_tab`, `default_*`) üçün qalır. `Prefs.resetValues` artıq biznes datasına
toxunmur (B9 həll olur).

**P0-2. Girişlərin qorunması.**
Kalkulyator ekranı `onPause`-da cari girişləri `draft` cədvəlinə (və ya
`settings` cədvəlində `draft_beton` / `draft_ceper` JSON sahəsinə) yazır; `onCreate`-də
bərpa edir. Yeni hesab başladıqda "Qaralama var: bərpa et / təmizlə" sorğusu.

**P0-3. Müştəri (F1).**
Form: ad\*, telefon\*, ünvan, qeyd. Telefon `+994` prefiksi və rəqəm filtiri.
Telefonla təkrar yoxlaması → "Bu nömrə ilə müştəri var: ..." xəbərdarlığı.
Minimum doğrulama: ad 2+ simvol, telefon 9+ rəqəm.

**P0-4. Hesabın saxlanması (F2).**
Kalkulyator nəticə kartının altında iki düymə: `Hesabı saxla` və `Paylaş`.
Saxlama dialoqu: müştəri (mövcuddursa seçili), layihə (opsional, ad ilə), başlıq
(default: "Beton tor · 3×0,75 m" / "Rabitsa · 1,5 m"), tarix (default: bugün), qeyd.
Saxlanan hesab: bütün girişlər + hesablanmış nəticə anlıq görüntüsü + düstur versiyası.

**P0-5. Hesablar siyahısı + axtarış (F3, G4, G5).**
Siyahı sətri: müştəri adı · başlıq · tarix · yekun ₼ · status nişanı.
Üstdə axtarış sahəsi: ad, telefon, ünvan, qeyd üzrə `LIKE` (P2-də FTS).
Filtr çipləri: `Hamısı / Beton / Çeper / Smeta`; sıralama: tarix ↓ (default), yekun ↓, ad A-Z.
Boş vəziyyət ekranı: "Hələ hesab yoxdur → İlk hesabı yarat".

**P0-6. Redaktə / silmə / kopyalama (F4, G6).**
- Uzun basış → kontekst menyu: `Aç`, `Kopyala`, `Redaktə et`, `Paylaş`, `Sil`.
- `Sil` → `AlertDialog` təsdiq, soft-delete (`deleted_at`), 10 saniyə "Geri al" (Snackbar
  əvəzinə `Toast` + `Geri al` düyməli `Dialog`; AndroidX yoxdur).
- `Kopyala` → bütün sətirlər yeni `estimate` altına, tarix = bugün, nömrə yeni,
  başlıq "… (kopya)".
- `Redaktə` → kalkulyator girişləri `calc_json`-dan bərpa olunur, saxlayanda **yeni
  versiya** yaradılır (`estimate.parent_id` ilə zəncir) — hesab tarixçəsi itmir.

**P0-7. Qiymət siyahısı + sürətli seçim (F5, G7, G8).**
`price_item` cədvəli, kateqoriyalar:
- `WIRE`: ad (məs. "Galvaniz 2,5 mm"), `wire_mm`, `price_qepik` (₼/kq)
- `ROLL`: ad ("Rabitsa 1,5×10, göz 5 sm"), `cell_mm`, `roll_h_cm`, `roll_l_cm`, `price_qepik` (₼/top)
- `LABOR`: ad ("Usta tarifi"), `price_qepik`, `unit` (`M2` | `ROLL` | `TOTAL`)
- `EXTRA`: ad ("Daşınma"), `price_qepik`

UI: hər kalkulyatorda qiymət sahəsinin yanında `▾` düyməsi → aşağıdan açılan siyahı
(`Dialog` + `ListView`, AndroidX `BottomSheet` yoxdur). Seçim sahəni doldurur.
`Ayarlar → Qiymət siyahısı` ekranında əlavə/redaktə/silmə + "default" nişanı.
İlk açılışda `Prefs`-dəki 5 `float` avtomatik `price_item`-a miqrasiya olunur (bir dəfə).

**P0-8. İtki və düzgün ölçü (G15, G16, G17, B4).**
- Beton: `İtki (%)` sahəsi (0-20, default 5). `yekunKg = kg × (1 + itki/100)`;
  `məftilXərci` itkili kq üzərindən. `Qat` (1-4) → `totalM × qat`.
- Çeper: `Göz hündürlüyü (sm)` ayrı sahə (default = göz eni).
- Çeper: `Hasar uzunluğu (m)` + `Tor uzunluğu` → `topSayı = ceil(hasarUzunluğu / torUzunluğu)`;
  istifadəçi əl ilə də yaza bilər ("avtomatik" keçidi).
- `Calc`-a təmiz funksiyalar: `ceilRolls(lenM, rollL)`, `applyWaste(kg, pct)`,
  `betonQat(totalM, layers)` — `CalcTest`-ə yeni case-lər.

**P0-9. Validasiya və xəta göstərimi (G19, B5, B10).**
- `Validate.parse(String, kind)` → `{value, error}`; `kind = MONEY | LENGTH | COUNT | PERCENT`.
- Boş sahə = 0 (xəta deyil); mənfi, `NaN`, `Infinity`, 2+ ayırıcı = xəta.
- Xətalı sahə qırmızı haşiyə (`Ui.box(field, Ui.ERR_BG, 12, Ui.ERR)`) + altında kiçik
  mətn. Xəta varsa `Paylaş`/`Saxla` düymələri `setEnabled(false)` və solğun.
- `InputFilter` ilə: yalnız rəqəm + bir `,`/`.`; uzunluq limiti (məs. 9 simvol);
  sayğac sahələrində yalnız tam ədəd (B10).
- Sıfır nəticə halları: `məftil = 0` → "məftil qalınlığı 0 ola bilməz" xəbərdarlığı,
  hesablama davam edir amma yekun 0 göstərilir və paylaşım bloklanır.

**P0-10. Manat formatı və yuvarlaqlaşdırma (G20, B6, B7).**
- Yeni `Money.java`: `long qepik`; `Money.of(double)`, `Money.add/sub/percent`,
  `roundHalfUp(qepik)`, `roundStep(qepik, stepQepik)`, `format(qepik)` → `"1 234,50 ₼"`.
- `Fmt.java`: `DecimalFormatSymbols` **açıq** təyin olunur (`group '.'`, `decimal ','`,
  `zeroDigit '0'`), `Locale`-dan asılı deyil (B6).
- `Ayarlar → Yuvarlaqlaşdırma`: `0,01 / 0,05 / 0,10 / 1,00` — yalnız **yekun** sətirə
  tətbiq olunur, fərq `rounding_qepik` kimi saxlanır (smeta sətirlərinin cəmi ilə
  uzlaşma pozulmasın).

**P0-11. Paylaşım: mətn + WhatsApp (G14, G13 qismən).**
- Mövcud mətn paylaşımı saxlanılır, lakin başlığa müştəri adı + tarix + şirkət adı
  əlavə olunur (`Company` profili P1-də tam UI alır, P0-da sadəcə ad/telefon).
- `WhatsApp` düyməsi: `Intent(ACTION_SEND).setType("text/plain").setPackage("com.whatsapp")`
  → quraşdırılmayıbsa `ACTION_VIEW` + `https://wa.me/?text=...` fallback.
  `AndroidManifest`-ə `<queries><package android:name="com.whatsapp"/></queries>` (B11).
- `Telefon` düyməsi: `ACTION_DIAL` (zəng icazəsi tələb etmir).

### 4.2 P1 — təklif/smeta dəyəri

**P1-1. Çoxsətirli smeta (F6, G9).**
Smeta = sətirlər siyahısı. Sətir mənbələri:
1. Kalkulyatordan `Smeta-ya əlavə et` (Beton/Çeper) → sətir avtomatik yaranır,
   `calc_json` saxlanır ("Aç" ilə kalkulyatora qayıdır).
2. Əl ilə sətir: ad, vahid (`m²`, `kq`, `top`, `ədəd`, `m`, `saat`), miqdar, vahid qiymət.
Sətir kartı: ad · miqdar×vahid · cəm ₼ · `⋮` (yuxarı/aşağı/redaktə/sil).
Cəm: `ara cəm` → `endirim` → `ƏDV` → `yekun`. Hər mərhələ ayrı sətir, `strong` stil.

**P1-2. Endirim və ƏDV (G10).**
- Endirim: `YOX / FAİZ / MƏBLƏĞ`. Faiz `basis points` (1250 = 12,50%).
- ƏDV: `açıq/qapalı`, dərəcə default **18%** (`vat_rate_bp = 1800`), dəyişdirilə bilər
  (0 / 8 / 18). Baza `endirimdən sonra`, ƏDV baza üzərinə.
- "Qiymətlər ƏDV daxildir" keçidi: açıqdırsa ƏDV hesablanmır, sadəcə göstərilir.
  (Azərbaycanda xırda podratçıların çoxu ƏDV ödəyicisi deyil — bu keçid vacibdir.)

**P1-3. CSV ixracı (G11).**
`Csv.java`: UTF-8 **BOM** + `;` ayırıcı + onluq vergül (Excel AZ/TR üçün).
Sütunlar: `Hesab nömrəsi;Tarix;Müştəri;Telefon;Layihə;Sətir;Vahid;Miqdar;Vahid qiymət;Cəm;Endirim;ƏDV;Yekun`.
Fayl: `filesDir/export/smeta-<nömrə>.csv`. Paylaşım `content://` ilə (bax R4).

**P1-4. PDF təklif (G12).**
`PdfDoc.java` — `android.graphics.pdf.PdfDocument` (API 19+, əlavə kitabxana yoxdur).
A4 595×842 pt. Şablon:
```
[logo 48×48]  Şirkət adı            Təklif № 2026-0042
              telefon · ünvan        Tarix: 01.12.2026
              VÖEN (varsa)
------------------------------------------------------------
Müştəri: Ad Soyad            Obyekt: ünvan
------------------------------------------------------------
#  İş / material        Vahid  Miqdar  Qiymət     Cəm
1  Armatur tor 2,5 mm   kq     21,25   1,65 ₼    35,06 ₼
...
------------------------------------------------------------
                            Ara cəm          1 234,50 ₼
                            Endirim (5%)       -61,73 ₼
                            ƏDV 18%            211,10 ₼
                            YEKUN            1 383,87 ₼
------------------------------------------------------------
Qeyd: ...
İmza: ____________            (ştamp: logo/su nişanı)
```
Çox səhifə: sətir 25-dən çox olarsa yeni `PageInfo`, başlıq təkrarı, "səhifə X/Y".
Fayl: `filesDir/export/teklif-2026-0042.pdf`. `Ayarlar → PDF` bölməsində:
logo, alt mətn, ştamp keçidi.

**P1-5. Şirkət profili / logo (G13).**
`company` cədvəli (tək sətir, `id=1`): ad, telefon, ünvan, VÖEN, e-poçt, logo yolu,
alt mətn, ştamp mətni. Logo seçimi: `ACTION_OPEN_DOCUMENT` (`image/*`) →
`ImageDecoder`/`BitmapFactory` ilə 512 px-ə kiçilt → `filesDir/logo.png` (kopya,
URI icazəsi davamlı olmasın).

**P1-6. Qiymət siyahısı redaktoru.**
P0-dakı `price_item` üzərində tam CRUD: kateqoriya tabları, "default" nişanı,
aramaX, sıralama. Silmə soft-delete (köhnə hesablar qırılmasın).

### 4.3 P2 — genişlənmə

- **P2-1. JSON backup/restore.** `Backup.java`: bütün cədvəllər → bir JSON
  (`schema_version`, `exported_at`, `data`). `ACTION_CREATE_DOCUMENT` ilə
  `Download/setka-backup-YYYYMMDD.json`; importda sxem migrasiyası + təsdiq +
  "əvəz et / birləşdir" seçimi.
- **P2-2. PDF şablonları.** Sadə / loqolu / su nişanlı; `assets/templates/*.json`.
- **P2-3. Foto qeydlər.** `photo` cədvəli (`estimate_id`, `path`, `note`), kamera
  `ACTION_IMAGE_CAPTURE` + `content://` (bax R4). Oflayn, `filesDir/photos/`.
- **P2-4. FTS axtarış.** `customer_fts` / `estimate_fts` (SQLite FTS4, API 26-da var).
- **P2-5. İş statusu / CRM-lite.** `estimate.status`: `QARALAMA / GÖNDƏRİLDİ /
  TƏSDİQLƏNDİ / İCRA / ÖDƏNİLDİ / LƏĞV`. Siyahıda rəng nişanı, filtr, "bu ay
  gözlənilən gəlir" xülasəsi.
- **P2-6. Çoxsaylı qiymət siyahıları.** Müəssisə üzrə qiymət profilləri
  ("cari", "topdan").

### 4.4 Qəbul meyarları (nümunə)

| Funksiya | Qəbul meyarı |
|---|---|
| P0-4 saxla | Tətbiq `force-stop` → açılış → Hesablar siyahısında hesab var, açanda bütün girişlər eyni |
| P0-5 axtarış | 200 hesabda telefonun son 4 rəqəmi ilə axtarış < 200 ms, nəticə düzgün |
| P0-7 qiymət | Siyahıdan seçim sahəni doldurur və `test.sh` düsturları dəyişmir |
| P0-9 validasiya | `-5`, `3,5,2`, `∞`, boş → müvafiq xəta, paylaşım bloklanır, heç bir sıfır səssiz keçmir |
| P0-10 manat | `1234.5` → `1 234,50 ₼`; cihaz dili `ar`/`fa` olsa da eyni |
| P1-1 smeta | 3 sətir + 10% endirim + 18% ƏDV → yekun qəpik dəqiqliyi ilə əl hesabı ilə üst-üstə düşür |
| P1-4 PDF | Azərbaycan hərfləri (`ə, ı, ş, ğ, ç, ö, ü`) PDF-də düzgün görünür; 60 sətir → 3 səhifə, başlıq təkrarlanır |
| P2-1 backup | Export → tətbiqi sil → yenidən qur → import → bütün hesablar və qiymətlər bərpa olunur |

---

## 5. Data modeli

### 5.1 Prinsiplər

- Bütün pul = `INTEGER` (qəpik). Miqdar = `INTEGER` milli-vahid (`qty_milli`: 21,25 m² → 21250).
- Bütün vaxt = `INTEGER` (Unix ms, UTC).
- Soft-delete: `deleted_at` (NULL = aktiv). Siyahıda filtr.
- `schema_version` `PRAGMA user_version`-də; hər migrasiya `onUpgrade`-də additiv.
- `calc_json` sahəsi kalkulyator girişlərini saxlayır → hesabı yenidən açmaq mümkündür.

### 5.2 SQLite sxemi (`setka.db`, v1)

```sql
PRAGMA foreign_keys = ON;

CREATE TABLE customer (
  id           INTEGER PRIMARY KEY AUTOINCREMENT,
  name         TEXT    NOT NULL,
  phone        TEXT,
  address      TEXT,
  note         TEXT,
  created_at   INTEGER NOT NULL,
  updated_at   INTEGER NOT NULL,
  deleted_at   INTEGER
);
CREATE INDEX idx_customer_name  ON customer(name);
CREATE INDEX idx_customer_phone ON customer(phone);

CREATE TABLE project (
  id           INTEGER PRIMARY KEY AUTOINCREMENT,
  customer_id  INTEGER REFERENCES customer(id),
  title        TEXT NOT NULL,
  address      TEXT,
  note         TEXT,
  created_at   INTEGER NOT NULL,
  updated_at   INTEGER NOT NULL,
  deleted_at   INTEGER
);
CREATE INDEX idx_project_customer ON project(customer_id);

CREATE TABLE estimate (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  number        TEXT,                 -- "2026-0042", boş ola bilər (qaralama)
  customer_id   INTEGER REFERENCES customer(id),
  project_id    INTEGER REFERENCES project(id),
  title         TEXT NOT NULL,
  kind          TEXT NOT NULL,        -- BETON | CEPER | MIXED
  status        TEXT NOT NULL DEFAULT 'DRAFT',
  date_at       INTEGER NOT NULL,
  discount_type TEXT NOT NULL DEFAULT 'NONE',  -- NONE | PERCENT | AMOUNT
  discount_bp   INTEGER NOT NULL DEFAULT 0,    -- 1250 = 12,50%
  discount_qepik INTEGER NOT NULL DEFAULT 0,
  vat_enabled   INTEGER NOT NULL DEFAULT 0,
  vat_rate_bp   INTEGER NOT NULL DEFAULT 1800,
  vat_inclusive INTEGER NOT NULL DEFAULT 0,
  rounding_qepik INTEGER NOT NULL DEFAULT 1,   -- 1 | 5 | 10 | 100
  rounding_diff_qepik INTEGER NOT NULL DEFAULT 0,
  subtotal_qepik INTEGER NOT NULL DEFAULT 0,
  total_qepik   INTEGER NOT NULL DEFAULT 0,
  note          TEXT,
  parent_id     INTEGER REFERENCES estimate(id), -- redaktə versiyası
  created_at    INTEGER NOT NULL,
  updated_at    INTEGER NOT NULL,
  deleted_at    INTEGER
);
CREATE INDEX idx_estimate_customer ON estimate(customer_id);
CREATE INDEX idx_estimate_date     ON estimate(date_at);

CREATE TABLE estimate_item (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  estimate_id   INTEGER NOT NULL REFERENCES estimate(id) ON DELETE CASCADE,
  sort          INTEGER NOT NULL DEFAULT 0,
  kind          TEXT NOT NULL,        -- BETON | CEPER | MANUAL
  title         TEXT NOT NULL,
  unit          TEXT NOT NULL,        -- M | M2 | KG | ROLL | PCS | HOUR | LOT
  qty_milli     INTEGER NOT NULL,
  unit_price_qepik INTEGER NOT NULL,
  total_qepik   INTEGER NOT NULL,
  calc_json     TEXT,                 -- girişlər; "Aç" üçün
  note          TEXT
);
CREATE INDEX idx_item_estimate ON estimate_item(estimate_id);

CREATE TABLE price_item (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  category      TEXT NOT NULL,        -- WIRE | ROLL | LABOR | EXTRA
  name          TEXT NOT NULL,
  wire_mm_x10   INTEGER,              -- 25 = 2,5 mm
  cell_mm       INTEGER,
  roll_h_cm     INTEGER,
  roll_l_cm     INTEGER,
  unit          TEXT NOT NULL,        -- KG | ROLL | M2 | PCS | LOT
  price_qepik   INTEGER NOT NULL,
  is_default    INTEGER NOT NULL DEFAULT 0,
  updated_at    INTEGER NOT NULL,
  deleted_at    INTEGER
);
CREATE INDEX idx_price_category ON price_item(category, deleted_at);

CREATE TABLE company (
  id           INTEGER PRIMARY KEY CHECK (id = 1),
  name         TEXT,
  phone        TEXT,
  address      TEXT,
  tax_id       TEXT,
  email        TEXT,
  logo_path    TEXT,
  footer_note  TEXT,
  stamp_note   TEXT
);

CREATE TABLE draft (
  key          TEXT PRIMARY KEY,      -- "beton" | "ceper"
  json         TEXT NOT NULL,
  updated_at   INTEGER NOT NULL
);

CREATE TABLE photo (                  -- P2
  id           INTEGER PRIMARY KEY AUTOINCREMENT,
  estimate_id  INTEGER REFERENCES estimate(id) ON DELETE CASCADE,
  path         TEXT NOT NULL,
  note         TEXT,
  created_at   INTEGER NOT NULL
);
```

### 5.3 JSON formaları

`calc_json` (beton):
```json
{"v":1,"kind":"BETON","longBars":4,"shortBars":12,"lenM":3.0,"widM":0.75,
 "wireMm":2.5,"wastePct":5,"layers":1,"pricePerKgQepik":165,"laborQepik":15}
```
`calc_json` (çeper):
```json
{"v":1,"kind":"CEPER","cellWmm":50,"cellHmm":50,"wireMm":2.5,
 "rollHCm":150,"rollLCm":1000,"knownRollKg":0,"fenceLenM":0,
 "pricePerKgQepik":250,"laborPerM2Qepik":0,"laborTotalQepik":900,"extraQepik":0,
 "note":""}
```
`draft.json`: eyni obyekt + `"savedAt":<ms>` + `"tab":1`.

Backup (P2):
```json
{"schema":1,"app":"com.hzsetka.setka","exportedAt":1764600000000,
 "company":{...},"customers":[...],"projects":[...],"estimates":[...],
 "items":[...],"prices":[...]}
```
Import: `schema` yoxlanır, `customer.id`/`estimate.id` remap cədvəli ilə yeni ID-lər
(təkrar importda toqquşma olmasın), `deleted_at` olanlar default olaraq atılır.

### 5.4 `SharedPreferences` (`setka`) — yalnız UI/bayraq

| Açar | Tip | Məna |
|---|---|---|
| `auto` | bool | açılışda yeniləmə yoxlaması (mövcud) |
| `prefs_version` | int | mövcud sxem (saxlanılır, amma artıq biznes datası silmir) |
| `last_tab` | int | son açıq tab |
| `rounding_step` | int | 1/5/10/100 qəpik |
| `default_waste_pct` | int | beton itki default |
| `last_customer_id` | long | "Yeni hesab" üçün |
| `migrated_v11` | bool | prefs → price_item köçürmə bayrağı |
| `price_kg`, `labor_beton`, `wire_price`, `labor_total`, `extra` | float | **köhnə** açarlar; yalnız migrasiya üçün oxunur, sonra silinir |

### 5.5 Fayl sistemi

```
filesDir/
  setka.db
  logo.png                 (şirkət loqosu, ≤512px)
  export/
    teklif-2026-0042.pdf
    smeta-2026-0042.csv
  backup/
    auto-YYYYMMDD.json     (P2, gündə 1, son 7 saxlanır)
  photos/                  (P2)
```

Heç bir xarici yaddaş icazəsi tələb olunmur (`filesDir` daxili). İxrac "paylaş" ilə
gedir; istifadəçi "Faylı saxla" istəsə `ACTION_CREATE_DOCUMENT` ilə özü seçir.

---

## 6. Tətbiq addımları (fayl səviyyəsində)

### 6.1 Yeni fayllar (hamısı `src/com/hzsetka/setka/`, flat paket)

| Fayl | Məzmun | Asılılıq |
|---|---|---|
| `Db.java` | `SQLiteOpenHelper`, `onCreate` bütün DDL, `onUpgrade` additiv, `PRAGMA foreign_keys` | — |
| `Repo.java` | DAO: `CustomerRepo`, `EstimateRepo`, `PriceRepo`, `CompanyRepo`, `DraftRepo` (bir faylda nested static siniflər) | `Db` |
| `Models.java` | `Customer`, `Project`, `Estimate`, `EstimateItem`, `PriceItem`, `Company` (sadə POJO + `fromCursor`) | — |
| `Money.java` | `long` qəpik arifmetikası, `roundHalfUp`, `roundStep`, `format` | `Fmt` |
| `Fmt.java` | `DecimalFormatSymbols` sabit, `num(double,int)`, `qty(long milli)`, `date(long)` (`dd.MM.yyyy`) | — |
| `Validate.java` | `parse(kind)`, `InputFilter` fabrikləri, xəta kodları | `Ui` |
| `CalcX.java` | Təmiz əlavə hesablamalar: `ceilRolls`, `applyWaste`, `lineTotal`, `estimateTotals` (endirim/ƏDV/yuvarlaqlaşdırma) | `Money` |
| `Share.java` | Mətn, WhatsApp, CSV/PDF fayl paylaşımı (`content://`), `ACTION_DIAL`, `ACTION_CREATE_DOCUMENT` | `SetkaProvider` |
| `SetkaProvider.java` | `ContentProvider` (`openFile`, `query` → `DISPLAY_NAME`, `SIZE`), authority `com.hzsetka.setka.files`, `exported=false`, `grantUriPermissions=true` | — |
| `Csv.java` | Smeta → CSV (BOM, `;`, vergül onluq) | `Models` |
| `PdfDoc.java` | `PdfDocument` ilə A4 təklif, çox səhifə, logo, cədvəl, alt mətn | `Money`, `Company` |
| `Backup.java` (P2) | JSON export/import + remap | `Db`, `org.json` |

### 6.2 Dəyişdiriləcək fayllar

| Fayl | Dəyişiklik |
|---|---|
| `MainActivity.java` | `buildBeton/buildCeper` → `CalcScreen` köməkçi sinfinə köçürmə (fayl həcmi 731 → ~450); yeni `buildHesablar()` tab; `showScreen()/onBackPressed`; saxla/paylaş düymələri; draft bərpası; `onPause` yazma; `showTab` scroll/klaviatura düzəlişi (B8) |
| `Ui.java` | `field(...)`-ə `Validate` filtri; `error(field,msg)`; `dropdown(anchor, items, cb)`; `Spinner` əvəzi `Dialog+ListView`; `ERR`, `ERR_BG` rəngləri; `section` və `card` toxunulmur |
| `Prefs.java` | `resetValues` yalnız `auto` və `prefs_version` saxlayır → **biznes datasına toxunmur**; `getString/putString`, `getLong` əlavə; `migrated_v11` |
| `Calc.java` | Yalnız **əlavə** metodlar (`ceilRolls`, `betonWithWaste`, `ceperRectCell`). Mövcud imzalar saxlanılır ki, `CalcTest` qırılmasın |
| `Updater.java` | Toxunulmur |
| `AndroidManifest.xml` | `<provider android:name=".SetkaProvider" ... />`; `<queries><package android:name="com.whatsapp"/></queries>` |
| `res/values/strings.xml` | ~120 yeni açar (aşağıda siyahı); mövcud 15 istifadəsiz açar aktivləşir |
| `res/values/colors.xml` | `err`, `err_bg`, `ok` |
| `build.sh` | `aapt2 link ... -A "$ROOT/assets"` (B12); `assets/fonts/` paketlənir |
| `test/com/hzsetka/setka/CalcTest.java` | Yeni case-lər: itki, qat, `ceilRolls`, düzbucaqlı göz, smeta cəmi/endirim/ƏDV, yuvarlaqlaşdırma |
| `README.md` | Yeni funksiyalar, backup, PDF, DB sxemi qeydi |

### 6.3 Yeni resurslar

- `assets/fonts/Inter-Az-Subset.ttf` (və ya `NotoSans-Regular` alt çoxluğu) — PDF-də
  `ə/ı/ş/ğ/ç` üçün (bax R2). Ölçü hədəfi ≤ 60 KB.
- `res/drawable-nodpi/ic_whatsapp.png` (opsional, 24dp) — və ya yalnız mətn düyməsi.
- `res/values/strings.xml` əlavələri (qruplar):
  `tab_accounts`, `accounts_empty`, `search_hint`, `filter_all/beton/ceper/smeta`,
  `sort_date/amount/name`, `new_customer`, `customer_name/phone/address/note`,
  `save_estimate`, `estimate_title`, `estimate_date`, `duplicate`, `delete`,
  `delete_confirm`, `undo`, `edit`, `open`, `add_to_estimate`, `estimate_lines`,
  `subtotal`, `discount`, `discount_percent`, `discount_amount`, `vat`, `vat_rate`,
  `vat_inclusive`, `grand_total`, `rounding`, `price_book`, `price_add`, `pick_price`,
  `cat_wire/roll/labor/extra`, `company_profile`, `company_name/phone/address/tax_id`,
  `logo_pick`, `share_whatsapp`, `share_csv`, `share_pdf`, `share_text`, `call`,
  `backup`, `restore`, `export_json`, `import_json`, `err_number`, `err_negative`,
  `err_zero_wire`, `err_too_long`, `waste_pct`, `layers`, `fence_len`, `auto_rolls`,
  `cell_h`, `labor_per_m2`, `reset`, `reset_confirm`, `offer_no`, `page_x_of_y`.

### 6.4 Mərhələlər və sıra

**Mərhələ A (P0, 1-2 gün) — təməl**
1. `Money`, `Fmt`, `Validate` + `CalcTest` genişləndir → `./test.sh` yaşıl.
2. `Db` + `Models` + `Repo` (customer/estimate/item/price/company/draft).
3. `Prefs` düzəlişi (reset təhlükəsizliyi) + prefs → `price_item` bir dəfəlik miqrasiya.
4. `Ui` filtrlər və xəta göstərimi.
5. `MainActivity`: `onPause` draft, açılışda bərpa, "Sıfırla" düyməsi.

**Mərhələ B (P0, 2-3 gün) — ekranlar**
6. `buildHesablar()` + axtarış/filtr/sıralama.
7. Müştəri formu (dialoq/səhifə) + təkrar telefon yoxlaması.
8. "Hesabı saxla" axını + siyahıdan aç/redaktə/kopyala/sil/geri al.
9. `Share.java` + `SetkaProvider` + WhatsApp + manifest `queries`.
10. Qiymət sürətli seçimi (`Ui.dropdown`) və `Ayarlar → Qiymət siyahısı`.

**Mərhələ C (P1, 3-4 gün) — smeta**
11. Smeta ekranı: sətir CRUD, cəm/endirim/ƏDV/yuvarlaqlaşdırma (`CalcX.estimateTotals`).
12. Kalkulyatordan "Smeta-ya əlavə et" + `calc_json` ilə geri açma.
13. `Csv.java` + ixrac/paylaşım.
14. `PdfDoc.java` + `assets` fontu + `build.sh -A` + loqo.
15. `Ayarlar → Şirkət` (ad, telefon, VÖEN, loqo, alt mətn).

**Mərhələ D (P2, 3-5 gün)**
16. `Backup.java` JSON export/import (remap + migrasiya).
17. Foto, FTS, status/CRM, PDF şablonları.

**Hər mərhələnin sonunda zəruri yoxlama**
- `./test.sh` (düstur + pul arifmetikası)
- `./build.sh` (APK yığılır, imzalanır)
- Manual ssenari: `force-stop` → aç → draft bərpa; hesab saxla → sil → geri al;
  PDF aç → `ə/ı` hərfləri düzgün.
- `version.properties` `VERSION_CODE` artırılır, `version.json` yenilənir (mövcud
  özünüyeniləmə axını pozulmasın).

### 6.5 Miqrasiya qaydası (v1 → v2+)

`Db.onUpgrade(old, new)`: hər versiya üçün `switch` bloku, yalnız `ALTER TABLE ADD COLUMN`
və yeni cədvəl. Sütun silmə/tipləmə dəyişməsi yoxdur (köhnə `apk`-dan gələn istifadəçilər
üçün təhlükəsiz). `price_item` əvvəldən varsa toxunulmur.
`Prefs.prefsVersion` artıq DB sxemini idarə etmir (R1).

---

## 7. Risklər

| # | Risk | Təsir | Azaltma |
|---|---|---|---|
| R1 | `Prefs.resetValues` hər versiyada prefs-i silir (`MainActivity.java:57`) | Biznes datası itərdi | Biznes datasını yalnız SQLite-da saxla; `resetValues`-i yalnız `auto`/`prefs_version` ilə məhdudlaşdır; miqrasiyadan sonra prefs açarlarını sil |
| R2 | PDF-də Azərbaycan hərfləri: `ə` (U+0259), `ı` (U+0131) Latın-1-də yoxdur; `PdfDocument` standart şriftləri onları çəkməyə bilər | Sənəd oxunmaz/səhv | `assets/fonts`-də alt çoxluqlu TTF, `Paint.setTypeface(Typeface.createFromAsset(...))`; PDF-i telefonda vizual yoxla; fallback: seçilmiş mətni bitmap kimi çəkmək (APK böyüyür) |
| R3 | AndroidX yoxdur → `FileProvider`, `Snackbar`, `BottomSheet`, `RecyclerView`, `Room` yoxdur | Adi həllər işləməz | Öz `ContentProvider` (R4), `Dialog`/`ListView`, `LinearLayout` + `ScrollView`, əl ilə SQLite |
| R4 | `file://` URI paylaşımı API 24+ `FileUriExposedException` verir | CSV/PDF paylaşımı çökür | `SetkaProvider` + `FLAG_GRANT_READ_URI_PERMISSION` |
| R5 | Android 11+ paket görünürlüğü: `setPackage("com.whatsapp")`/`resolveActivity` nəticəsiz qalır | WhatsApp düyməsi işləmir | Manifest `<queries>` + `wa.me` fallback |
| R6 | `double` pul hesablamaları (indiki `Calc`) yığılma xətası | 1 qəpik fərq, müştəri etirazı | Yeni smeta qatında `long` qəpik; `Calc` fiziki kəmiyyət üçün qalır; `CalcX` çevirmə nöqtəsi |
| R7 | `Locale.getDefault()` rəqəm formatı cihazdan asılı (B6) | Fərqli görünüş, parse xətası | `Fmt`-də açıq simvollar; `Ui.num` `,`+`.` hər ikisini qəbul edir |
| R8 | Self-update: DB sxemi dəyişəndə köhnə APK-dan gələn quraşdırma | Migrasiya olmadan çöküş | `onUpgrade` additiv + `PRAGMA user_version`; hər buraxılışda `CalcTest` və migrasiya testi |
| R9 | `version.properties` / `version.json` unudulur | İstifadəçi köhnə versiyada qalır | Buraxılış yoxlama siyahısı (README-də artıq var), CI əvəzinə `build.sh`-a xəbərdarlıq sətri |
| R10 | APK ölçüsü (font + loqolar) | Yavaş endirmə, "neden böyük" | Font alt çoxluğu ≤ 60 KB, loqo 512px PNG, `res` sıxılması |
| R11 | Çoxlu ekran + tək `Activity` → geri düyməsi/state idarəsi | Yanlış naviqasiya, itən draft | Sadə `screenStack` (`ArrayList<Integer>`), `onBackPressed` override, hər ekran `onPause`-da öz draftını yazır |
| R12 | `aapt2 link` `-A` olmadan `assets` paketə düşmür (B12) | PDF fontu cihazda tapılmır | `build.sh` düzəlişi + `build.sh`-dan sonra `unzip -l dist/*.apk | grep assets` yoxlaması |
| R13 | Soft-delete + "Geri al" yaddaş/DB böyüməsi | DB şişir | 30 gündən sonra `deleted_at` sətirlərini təmizləyən `VACUUM`/`DELETE` (açılışda, fon thread) |
| R14 | İstifadəçi köhnə hesabları `Prefs`-də gözləyir (yoxdur, amma vərdiş) | "Qiymətlərim getdi" | Miqrasiya dialoqu: "Köhnə qiymətlər qiymət siyahısına köçürüldü" |

---

## 8. Qısa icra siyahısı (növbəti commit-lər üçün)

1. `Money/Fmt/Validate` + `CalcTest` (P0, təməl, 0 riskli).
2. `Db/Models/Repo` + `Prefs` təhlükəsizliyi.
3. `Ui` xəta göstərimi + `Prefs` draft (`onPause`).
4. `Hesablar` tab + müştəri + hesab saxla/aç/kopyala/sil.
5. `Share` + `SetkaProvider` + WhatsApp + manifest.
6. Qiymət siyahısı + sürətli seçim.
7. Smeta ekranı + `CalcX.estimateTotals` (endirim/ƏDV/yuvarlaqlaşdırma).
8. CSV → PDF (font + `-A`) → şirkət profili.
9. Backup/restore + status (P2).

Hər addımda: `./test.sh` → `./build.sh` → `VERSION_CODE++` → `version.json` →
`gh release create`. `src/` dəyişiklikləri yalnız bu sənəddə göstərilən fayllara
toxunmalı, `Updater.java`/`InstallReceiver.java` toxunulmaz qalmalıdır.
