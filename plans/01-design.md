# Setka Hesabı: Dizayn Sistemi və UI Yeniləmə Planı

- Repo: `/root/hesab` (commit `2bbcd53`, sürüm 2.0 / versionCode 11)
- Tarix: 2026-12-01
- Əhatə: yalnız dizayn və UI tətbiq planı. `src/` dəyişdirilməyib, build işə salınmayıb.
- Texniki məhdudiyyətlər: saf Java, Gradle yox, aapt2 + javac + d8, AndroidX yox, min API 26,
  `javac --release 8` (lambda var, `var`, `List.of`, switch-expression yox), UI tam proqramatik
  (`LinearLayout`, `FrameLayout`, `ScrollView`), resurslar yalnız `res/` altında.

---

## 1. Özet

1. Hazırkı UI funksionaldir, amma **dizayn tokeni yoxdur**: 14 fərqli `dp` dəyəri, 9 fərqli şrift
   ölçüsü, 7 inline rəng `MainActivity.java` daxilində, palitra `Ui.java`-da `static final int`
   kimi Java-ya kodlanıb. Nəticə: yalnız tünd rejim, cədvəl "Excel" kimi deyil, toxunma hədəfləri
   48dp-dən kiçik, animasiya və ripple yoxdur.
2. Plan 3 mərhələdə verilir:
   - **P0 (dizayn təməli):** rəng tokenləri + light/dark infrastrukturu, tipoqrafiya şkalası,
     spacing/radius şkalası, Excel cədvəlinin yenidən qurulması, 48dp toxunma hədəfləri.
   - **P1 (hiss):** input sahəsi spesifikasiyası, ripple və vəziyyət modelləri, tab keçidi,
     dəyər dəyişmə animasiyası, yekun sətri vurğusu, CSV paylaşma.
   - **P2 (cila):** fx düstur zolağı, sütun hərfləri, snackbar, empty state, görünüş ayarları,
     klaviatura/IME zənciri.
3. Ən böyük texniki tələ: `Ui.java`-dakı rənglər `static final int` olduğu üçün javac onları
   **compile-time inline** edir. Runtime temanı dəyişmək üçün onları `static int`-ə çevirib
   `Ui.init(Context)` ilə resurslardan doldurmaq lazımdır (bölmə 3.7).
4. Ən böyük UX riski dizaynla bağlı deyil: hər `VERSION_CODE` artımında `Prefs.resetValues`
   istifadəçinin qiymətlərini silir (`MainActivity.java:57-59`, `Prefs.java:36-42`). Dizayn
   dəyişikliyi sürüm bumpı tələb edərsə, bu davranış istifadəçini itirir. Bölmə 8.2.

---

## 2. Hazırkı vəziyyət

### 2.1 Fayl xəritəsi

| Fayl | Sətir | Rolu |
|---|---|---|
| `src/com/hzsetka/setka/MainActivity.java` | 731 | Bütün ekranlar, header, tablar, cədvəl, dialoqlar, yeniləmə axını |
| `src/com/hzsetka/setka/Ui.java` | 163 | Rəng sabitləri, `dp`, `box`, `card`, `field`, `tv`, formatlama |
| `src/com/hzsetka/setka/Calc.java` | 93 | Təmiz hesablama (UI-dan asılı deyil) |
| `src/com/hzsetka/setka/Prefs.java` | 43 | SharedPreferences |
| `src/com/hzsetka/setka/Updater.java` | 159 | `version.json`, APK endirmə |
| `res/values/styles.xml` | 11 | Tək tünd `AppTheme` |
| `res/values/colors.xml` | 3 | Yalnız `ic_launcher_bg` |
| `res/values/strings.xml` | 95 | 95 sətir, təxminən 12 istifadəsiz açar |

Quruluş: `buildRoot()` (sətir 97) → header + banner + `buildTabs()` (147) + `FrameLayout`
içində 3 ekran (`GONE`/`VISIBLE` ilə dəyişir, `showTab`, 175). Hər ekran öz `ScrollView`-udur.
Cədvəl iki metodla qurulur: `gridTable()` (621) başlıq, `gridRow()` (645) sətir.

### 2.2 Rəng auditi

Bütün palitra `Ui.java:21-28`-də kodlanıb, tək tünd rejim:

| Sabit | Dəyər | İstifadə |
|---|---|---|
| `BG` | `#0E1116` | Pəncərə, kök |
| `CARD` | `#171C23` | Kart fonu |
| `FIELD` | `#1F2630` | Input fonu, tab konteyneri |
| `TEXT` | `#F2F4F7` | Əsas mətn |
| `MUTED` | `#8B94A3` | İkinci dərəcəli mətn, etiketlər |
| `ACCENT` | `#FFB020` | Vurğu, aktiv tab, yekun |
| `LINE` | `#2B333E` | Haşiyə, ayırıcı |
| `GOOD` | `#4CD07D` | **Heç yerdə istifadə olunmur** (`grep` = 0) |

Ölçülmüş kontrast (WCAG 2.2 düsturu ilə hesablanıb):

| Cüt | Nisbət | Qiymət |
|---|---|---|
| `MUTED` / `FIELD` | 4.98 | normal mətn üçün keçir (4.5) |
| `MUTED` / `CARD` | 5.59 | keçir |
| `MUTED` / `BG` | 6.18 | keçir |
| `TEXT` / `CARD` | 15.54 | əla |
| `ACCENT` / `BG` | 10.34 | əla |
| `#12151A` (ink) / `ACCENT` | 10.00 | əla |
| `MUTED` / cədvəl başlığı `#232B36` | **4.67** | sərhəddə, 11.5sp üçün riskli |
| `ACCENT` / yekun sətri `#2A2418` | 8.42 | keçir |
| **`LINE` / `CARD`** | **1.34** | **uğursuz**, grid xətti praktiki görünmür |
| **`LINE` / `BG`** | **1.48** | **uğursuz** |
| **ghost düymə haşiyəsi** (`0x66FFB020` ≈ `#6E511A`) / `BG` | **2.57** | **uğursuz** (qeyri-mətn UI üçün 3.0 lazım) |

Nəticə: mətn oxunur, amma **cədvəl strukturu vizual olaraq yoxdur**. "Excel kimi" təəssürat
üçün grid ən azı ~2:1, input haşiyəsi ən azı 3:1 olmalıdır. Hazırkı 1.34 grid xətti ekranda
demək olar görünmür, cədvəl yalnız zolaqlı fona görə oxunur.

### 2.3 Tipoqrafiya auditi

`MainActivity.java` daxilində 9 fərqli ölçü: `11f, 11.5f, 12f, 12.5f, 13f, 13.5f, 14f, 15f, 19f`
(`Ui.java`-da əlavə `16f` input). Şkala yoxdur, `lineSpacing` yoxdur, `fontFamily` seçilmir,
`bold()` yalnız `Typeface.DEFAULT_BOLD` işlədir (`Ui.java:54-58`). Rəqəmlər proporsional şriftlə
yazılır, ona görə cədvəldə onluq vergülləri sütun boyu düzlənmir. Bölmə başlığı 11sp
(`Ui.java:130`) 12sp minimumundan kiçikdir.

### 2.4 Spacing və radius auditi

`MainActivity.java`-da 14 fərqli `dp`: 2, 4, 6, 7, 8, 9, 10, 11, 12, 14, 16, 20, 40, 42.
Sistem yoxdur: kart daxili boşluq 14 (`Ui.java:76`), kartlar arası 12 (`topMargin(12)`),
sətir arası 10, input daxili 12/9 (`Ui.java:90`). Radius: kart 18, tab konteyneri 14, input 12,
aktiv tab 10, banner 12, dialog 18. Beş fərqli radius, heç biri şkalada deyil.

Kölgə/elevation: **heç yerdə `setElevation` yoxdur** (`grep` = 0). Dərinlik yalnız 1dp haşiyə ilə
verilir, nəticədə bütün səthlər eyni müstəvidə görünür.

### 2.5 Toxunma hədəfləri (ölçülmüş)

| Element | Hesablama | Nəticə | Tələb |
|---|---|---|---|
| Tab (`MainActivity.java:165`) | 13sp (~17dp) + 9+9dp | **~35dp** | 48dp |
| Input sahəsi (`Ui.java:90`) | 16sp (~21dp) + 9+9dp | **~39dp** | 48dp |
| Əsas düymə (`MainActivity.java:679`) | 14sp (~19dp) + 11+11dp | **~41dp** | 48dp |
| Ghost düymə (`MainActivity.java:688`) | 13sp (~17dp) + 9+9dp | **~35dp** | 48dp |
| Yenilə `↻` (`MainActivity.java:119`) | 19sp (~25dp) + 7+7dp | **~39dp** | 48dp |
| GitHub linki (`MainActivity.java:462-463`) | 12sp (~16dp), padding yox | **~16dp** | 48dp |
| Switch sətri (445-452) | platform ölçüsü | ~48dp | keçir |

### 2.6 Cədvəl implementasiyası (Excel baxımından)

`gridTable()` (621-643) və `gridRow()` (645-673) 2 sütunlu sadə `LinearLayout`-dur:

- Xarici grid `setPadding(1, 1, 1, 1)` (624), daxili ayırıcı `rightMargin = 1` (637) və
  `topMargin = 1` (651). Bunlar **pikseldir, dp deyil**, yəni xxxhdpi ekranda 0.25dp kimi
  görünür, cihazdan cihaza qalınlıq dəyişir.
- Rənglər inline: başlıq `0xFF232B36` (628, 631), zolaq `0xFF171C23` / `0xFF1B222B` (647),
  yekun `0xFF2A2418` (647).
- Dəyər sütunu həmişə `bold` 13.5sp (661), yəni bütün sətirlər eyni vurğudadır, yekun sətri
  yalnız rənglə fərqlənir. Bu, əlçatanlıq baxımından "rəng tək siqnal" problemidir.
- Dəyər mətninə vahid də içindədir: `"12,00 m"` (`MainActivity.java:274-283`). Ona görə rəqəmlər
  sütun boyu düzlənmir, onluq vergülləri üst-üstə düşmür.
- Başlıq yalnız 2 sütundur: `Göstərici` / `Dəyər` (`strings.xml`). Vahid üçün ayrı sütun yoxdur.
- Yekun sətri cədvəlin sonunda adi sətirdir, `top` vurğu haşiyəsi yoxdur, "yekun" semantikası
  yalnız rənglə verilir.
- Sətir hündürlüyü ~35dp (12.5sp + 9+9dp), sıxlıq aşağı, `long press` ilə kopyalama yoxdur.

### 2.7 Konkret problemlər (fayl:sətir, prioritet)

**P0 (düzəlməsə, "müasir/Excel" hədəfi alınmır)**

1. `Ui.java:21-28` palitra Java-ya kodlanıb və `static final` olduğu üçün tema dəyişmir.
2. `res/values/styles.xml:1-11` yalnız tünd tema var, `values-night` yoxdur, `forceDarkAllowed=false`,
   status/naviqasiya rəngləri burada təkrarlanır (`#0E1116` sətir 2-4), `Ui.BG` ilə iki mənbə.
3. `Ui.java:73-79` kart radius 18, padding 14, elevation yox. `Ui.java:81-93` input 39dp,
   focus/error vəziyyəti yox, `setBackground` ilə statik `GradientDrawable` qoyulur.
4. `MainActivity.java:621-673` cədvəl piksellə qurulub, grid 1.34:1, zolaq və yekun rəngləri
   inline, rəqəm düzülüşü yoxdur, monospace yoxdur, vahid sütunu yoxdur.
5. `MainActivity.java:165, 679, 688, 119, 463` toxunma hədəfləri 35-41dp (cədvəl 2.5).
6. `MainActivity.java:179` aktiv tab mətn rəngi inline `0xFF12151A`, fon hər keçiddə yenidən
   qurulur, ripple və keçid animasiyası yoxdur.
7. `MainActivity.java:154-155, 637, 667, 705-707` `leftMargin`/`rightMargin` istifadə olunur,
   `supportsRtl="true"` (manifest 20) ilə ziddiyyət, RTL-də boşluqlar tərs düşür.
8. `MainActivity.java:628, 631, 647, 687` inline rənglər `Ui` palitrasından yan keçir, gələcək
   tema dəyişikliyində light rejimdə qara sətirlər qalacaq.

**P1**

9. `Ui.java:114-126` `NumberFormat.getNumberInstance(Locale.getDefault())` istifadə edir. Cihaz
   `en-*` lokalındadırsa göstəriş `1,234.56` olur, halbuki `Ui.num` yalnız vergülü nöqtəyə
   çevirir (`Ui.java:105`), nəticədə istifadəçi göstərilən dəyəri geri yazanda `parseDouble`
   uğursuz olur və səssizcə `def` (0) qaytarılır.
10. `Ui.java:121-126` `money()` 0 onluq, amma `MainActivity.java:280, 409` kursu `Ui.n(...,2)` ilə
    göstərir. Eyni cədvəldə iki fərqli dəqiqlik.
11. `MainActivity.java:264-297` hər klaviatura vuruşunda `recalcBeton` işləyir və `Prefs.setF`
    yazır (271-272, 399-401). Hər simvol üçün disk yazısı və bütün cədvəlin yenidən formatlanması.
12. `MainActivity.java:616` alt başlıq 12sp, `Ui.java:130` bölmə 11sp, `MainActivity.java:628`
    cədvəl başlığı 11.5sp. 12sp-dən kiçik məzmun mətnləri var.
13. `MainActivity.java:252-254, 377-379` düstur mətni 11sp, uzun, `MUTED`, heç bir vurğu yoxdur.
14. `MainActivity.java:367` etiket `getString(per_m2) + " (" + kg + ")"` ilə yığılır, lokalizasiya
    və oxunaqlılıq üçün yanlış yanaşma.
15. `MainActivity.java:550, 571-578` dialoq kartı radius 18-dir, amma pəncərə fonu şəffaf
    edilmir, bəzi OEM-lərdə künclərdə düzbucaqlı fon görünür.
16. `MainActivity.java:445-452` platform `Switch` tünd kart içində platform rəngləri ilə gəlir,
    brend palitrasına uyğun deyil.
17. `MainActivity.java:126-138` banner `0x1AFFB020` / `0x55FFB020` inline, hündürlük animasiyası
    yoxdur, `GONE`/`VISIBLE` sıçrayışla dəyişir.
18. `Ui.java:103-112` natamam/mənfi giriş səssizcə 0 kimi qəbul olunur, istifadəçiyə xəbər
    verilmir. Maliyyət hesablayıcısında səhv nəticə riski.

**P2**

19. `strings.xml`-də istifadəsiz açarlar: `width_m, length_m, layers, waste, sec_mesh, spacing,
    wire` (qismən), `price_kg, cell_h, cost, note_panel, update_notes, retry` (`grep` = 0).
20. `MainActivity.java:474-476` boş sətirlər, təmizlik.
21. `Ui.java:28` istifadə olunmayan `GOOD`.
22. `MainActivity.java:116-121` `↻` Unicode qlifi şriftdən asılıdır, `contentDescription` yoxdur,
    fırlanma animasiyası yoxdur.
23. `MainActivity.java:693-702` paylaşma yalnız düz mətn göndərir, Excel/CSV ixracı yoxdur.
24. Bütün `ImageView`/`TextView` işarələrində `contentDescription` və `setLabelFor` yoxdur.
25. `MainActivity.java` heç bir `onSaveInstanceState` yoxdur, proses ölümündə bütün girişlər itir.

---

## 3. Dizayn sistemi

### 3.1 Prinsiplər

1. **Cədvəl birinci dərəcəli vətəndaşdır.** Nəticə bloku cədvəl kimi oxunur: başlıq, grid,
   zolaq, sağa düzülmüş mono rəqəm, vurğulu yekun sətri.
2. **Səthlər düz, struktur haşiyə ilə.** Excel düz səthlidir. Kölgə yalnız üzən qatlarda
   (dialog, snackbar, sticky başlıq). Kartlar 1dp haşiyə + 16dp radius.
3. **Rəqəm tipografiyası ayrıdır.** Bütün ədədi dəyərlər monospace, sağa düzülü, sabit onluq
   sayı ilə.
4. **Vahid 4/8/12/16 şkalası.** 2, 6, 7, 9, 10, 11, 14, 18, 42 kimi dəyərlər yoxdur.
5. **Hər vəziyyət görünür.** default / pressed / focused / error / selected / disabled üçün
   ayrı vizual dil.
6. **Rəng tək siqnal deyil.** Yekun sətri həm qalın, həm üst haşiyəli, həm "YEKUN" etiketli olur.
7. **48dp toxunma, 12sp minimum mətn.** Kiçik ölçü yalnız böyük hərfli bölmə başlığında.

### 3.2 Rəng tokenləri

Semantik adlar (kodda istifadə olunacaq), tünd və işıqlı dəyərlər. Kontrast nisbətləri
hesablanıb, mötərizədə verilir.

| Token | Tünd | İşıqlı | İstifadə |
|---|---|---|---|
| `bg` | `#0F1319` | `#F5F7FA` | Pəncərə fonu |
| `surface` | `#171D25` | `#FFFFFF` | Kart, cədvəl fonu |
| `surfaceAlt` | `#1B222B` | `#F7F9FC` | Zolaqlı sətir, input fonu |
| `surfaceHeader` | `#222C38` | `#EDF1F6` | Cədvəl başlığı |
| `field` | `#1B232D` | `#FFFFFF` | Input fonu |
| `fieldBorder` | `#66788F` (3.37) | `#7C8A9E` (3.51) | Input haşiyəsi (3:1 keçir) |
| `grid` | `#4A566B` (2.29) | `#B9C2CE` (1.80) | Cədvəl grid xətti |
| `border` | `#2C3642` | `#D6DDE6` | Kart haşiyəsi (struktur) |
| `text` | `#EEF2F7` | `#111827` | Əsas mətn (15.5 / 17.7) |
| `muted` | `#9AA7BA` (6.95) | `#5C6675` (5.81) | İkinci mətn, etiket |
| `accent` | `#FFB020` | `#F5A524` | Doldurma, aktiv tab, fokus |
| `accentText` | `#FFC65C` (9.4 səthdə) | `#8A5A00` (5.93) | Vurğu mətni |
| `accentSoft` | `#2A2113` | `#FFF4E0` | Yekun sətri fonu |
| `ink` | `#10141A` | `#171206` | Accent üzərində mətn (10.0) |
| `good` | `#3DD68C` (9.93) | `#087443` (5.85) | Müsbət (gələcək) |
| `danger` | `#E5484D` (4.76) | `#B42318` (6.57) | Xəta, sil |
| `scrim` | `#000000` @ 48% | `#0B1220` @ 40% | Dialog arxası |

Qeyd: grid 3:1-ə çatmır, bu qəsdəndir, Excel-in özü də ~1.6:1 istifadə edir. Strukturu
rəqəm düzülüşü və zolaq daşıyır, grid yalnız köməkçidir. Input haşiyəsi və fokus halqası
isə mütləq 3:1-dən yuxarıdır, çünki onlar funksional sərhəddir.

`accent` iki rolda işlənir (doldurma və mətn). Tünddə `#FFB020` hər ikisi üçün keçir (10.34).
İşıqlıda doldurma `#F5A524`, mətn isə `#8A5A00` olmalıdır, çünki `#F5A524` ağ üzərində mətn
kimi 2:1-ə düşür.

Fayl strukturu (aapt2 `values-night`-i avtomatik kompilyasiya edir, `build.sh` dəyişmir):

```
res/values/colors.xml        -> bütün tokenlər, işıqlı dəyərlər
res/values-night/colors.xml  -> eyni adlar, tünd dəyərlər
res/values/styles.xml        -> AppTheme (işıqlı)
res/values-night/styles.xml  -> AppTheme (tünd)
```

`Ui.init(Context)` rəngləri `c.getColor(R.color.bg)` ilə oxuyur. Bu, `styles.xml`-dəki
status bar rənginin də tək mənbədən gəlməsini təmin edir.

### 3.3 Tipoqrafiya şkalası

| Token | Ölçü | Çəki | Line height | Letter spacing | İstifadə |
|---|---|---|---|---|---|
| `display` | 28sp | bold, mono | 1.15 | -0.01 | Yekun qiymət (hero) |
| `h1` | 20sp | bold | 1.25 | 0 | App adı |
| `h2` | 16sp | bold | 1.3 | 0 | Kart başlığı, dialog başlığı |
| `body` | 14sp | regular | 1.45 | 0 | İzah, haqqında |
| `label` | 13sp | medium/bold | 1.3 | 0 | Input etiketi, cədvəl etiketi |
| `caption` | 12sp | regular | 1.35 | 0.01 | Köməkçi mətn, düstur |
| `micro` | 12sp | bold, CAPS | 1.2 | 0.06 | Bölmə başlığı |
| `monoValue` | 14sp | mono regular | 1.2 | 0 | Cədvəl dəyəri |
| `monoTotal` | 16sp | mono bold | 1.2 | 0 | Yekun sətir dəyəri |
| `monoPrice` | 28sp | mono bold | 1.15 | -0.01 | Yekun qiymət hero |

Qaydalar:
- Məzmun mətni heç vaxt 12sp-dən kiçik olmur. `micro` yalnız qısa, böyük hərfli başlıqdır.
- Bütün ölçülər `sp`-dir, `dp` deyil (font scale dəstəyi).
- `lineSpacingExtra = dp(2)` cədvəl xaricindəki mətn bloklarında.
- Rəqəmlər üçün `Typeface.MONOSPACE` (`Ui.mono()`). Android-də həmişə mövcuddur, genişlik
  sabitdir, onluq vergülləri sütun boyu düzlənir.
- `Ui.java`-da köməkçilər: `h1()`, `h2()`, `body()`, `label()`, `caption()`, `micro()`,
  `mono(s, size, color, bold)`.

### 3.4 Spacing şkalası

Yalnız bu dəyərlər: **4, 8, 12, 16, 24, 32**. İstisna: 1dp haşiyə, 2dp yekun üst xətti,
48dp toxunma hədəfi.

| Kontekst | Dəyər |
|---|---|
| Ekran kənarı | 16 |
| Kart daxili padding | 16 |
| Kartlar arası | 12 |
| Bölmə başlığından sonra | 12 |
| Input sətirləri arası | 12 |
| Etiket ilə input arası | 6 |
| Cədvəl hücrəsi H / V | 12 / 10 |
| Header hündürlüyü | 56 |
| Tab / düymə hündürlüyü | 48 |
| Səhifə alt boşluq | 24 + nav bar inset |

### 3.5 Radius şkalası

| Token | Dəyər | İstifadə |
|---|---|---|
| `rChip` | 8 | Kiçik etiket, sütun hərfi |
| `rField` | 10 | Input, kiçik düymə |
| `rButton` | 12 | Əsas düymə |
| `rCard` | 16 | Kart, cədvəl konteyneri |
| `rDialog` | 20 | Dialog, snackbar |
| `rPill` | 999 | Segmented konteyner, filtr çipi |

Hazırkı 18 / 14 / 12 / 10 qarışığı əvəz olunur. Cədvəl daxilində heç bir radius yoxdur (0),
Excel sərtliyi.

### 3.6 Kölgə və elevation

| Element | elevation | Əlavə |
|---|---|---|
| Kart | 0 | 1dp `border`, radius 16 |
| Segmented konteyner | 0 | 1dp `border`, dolğun `surfaceAlt` |
| Sticky başlıq (P2) | 2dp | alt 1dp `grid` |
| Dialog | 24dp | `scrim` arxa fon, şəffaf pəncərə |
| Snackbar | 8dp | radius 12 |
| Banner | 0 | `accentSoft` + 1dp `accent` @ 40% |

Tünd rejimdə kölgə zəif görünür, ona görə dərinlik `surface` (fon) → `surfaceAlt` (daxili)
işıqlıq fərqi ilə verilir. Kölgə üçün əl ilə `Drawable` çəkmək lazım deyil, `View.setElevation`
(API 21+) `GradientDrawable` outline-ı ilə işləyir.

### 3.7 Dark / light rejim mexanizmi

**Kritik texniki detal.** `Ui.java:21-28`-dəki sabitlər `static final int`-dir, javac onları
istifadə nöqtələrinə **inline** edir, yəni runtime-da dəyişmək mümkün deyil. İki yol var:

**Yol A (P0, minimal diff, tövsiyə olunur).** `final` sözünü sil, `init` əlavə et:

```java
// Ui.java
static int BG, SURFACE, SURFACE_ALT, SURFACE_HEADER, FIELD, FIELD_BORDER,
           GRID, BORDER, TEXT, MUTED, ACCENT, ACCENT_TEXT, ACCENT_SOFT,
           INK, GOOD, DANGER, LINE;

static void init(Context c) {
    BG            = c.getColor(R.color.bg);
    SURFACE       = c.getColor(R.color.surface);
    SURFACE_ALT   = c.getColor(R.color.surface_alt);
    SURFACE_HEADER= c.getColor(R.color.surface_header);
    FIELD         = c.getColor(R.color.field);
    FIELD_BORDER  = c.getColor(R.color.field_border);
    GRID          = c.getColor(R.color.grid);
    BORDER        = c.getColor(R.color.border);
    TEXT          = c.getColor(R.color.text);
    MUTED         = c.getColor(R.color.muted);
    ACCENT        = c.getColor(R.color.accent);
    ACCENT_TEXT   = c.getColor(R.color.accent_text);
    ACCENT_SOFT   = c.getColor(R.color.accent_soft);
    INK           = c.getColor(R.color.ink);
    GOOD          = c.getColor(R.color.good);
    DANGER        = c.getColor(R.color.danger);
    LINE          = GRID;      // köhnə ad, keçid dövrü üçün
}
```

`Ui.init(this)` `onCreate`-in əvvəlində, `buildBeton()`-dan əvvəl çağırılır. Kölgə/ölçü
sabitləri dəyişmir, yalnız rənglər. Bu yolla `MainActivity.java`-da `Ui.BG` kimi 40+ istifadə
toxunulmadan işləyir, yalnız inline rənglər (bölmə 2.7, bənd 8) tokenlə əvəz olunur.

**Yol B (P1, təmiz).** `Theme` obyekti: `Theme.of(context)` hər çağırışda cari rejimi qaytarır,
`Ui` metodları `Theme t` parametri alır. Daha çox diff, amma test edilə bilən və gələcəkdə
çoxlu tema üçün hazır. P0-da A, P1-də B-yə keçid tövsiyə olunur.

**Rejim seçimi.**
- Default: sistem (`Configuration.UI_MODE_NIGHT_MASK`).
- Ayarlar ekranında üçlü seçim: `Sistem / Açıq / Tünd`. Saxlanır `Prefs`-də (`theme` = `0/1/2`).
- `AppTheme` iki variantda (`values`, `values-night`) eyni adla olur, sistem dəyişəndə Android
  resursları avtomatik dəyişir.
- **Manifest düzəlişi:** `android:configChanges`-dən `uiMode` çıxarılmalıdır
  (`AndroidManifest.xml:26`), əks halda sistem teması dəyişəndə Activity yenidən qurulmur və
  rənglər köhnə qalır. Amma yenidən qurulma bütün girişləri sıfırlayır, ona görə P0-da
  `onSaveInstanceState` ilə girişlərin saxlanması şərtdir (bölmə 7.3).
- İstifadəçi əl ilə tema dəyişəndə: `recreate()` çağırılır, `onSaveInstanceState` bərpa edir.

### 3.8 Vəziyyət modeli

| Vəziyyət | Vizual |
|---|---|
| default (kart) | `surface`, 1dp `border`, radius 16 |
| default (input) | `field`, 1dp `fieldBorder`, radius 10 |
| pressed | `RippleDrawable` (`accent` @ 16%), məzmun `GradientDrawable` maskası ilə, scale 0.98 |
| focused (input) | haşiyə 2dp `accent`, etiket `accentText`, 120ms rəng keçidi |
| selected (tab) | `accent` doldurma, `ink` mətn, bold, hərəkətli indikator |
| disabled | `surface`, mətn `muted` @ 50%, toxunma söndürülür |
| error (input) | haşiyə 2dp `danger`, altında 12sp `danger` izah |
| zebra | cüt sətir `surface`, tək sətir `surfaceAlt` |
| total | `accentSoft`, üst 2dp `accent`, `monoTotal` |

Ripple köməkçisi (`Ui.java`-ya əlavə, AndroidX lazım deyil):

```java
static Drawable rippleButton(Context c, int fill, float radiusDp,
                             int stroke, int rippleArgb) {
    GradientDrawable body = box(c, fill, radiusDp, stroke);
    GradientDrawable mask = new GradientDrawable();
    mask.setShape(GradientDrawable.RECTANGLE);
    mask.setColor(0xFFFFFFFF);
    mask.setCornerRadius(dp(c, radiusDp));
    return new RippleDrawable(ColorStateList.valueOf(rippleArgb), body, mask);
}
```

Diqqət: `TextView.setBackground` ilə ripple qoyanda aktiv tab kimi "dolu" vəziyyətlərdə də
mask saxlanmalıdır, əks halda ripple düzbucaqlı kimi daşır. `showTab` (MainActivity:175-184)
hər dəfə yeni `Drawable` qurur, bu da pressed vəziyyətini itirir. Yeni yanaşmada hər tab üçün
bir dəfə `StateListDrawable` və ya `RippleDrawable` qurulur, sonra yalnız
`setSelected(true/false)` çağırılır və `drawable.setState(...)` ilə rəng dəyişir.

### 3.9 İkonografiya

Hazırda yalnız launcher ikonu var, UI-da `↻` Unicode qlifi işlənir (`MainActivity.java:116`).
Plan:
- `res/drawable/ic_refresh.xml`, `ic_share.xml`, `ic_copy.xml`, `ic_check.xml`,
  `ic_info.xml` VectorDrawable kimi əlavə olunur (API 21+ native dəstək, AndroidX lazım deyil).
- `Ui.icon(Context, @DrawableRes int, int tint)` köməkçisi `ImageView` qurur, 24dp ölçü,
  48dp toxunma sahəsi.
- Bütün ikon düymələri `setContentDescription(...)` alır, dekorativ ikonlar
  `setImportantForAccessibility(NO)`.
- `↻` qlifi saxlanılmır, çünki şriftdən asılıdır və TalkBack onu "saat yönü" kimi oxuyur.

### 3.10 Rəqəm və dil formatı

- `Locale` sabitləşdirilir: `new Locale("az", "AZ")` və ya formatlama üçün `Locale.US`
  istifadə edib ayırıcıları əl ilə dəyişmək. `Locale.getDefault()` istifadə edilmir.
- Göstəriş qaydası: minlik ayırıcı boşluq (`1 245,60`), onluq vergül. `DecimalFormat`
  `DecimalFormatSymbols` ilə qurulur: `groupingSeparator = '\u00A0'`, `decimalSeparator = ','`.
- Dəqiqlik: pul həmişə 2 onluq, çəki 2-3, metr 2, ədəd 0. Bir cədvəldə sabit.
- Giriş parseri (`Ui.num`) həm `,`, həm `.`, həm boşluq, həm `'` ayırıcısını qəbul edir və
  minlik ayırıcılarını təmizləyir. Natamam giriş üçün `Double` əvəzinə `null` qaytaran
  `parseOrNull` əlavə olunur, xəta vəziyyəti üçün.
- Vahidlər dəyər mətninə yapışdırılmır, ayrı sütuna və ya input-un sağ ucundakı suffix-ə
  çıxarılır.

---

## 4. Ekran planları

### 4.1 Karkas

```text
┌────────────────────────────────────────────┐
│  [icon]  Setka Hesabı              [↻ 48]  │  header 56dp, bg
│          Metraj və qiymət                  │
├────────────────────────────────────────────┤
│  ┌ Beton ─┬─ Çeper ─┬─ Ayarlar ─┐          │  segmented 48dp, radius 999
│  └────────┴─────────┴───────────┘          │  (accent indikator hərəkətli)
├────────────────────────────────────────────┤
│  Armatur tor (beton setka)                 │  caption 12sp, muted
│  ┌──────────────────────────────────────┐  │
│  │ ARMATUR                              │  │
│  │ Uzun atma sayı     Qısa atma sayı    │  │
│  │ [      4      ]    [     12      ]   │  │  52dp input, mono, sağa
│  │ Setkanın uzunu     Setkanın eni      │  │
│  │ [    3,00   m ]    [   0,75   m ]    │  │  suffix vahid
│  └──────────────────────────────────────┘  │
│  ...                                       │
│  ┌──────────────────────────────────────┐  │
│  │ NƏTİCƏ              [Paylaş] [Kopyala]│ │
│  │ Göstərici   Dəyər           Vahid    │  │  başlıq 40dp
│  │ Uzun atmalar           12,00    m    │  │  sətir 40dp
│  │ Qısa atmalar           36,00    m    │  │
│  │ ...                                  │  │
│  │ YEKUN QİYMƏT        1 245,60    ₼    │  │  2dp accent üst xətt, 48dp
│  └──────────────────────────────────────┘  │
│  Çəki = cəmi metr × 0,00617 × məftil²      │  caption 12sp
└────────────────────────────────────────────┘
```

Dəyişikliklər:
- Header `56dp` sabit hündürlük, `padding 16`, app adı `h1 20sp`, alt başlıq `caption 12sp`.
  Sağda 48x48 `↻` ikon düyməsi, `contentDescription`.
- Banner header-in altında, tam en, radius 12, `accentSoft`, 1dp `accent@40`, hündürlük
  animasiyası ilə açılır.
- Segmented nav header-in içində yox, onun altında ayrı zolaq kimi, 16dp yan boşluq,
  48dp hündürlük, `surfaceAlt` fon, 1dp `border`, radius 999. Aktiv seqment `accent` + `ink`.
- Kontent 16dp yan, 16dp üst, 24dp alt (nav bar inset əlavə).
- Heç bir ekran `padding`-i 40dp alt boşluqla bitmir, `clipToPadding=false` ilə scroll
  indicator düzgün görünür.

### 4.2 Naviqasiya qərarı: tab, bottom bar, yoxsa segmented?

Variantlar:

| Variant | Üstünlük | Çatışmazlıq |
|---|---|---|
| Üst segmented (təklif) | 3 bölmə, 0 əlavə hündürlük, klaviatura ilə yaxşı | kiçik hədəf riski |
| Bottom navigation | standart, 48dp+ rahat | 56-80dp hündürlüyü cədvəldən alır, klaviatura açılanda konflikt |
| Tab bar (klasik) | tanış | Material görünmür, indikator xətti köhnə |

**Təklif:** üst sticky segmented control, 48dp hündürlük, hər seqment ən azı 48dp enində,
hərəkətli `accent` indikator (P1 animasiya). Səbəb: 3 bölmədir, cədvəl ekranı maksimum
şaquli sahə istəyir, bottom bar 64dp itirərdi. Gələcəkdə 4+ bölmə olsa bottom bar-a keçid
asan olacaq, çünki naviqasiya `showTab(int)` API-si saxlanılır.

Əlçatanlıq: seqmentlər `TextView` deyil, `View` + `contentDescription` + `setSelected` +
`AccessibilityDelegate` ilə `Tab` rolu verilir. `selected` vəziyyəti TalkBack-ə bildirilir.

### 4.3 Beton ekranı

Bloklar sırası:

1. `subtitle` → `caption` 12sp, muted, 0-4dp.
2. Kart "ARMATUR": 2 sütunlu input cədvəli, `Uzun atma sayı`, `Qısa atma sayı`,
   `Setkanın uzunu (m)`, `Setkanın eni (m)`. Inputlar mono, sağa düzülü, suffix `m`/`ədəd`.
3. Kart "QİYMƏT VƏ XƏRC": `Məftil (mm)`, `Məftil qiyməti (₼/kq)`, `Usta pulu (₼)`.
4. Kart "NƏTİCƏ": başlıq sətri + 3 sütunlu Excel cədvəli + yekun sətri + formula caption
   + paylaş/kopyala düymələri.
5. Düstur mətni (`formula_beton`) `caption` 12sp, `lineSpacingExtra 2dp`, kart altında
   yox, cədvəlin bilavasitə altında 12dp boşluqla.

Məntiq qorunur: `Calc.beton` dəyişmir, yalnız nəticə sətirləri yeni cədvəl API-si ilə qurulur.
`MainActivity.java:241-250` -dəki 10 `gridRow` çağırışı `Table.row(...)` zəncirinə çevrilir.

### 4.4 Çeper ekranı

1. Kart "GÖZ ÖLÇÜSÜ": `Göz (sm)`, `Məftil qalınlığı (mm)`, `Tor hündürlüyü (m)`,
   `Tor uzunluğu (m)`, `Top sayı`.
2. Kart "QİYMƏT VƏ XƏRC": `Məftil qiyməti (₼/kq)`, `Usta pulu (₼)`, `Əlavə xərc (₼)`,
   `Top çəkisi (kq, məlumdursa)`, `Qeyd` (mətn, tam en, 52dp).
3. Kart "NƏTİCƏ": eyni 3 sütunlu cədvəl, 10 sətir + yekun. `1 m² (kq)` etiketi
   `strings.xml`-də ayrı açar kimi saxlanılır (`kg_per_m2_unit`), kodda yığılmır.
4. Qeyd daxil edilibsə, yekun sətrindən sonra `caption` sətir kimi göstərilir.

Diqqət: `MainActivity.java:367` etiketi `per_m2 + " (" + kg + ")"` ilə qurur. Yeni açarla
`1 m² üçün çəki (kq)` kimi tək sətir olur.

### 4.5 Ayarlar ekranı

1. Kart "GÖRÜNÜŞ" (P2): üçlü segmented `Sistem / Açıq / Tünd`, seçim `Prefs`-də.
   Yalnız sistem rejimi işləyirsə bu kart P1-də görünməyə bilər.
2. Kart "YENİLƏMƏ": versiya sətri (13sp mono), `Açılışda yoxla` sətri 48dp toxunma ilə
   öz custom toggle-ı (platform `Switch` yerinə), `Yeniləməni yoxla` düyməsi 48dp.
3. Kart "HAQQINDA": app adı, izah 14sp, GitHub linki 48dp hündürlük, 12dp yan padding,
   `accentText`, altında `caption` "versiya 2.x".

Platform `Switch` dəyişdirilir, çünki tünd kart içində onun track/thumb rəngləri platform
temasından gəlir və light/dark keçidində uyğunsuz görünür. Alternativ: `Switch`-ə
`setThumbTintList` / `setTrackTintList` (API 23+) ilə token rəngləri vermək, daha az kod.

### 4.6 Excel cədvəli spesifikasiyası

**Sütunlar (3):**

| # | Sütun | En (weight) | Düzülüş | Şrift |
|---|---|---|---|---|
| 1 | Göstərici | 0.46 | start | `label` 13sp, `muted` (total: `text` bold) |
| 2 | Dəyər | 0.36 | end | `monoValue` 14sp, `text` (total: `monoTotal` 16sp, `accentText`) |
| 3 | Vahid | 0.18 | start, 8dp sol | `caption` 12sp, `muted` |

**Başlıq sətri:** 40dp min hündürlük, `surfaceHeader`, alt 1dp `grid`, `micro` 12sp bold,
`letterSpacing 0.06`, `muted`, hücrə padding 12/8. Başlıq `setAccessibilityHeading(true)` yalnız
API 28+ üçün `Build.VERSION` yoxlaması ilə.

**Adi sətir:** min hündürlük 40dp (fixed height deyil, font scale üçün), padding 12/10,
fon `surface` / `surfaceAlt` (zolaq), aralarında 1dp `grid` (hər sətrin `topMargin`-i deyil,
konteynerin `divider`-i). Sətir `RippleDrawable` ilə basıla bilər, `long press` → kopyala.

**Yekun sətri:** min hündürlük 48dp, fon `accentSoft`, **üst 2dp `accent` xətti**,
etiket `text` bold + `YEKUN` mikro çipi, dəyər `monoTotal` `accentText`, vahid sütunu
`accentText` 12sp. Rəng tək siqnal deyil: qalın şrift + üst xətt + "YEKUN" sözü.

**Grid qaydası:** xarici konteyner 1dp `grid` padding, sətirlər arası 1dp `grid`. Piksel yox,
`dp(1)`. Yüksək sıxlıqda `Math.max(1, dp(1))` istifadə edilir. Daxili şaquli ayırıcı yoxdur
(3 sütunda lazım deyil, Excel də şaquli xətti yumşaq saxlayır), yalnız başlıqda sütun
ayırıcısı 1dp `grid`.

**Rəqəm düzülüşü:** bütün dəyərlər `Gravity.END | CENTER_VERTICAL`, mono şrift, minlik
boşluq, sabit onluq. Vahid ayrı sütunda, `Gravity.START`, `paddingStart 8`.

**Sətir məzmunu (beton):**

| Göstərici | Dəyər | Vahid |
|---|---|---|
| Uzun atmalar | 12,00 | m |
| Qısa atmalar | 36,00 | m |
| Cəmi məftil | 48,00 | m |
| Sahə | 2,25 | m² |
| 1 m² çəki | 1,234 | kq |
| Çəki | 2,776 | kq |
| Məftil qiyməti | 1,65 | ₼/kq |
| Məftil xərci | 4,58 | ₼ |
| Usta pulu | 2,25 | ₼ |
| **YEKUN QİYMƏT** | **6,83** | **₼** |

**Kopyalama:** `long press` sətirdə → clipboard `"Uzun atmalar: 12,00 m"`, həptic
`HapticFeedbackConstants.LONG_PRESS`, kiçik toast. Bütün cədvəl üçün "Kopyala" düyməsi
`Göstərici\tDəyər\tVahid` TSV formatında kopyalayır, Excel-ə birbaşa yapışdırıla bilər.

**Opsional (P2) sütun hərfləri:** başlıq sətrinin üstündə 20dp hündürlükdə `A B C` mikro
çipləri, `surfaceAlt` fon, `muted` 10sp. Yalnız "Excel görünüşü" ayarı açıqsa göstərilir.

**Opsional (P2) fx zolağı:** naviqasiya ilə cədvəl arasında 36dp zolaq, `fx` mikro etiketi +
cari hesablamanın düsturu mono 12sp. Tab dəyişdikcə mətn dəyişir (`formula_beton`,
`formula_note`).

### 4.7 Input sahəsi spesifikasiyası

```text
Etiket (12sp, muted)                      ← 6dp
┌───────────────────────────────┬──────┐
│              0,75             │  m   │  ← 52dp, radius 10, mono 16sp sağa
└───────────────────────────────┴──────┘
```

- Hündürlük `minHeight 52dp`, `gravity END|CENTER_VERTICAL`, padding H 12.
- Fon `field`, haşiyə 1dp `fieldBorder`, radius 10. Fokusda 2dp `accent`.
- Mətn `mono` 16sp, `text`, hint `muted` 16sp.
- Vahid suffix ayrı `TextView` (`caption 12sp`, `muted`), input-un sağında 12dp padding.
  Bu, `"3,00 m"` kimi mətn daxilində vahid daşımağı aradan qaldırır.
- `setInputType(NUMBER | NUMBER_FLAG_DECIMAL)`, `setKeyListener(DigitsKeyListener.getInstance("0123456789.,"))`
  (`Ui.java:87` düzəlişi), `imeOptions NEXT/DONE` zənciri səhifə sırası ilə.
- `InputFilter.LengthFilter(9)`.
- Etiket `setLabelFor(edit.getId())`, `id = View.generateViewId()`.
- Xəta halı: `fieldBorder` → `danger`, altında 12sp `danger` mətn ("Rəqəm daxil edin").
  Yalnız input boş deyilsə və parse alınmırsa göstərilir.
- `setSelectAllOnFocus(false)`, kursor sağa düzülüşlə.
- `TextWatcher` `Ui.watch` saxlanılır, amma `recalc` debounce edilir (bölmə 5.4).

### 4.8 Nəticə bloku

İki variant, biri seçilməlidir:

**Variant A (təklif): cədvəlin özü hero-dur.** Yekun sətri 48dp, `monoTotal` 16sp. Əlavə
"hero kart" yoxdur, çünki ekran hündürlüyü məhduddur və yekun iki dəfə göstərmək təkrar olar.

**Variant B (P2): yekun kart.** Cədvəlin üstündə `display 28sp` mono yekun qiymət, altında
3 kiçik "chip": məftil, usta, əlavə. Cədvəlin yekun sətri bu halda ləğv olunur. Yalnız
cədvəl sətirləri azaldılsa (≤6) məna kəsb edir.

Tövsiyə: A. B variantı yalnız "sadə görünüş" ayarı ilə P2-də əlavə oluna bilər.

**Paylaşma zolağı:** cədvəlin altında 12dp boşluqla iki ghost düymə, hündürlüyü 48dp,
`[Paylaş] [Kopyala]`, `accentText`, 1dp `accent@40` haşiyə (kontrast üçün 40% yerinə
`accentText` @ 60%). P1: üçüncü `[CSV]` düyməsi.

### 4.9 Empty / zero state

Hal-hazırda default dəyərlər var (`"4"`, `"12"`, `"3"`, `"0,75"`), ona görə boş ekran
praktiki olaraq yalnız istifadəçi sahələri təmizləyəndə görünür. Plan:

- Bütün əsas inputlar boşdursa, nəticə kartı cədvəl yerinə placeholder göstərir:
  `Dəyərləri daxil edin` (14sp, `muted`) + `Nümunəni yüklə` ghost düyməsi (48dp).
- Placeholder haşiyəsi 1dp `grid` kəsikli (dashed). `GradientDrawable.setStroke` dash
  parametri yalnız API 29+ olduğu üçün (`res` XML-də də yox) kiçik `Drawable` alt sinfi
  lazımdır:

```java
static final class DashedBox extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float radius;
    DashedBox(Context c, int color, float radiusDp) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(c, 1));
        p.setColor(color);
        p.setPathEffect(new DashPathEffect(new float[]{dp(c, 4), dp(c, 4)}, 0));
        radius = dp(c, radiusDp);
    }
    @Override public void draw(Canvas cv) {
        r.set(getBounds());
        r.inset(p.getStrokeWidth() / 2f, p.getStrokeWidth() / 2f);
        cv.drawRoundRect(r, radius, radius, p);
    }
    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
```

- Qismən boş hal (məsələn `Top sayı = 0`): cədvəl göstərilir, dəyərlər `—` (tire), yekun
  `—`, heç bir rəqəm 0 kimi yalan göstərilmir.

### 4.10 Dialog, banner, toast

**Yeniləmə dialoqu** (`MainActivity.java:515-525`): `AlertDialog` platform görünüşü ilə tünd
temada uyğun gəlmir. P1-də custom `Dialog`:
- Pəncərə fonu `ColorDrawable.TRANSPARENT` (`MainActivity.java:550` bənd 15 düzəlişi).
- Kart `surface`, radius 20, padding 24, eni ekranın 86%-i, `elevation 24`.
- Başlıq `h2 16sp`, mətn `body 14sp` `lineSpacingExtra 2dp`, düymələr alt sətirdə 48dp,
  `[Sonra]` ghost, `[Yenilə]` primary.
- `show()` sonrası `window.setDimAmount(0.48f)`.

**Endirmə dialoqu** (`MainActivity.java:547-602`): progress bar 4dp yüksəklik, radius 999,
`accent` rəng, `surfaceAlt` trek. Progress `ObjectAnimator` ilə 200ms sürüşür, faiz `mono`
12sp sağda. Ləğv düyməsi əlavə olunmur (mövcud davranış), amma `setCancelable(false)` saxlanılır.

**Banner** (`MainActivity.java:126-138`): `accentSoft` fon, 1dp `accent@40`, radius 12,
`caption` 13sp `accentText`, sağda `→`. Görünəndə hündürlük 0 → wrap animasiyası
(`LayoutTransition`, 180ms) və `alpha` 0 → 1.

**Toast** (`MainActivity.java:724-726`): platform toast dark temada uyğun deyil. P2-də
kök `FrameLayout` içində öz snackbar-ı: `surface`, radius 12, `elevation 8`, mətn 13sp,
16dp padding, alt 16dp + nav inset, 2.5s sonra `alpha` ilə yox olur,
`accessibilityLiveRegion = POLITE`.

---

## 5. Mikro-animasiya və toxunuş geribildirimi

Bütün animasiyalar `android.animation.*`, `android.view.animation.*`, `android.transition.*`
ilə edilir, AndroidX lazım deyil, API 26-da hamısı mövcuddur.

### 5.1 Duration və easing cədvəli

| Token | Dəyər |
|---|---|
| `fast` | 90ms, `FastOutSlowInInterpolator` |
| `base` | 150ms, `FastOutSlowInInterpolator` |
| `slow` | 240ms, `DecelerateInterpolator` |
| `page` | 140ms, `Fade` + 8dp sürüşmə |
| `indicator` | 180ms, `FastOutSlowInInterpolator` |

### 5.2 Animasiya siyahısı

1. **Tab keçidi.** `content` üzərində `TransitionManager.beginDelayedTransition(content, new Fade().setDuration(140))`,
   sonra `showTab` visibility dəyişir. `Fade` + `Slide(Gravity.BOTTOM)` 8dp qarışığı
   (`TransitionSet`) daha canlı görünür. `FrameLayout` içində 3 ekran olduğu üçün əlavə
   view lazım deyil.
2. **Tab indikatoru.** Segmented konteynerdə ayrı `View indicator`, `accent` fon, radius 999.
   Keçiddə `ObjectAnimator.ofFloat(indicator, "translationX", ...)` + `width` animasiyası
   (`ValueAnimator` + `layout()`), 180ms. `width` animasiyası `ValueAnimator` ilə əl ilə,
   çünki `ViewPropertyAnimator` width dəstəkləmir.
3. **Basma geribildirimi.** `RippleDrawable` (`accent` @ 16%) + `StateListAnimator`:
   `scaleX/scaleY 0.98`, 90ms, `fast`. `setStateListAnimator` API 21+.
4. **Input fokusu.** Haşiyə rəngi `fieldBorder` → `accent`, qalınlıq 1dp → 2dp. `GradientDrawable`
   rəngi birbaşa animasiya olunmur, ona görə `Ui.FieldBg extends Drawable` (Paint ilə
   `drawRoundRect`) və `ValueAnimator.ofArgb(...)` ilə `invalidate()`. Etiket rəngi də eyni
   `ValueAnimator` ilə `muted` → `accentText`, 120ms.
5. **Dəyər dəyişmə nəbzi.** Cədvəl sətrində dəyər mətni dəyişdikdə:
   `alpha 0.55 → 1` + `translationY dp(2) → 0`, 150ms. Yalnız mətn həqiqətən dəyişibsə
   (`!newText.equals(oldText)`), hər klaviatura vuruşunda yox. `Ui.watch` debounce (5.4).
6. **Yekun qiymət sayımı (P1).** `ValueAnimator.ofFloat(əvvəlki, yeni)`, 240ms,
   `DecelerateInterpolator`, `DecimalFormat` ilə hər kadrda format. Yeni giriş gələndə
   əvvəlki `animator.cancel()`. Fərq < 0.01 olduqda animasiya yoxdur.
7. **Yeniləmə banner-i.** `LayoutTransition` (kök `LinearLayout`-da `APPEARING/DISAPPEARING`,
   `CHANGE`), 180ms, + `alpha`.
8. **`↻` fırlanması.** `ObjectAnimator.ofFloat(icon, "rotation", 0f, 360f)`, 600ms,
   `LinearInterpolator`, `repeatCount = INFINITE` yoxdlama zamanı, dayandıqda `cancel()`.
9. **Dialog açılışı.** `window.getDecorView()` üzərində `scaleX/scaleY 0.96 → 1` + `alpha 0 → 1`,
   160ms.
10. **Kopyalama həptiği.** `view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)`,
    tab keçidində `KEYBOARD_TAP`.
11. **Scroll edge.** `ScrollView` `setClipToPadding(false)`, `setScrollBarStyle(SCROLLBARS_INSIDE_OVERLAY)`.
    Edge glow rəngi `accent` (API 31+ `setEdgeEffectColor`, əvvəl default).

### 5.3 Məhdudiyyətlər

- `Settings.Global.ANIMATOR_DURATION_SCALE` oxunur, `0` olduqda bütün animasiyalar atlanır.
  Bu, əlçatanlıq və "animasiyaları söndür" parametridir.
- Sətir hündürlüyü animasiyası yoxdur (layout thrash).
- Hər klaviatura vuruşunda layout animasiyası yoxdur, yalnız dəyər nəbzi.
- `requestLayout` çağıran animasiya yalnız tab indikatorunda.
- `ViewPropertyAnimator` istifadə olunur, `Animation` (köhnə) yalnız zəruri halda.

### 5.4 Yenidən hesablama debounce (performans)

Hazırda `watchAll` (sətir 728-730) hər simvolda `recalcBeton`/`recalcCeper` çağırır, onlar da
10-11 `TextView.setText` və `Prefs.setF` edir. Plan:

```java
private final Handler ui = new Handler(Looper.getMainLooper());
private final Runnable recalcTick = this::recalcAll;

private void scheduleRecalc() {
    ui.removeCallbacks(recalcTick);
    ui.postDelayed(recalcTick, 24);   // 1-2 kadr, yazmağı hiss etdirmir
}
```

- `Ui.watch` callback-i `scheduleRecalc`-a yönləndirilir, birbaşa `recalc` yox.
- `Prefs.setF` hər vuruşda deyil, `onPause` və `onStop`-da bir dəfə yazılır. `apply()`
  asinxron olsa da, fayl yazısı və XML yenidən qurulması hər simvolda baş verir.
- Dəyər mətninin dəyişmə nəbzi (5.2, bənd 5) debounce-dan sonra, yalnız mətn fərqlidirsə.
- `recalcAll` içində `if (tv == null || !isAttachedToWindow()) return;` qoruyucusu.

---

## 6. Əlçatanlıq

### 6.1 Kontrast

- Mətn: 12sp-dən yuxarı bütün mətn ≥ 4.5:1, bölmə başlığı ≥ 4.5:1.
  Hazırkı cədvəl başlığı 4.67:1 sərhəddədir, yeni `surfaceHeader` + `muted` cütü
  tünddə 6.0+:1-ə çıxarılır (bölmə 3.2).
- Qeyri-mətn: input haşiyəsi 3.37:1, fokus halqası 8.33:1, ghost düymə haşiyəsi
  `accentText` @ 60% (≈4:1).
- Grid xətti qəsdən 2.29:1 (Excel davranışı), struktur məlumatı rəqəm düzülüşü daşıyır.
- Yekun sətri rəngdən başqa qalın şrift, 2dp üst xətt və "YEKUN" mətni ilə işarələnir.

### 6.2 Toxunma hədəfləri (hədəf)

| Element | Hədəf | Reallaşdırma |
|---|---|---|
| Tab seqmenti | 48dp hündürlük, min 64dp en | `minHeight`, `minWidth`, `setPadding` |
| Input | 52dp | `minHeight` |
| Primary/ghost düymə | 48dp | `minHeight` |
| `↻` ikon düyməsi | 48x48 | `ImageView` + `minWidth/minHeight` |
| GitHub linki | 48dp | `setPadding(0,12,0,12)` + `minHeight` |
| Cədvəl sətri | 40dp vizual, 48dp toxunma zolağı | `TouchDelegate` və ya sətir `minHeight 44` + `padding` |
| Switch sətri | 48dp | `minHeight` |

`TouchDelegate` kiçik vizual elementləri 48dp hədəfə genişləndirmək üçün istifadə oluna bilər,
lakin layout sadə olduğu üçün `minHeight` üstünlükdür.

### 6.3 Şrift ölçüsü və scale

- Bütün ölçülər `sp`, heç bir sabit `dp` hündürlük yoxdur, `minHeight` istifadə olunur.
- Font scale 1.3x-də 2 sütunlu input sətri 52dp-dən 60dp-ə çıxır, `layout_weight` ilə
  sığır. Font scale 2.0x-də 2 sütun daralır, plan: `> 1.5` olduqda inputları tək sütuna
  düşürmək (`getResources().getConfiguration().fontScale`). P2.
- Cədvəl sətri `WRAP_CONTENT`, `minHeight 40dp`, mətn kəsilmişsə `setMaxLines(2)` və
  `setEllipsize(END)`.

### 6.4 TalkBack

- Hər interaktiv element `contentDescription` alır: `cd_check_update`, `cd_share`,
  `cd_copy`, `cd_tab_beton` və s. (`strings.xml`-ə əlavə).
- Input etiketi `labelFor` ilə bağlanır, `View.generateViewId()`.
- Cədvəl sətri: valideyn `LinearLayout`-a `contentDescription = "Uzun atmalar, 12,00 metr"`
  verilir, uşaqlar `IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS` (API 19+). Beləliklə
  TalkBack sətri bir vahid kimi oxuyur.
- Yekun dəyər `setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE)`, lakin
  yenilənmə 800ms debounce ilə, hər vuruşda deyil.
- Dekorativ launcher ikonu `IMPORTANT_FOR_ACCESSIBILITY_NO`.
- `setAccessibilityHeading(true)` yalnız `Build.VERSION.SDK_INT >= 28` şərti ilə.
- Tab seqmentləri `AccessibilityNodeInfo.CollectionInfo` + `setSelected(true)`.

### 6.5 RTL

- `supportsRtl="true"` artıq var (manifest 20), amma kodda `leftMargin` / `rightMargin`
  istifadə olunur: `MainActivity.java:135-136, 154-155, 637, 667, 705-707`.
  Hamısı `setMarginStart` / `setMarginEnd` ilə əvəz olunur (API 17+).
- `setPadding` simmetrik olduğu yerlərdə problem yoxdur, asimmetrik yerlərdə
  `setPaddingRelative` istifadə olunur (`MainActivity.java:110` başlıq mətni).
- `Gravity.END` artıq düzgündür (`MainActivity.java:632, 663`).
- Cədvəl sütunları `weight` ilə qurulduğu üçün RTL-də avtomatik tərs düzülür, bu düzgündür
  (Excel də RTL-də sütunları tərs qoyur), yoxlama tələb olunur.

### 6.6 Klaviatura və IME

- `windowSoftInputMode="adjustResize"` mövcuddur (manifest 24). `ScrollView` klaviatura
  açılanda input-u görünən sahəyə gətirməlidir, yoxlama tələb olunur.
- Inputların `imeOptions` sırası: `NEXT` ... sonuncu `DONE`.
- `setOnEditorActionListener` ilə `DONE` → klaviaturanı bağla, `clearFocus`.
- Klaviatura açıqkən tab zolağı görünməlidir (header scroll olmur, sabit qalır).

### 6.7 Rəngdən başqa siqnal

- Xəta: ikon deyil, mətn izahı ("Rəqəm daxil edin").
- Yekun: "YEKUN" sözü + qalın + üst xətt.
- Aktiv tab: seçilmiş vəziyyət `selected` kimi elan olunur, yalnız rəng deyil.
- Zolaqlı sətir yalnız köməkçidir, sərhədlər grid ilə də göstərilir.

---

## 7. Tətbiq addımları (fayl-fayl)

### 7.1 Yeni fayllar

| Fayl | Məzmun |
|---|---|
| `res/values-night/colors.xml` | tünd tokenlər |
| `res/values/colors.xml` | genişləndirilir, işıqlı tokenlər + `ic_launcher_bg` saxlanılır |
| `res/values-night/styles.xml` | tünd `AppTheme` (`windowLightStatusBar=false`) |
| `res/drawable/ic_refresh.xml` | VectorDrawable 24dp |
| `res/drawable/ic_share.xml` | VectorDrawable 24dp |
| `res/drawable/ic_copy.xml` | VectorDrawable 24dp |
| `src/com/hzsetka/setka/Table.java` | Excel cədvəli builder-i (başlıq, sətir, yekun, zolaq, monospace, grid) |
| `src/com/hzsetka/setka/Anim.java` (P1) | Animasiya köməkçiləri (pulse, count-up, scale) |
| `src/com/hzsetka/setka/FieldBg.java` (P1) | Animasiyalı input haşiyəsi `Drawable` |
| `src/com/hzsetka/setka/Segmented.java` (P1) | Hərəkətli indikatorlu seqment nəzarəti |
| `src/com/hzsetka/setka/Csv.java` (P1) | Nəticələri CSV/TSV-ə çevirir |

`build.sh` dəyişmir: `aapt2 compile --dir res` yeni `values-night` və `drawable` qovluqlarını
avtomatik götürür. `javac` `find src` ilə yeni `.java` fayllarını tapır.

### 7.2 `Ui.java` dəyişiklikləri (P0)

1. Sətir 21-28: `static final` → `static`, `init(Context)` əlavə et (bölmə 3.7).
2. Sətir 32-35: `dp` saxlanılır, əlavə `sp(Context, float)` lazım deyil (`setTextSize` sp qəbul edir).
3. Sətir 37-44: `box()` saxlanılır, əlavə:
   - `rounded(Context, int fill, float radiusDp, int strokeArgb, float strokeDp)`
   - `rippleButton(...)` (bölmə 3.8)
   - `stateful(...)` (selected/pressed üçün `StateListDrawable`)
4. Sətir 46-58: `tv`/`bold` saxlanılır, əlavə şkala köməkçiləri `h1, h2, body, label,
   caption, micro, mono, monoBold`.
5. Sətir 73-79: `card()` → radius 16, padding 16, `surface` + `border`, `setElevation(0)`.
6. Sətir 81-93: `field()` → `minHeight 52dp`, mono 16sp, `gravity END`, `fieldBorder`,
   `setKeyListener(DigitsKeyListener)`, `setLabelFor` üçün `generateViewId`.
   Əlavə `fieldWithUnit(Context, String value, String unit)`.
7. Sətir 103-112: `num` saxlanılır, əlavə `parseOrNull(String)`.
8. Sətir 114-126: `n`/`money` `Locale` sabitləşdirilir, minlik boşluq, `money` 2 onluq.
9. Sətir 129-134: `section` 12sp, `letterSpacing 0.06`, `textTransform` Java-da `toUpperCase`.
10. Sətir 141-155: `labelledView` → label 12sp, 6dp boşluq, `setLabelFor`.
11. Sətir 157-162: `divider` → `grid` rəngi, 1dp, `Math.max(1, dp(1))`.

### 7.3 `MainActivity.java` dəyişiklikləri

| Sətir | Dəyişiklik | Prioritet |
|---|---|---|
| 29-31 | `VERSION_CODE`/`VERSION_NAME` tək mənbədən (bölmə 8.3) | P1 |
| 55-61 | `Ui.init(this)` əvvəldə, pəncərə rəngləri `styles.xml`-dən, buradan silinir | P0 |
| 97-145 | header 56dp, padding 16, `h1`/`caption`, `↻` ikon düyməsi 48x48 + `contentDescription` | P0 |
| 116-121 | `↻` TextView → `ImageView` + `ic_refresh` + fırlanma animasiyası | P1 |
| 126-138 | banner tokenləri, `GONE`/`VISIBLE` → `LayoutTransition` | P1 |
| 147-184 | `buildTabs`/`showTab` → `Segmented` sinfi, 48dp, `setSelected`, indikator animasiyası | P0/P1 |
| 188-262 | Beton ekranı: `Ui.card`, inputlar `fieldWithUnit`, nəticə `Table` | P0 |
| 235-257 | `gridTable`/`gridRow` çağırışları → `Table` API-si | P0 |
| 264-297 | `recalcBeton` debounce (bölmə 5.4), `Prefs.setF` yalnız `onPause`-da | P1 |
| 301-388 | Çeper ekranı eyni qaydada | P0 |
| 390-430 | `recalcCeper` debounce | P1 |
| 434-478 | Ayarlar: görünüş kartı, custom toggle, 48dp link | P1/P2 |
| 445-452 | `Switch` tint və ya custom toggle | P1 |
| 515-525 | `AlertDialog` → custom `Dialog` (P1), əvvəlcə token rəngləri | P1 |
| 547-602 | dialog fonu şəffaf (`window.setBackgroundDrawable`), radius 20, progress 4dp | P1 |
| 615-619 | `subtitle` → `caption` 12sp | P0 |
| 621-673 | **silinir**, `Table.java` ilə əvəz olunur | P0 |
| 675-691 | `button`/`ghostButton` → 48dp, ripple, `accentText`, `ink` tokeni | P0 |
| 693-702 | `shareText` → `Csv.build` + `text/csv` paylaşma (P1), clipboard əlavə | P1 |
| 704-717 | `weight`/`topMargin` → `setMarginStart/End`, 4/8/12/16 dəyərləri | P0 |
| 719-722 | `trim` → `Ui.fmtInput(float)` lokaldan asılı olmayan | P1 |
| — | `onSaveInstanceState`/`onRestoreInstanceState` (girişlər) | P1 (tema choose üçün P0 şərt) |

`Table.java` eskizi:

```java
final class Table {
    static Table create(Context c) { ... }                 // surface, radius 16, 1dp grid
    Table header(String... cols);                          // micro, surfaceHeader
    Table row(String label, String value, String unit);    // zebra, mono, ripple
    Table total(String label, String value, String unit);  // accentSoft, 2dp accent üst
    Table zebra(boolean on);
    void attachTo(LinearLayout card);
}
```

### 7.4 `res` dəyişiklikləri

1. `colors.xml`: 17 token, adlar `bg, surface, surface_alt, surface_header, field,
   field_border, grid, border, text, muted, accent, accent_text, accent_soft, ink, good,
   danger, scrim`.
2. `values-night/colors.xml`: eyni adlar, tünd dəyərlər (bölmə 3.2).
3. `styles.xml`: `AppTheme` işıqlı, `windowBackground=@color/bg`, `statusBarColor=@color/bg`,
   `navigationBarColor=@color/bg`, `windowLightStatusBar=true`, `windowLightNavigationBar=true`,
   `colorAccent=@color/accent`, `forceDarkAllowed=false`, `android:windowActionModeOverlay=true`.
4. `values-night/styles.xml`: eyni, `windowLightStatusBar=false`, `windowLightNavigationBar=false`.
5. `strings.xml`:
   - Yeni: `cd_check_update`, `cd_share`, `cd_copy`, `cd_tab_beton`, `cd_tab_ceper`,
     `cd_tab_settings`, `unit_piece`, `unit_kg`, `unit_m`, `unit_m2`, `unit_manat`,
     `unit_manat_kg`, `col_unit`, `row_total`, `empty_hint`, `empty_action`,
     `error_number`, `appearance`, `theme_system`, `theme_light`, `theme_dark`,
     `csv_share`, `copied`.
   - Silinir (istifadəsiz): `width_m, length_m, layers, waste, sec_mesh, spacing, price_kg,
     cell_h, cost, note_panel, update_notes, retry`.
   - `per_m2` əvəzinə `kg_per_m2_unit` ("1 m² üçün çəki").
6. `AndroidManifest.xml:26`: `configChanges`-dən `uiMode` çıxarılır (bölmə 3.7).

### 7.5 `Prefs.java` dəyişiklikləri

1. `theme(Context)` / `setTheme(Context, int)` əlavə.
2. `prefsVersion` mexanizmi ayrılır: `uiSchemaVersion` (dizayn/token dəyişikliyi) və
   `dataVersion` (məlumat miqrasiyası). `resetValues` yalnız `dataVersion` dəyişəndə çağırılır.
3. `draft` saxlama (P1): `saveDraft(String json)` / `loadDraft()` və ya açar-dəyər cütləri,
   `onSaveInstanceState` əvəzinə və ya əlavə.

### 7.6 Mərhələli icra və qəbul meyarları

**P0, "Dizayn təməli" (1 PR, ~1 gün)**

- [ ] `colors.xml` + `values-night/colors.xml` + iki `styles.xml`, tünd/işıqlı keçid işləyir.
- [ ] `Ui.init` çağırılır, `Ui.*` rəngləri resursdan gəlir, inline rəng qalmır
      (`grep "0x[0-9A-F]\{8\}" src/` yalnız `0x00000000` və ağ maskada).
- [ ] Tipoqrafiya şkalası: `grep -oE "[0-9.]+f"` unikal ölçülər ≤ 10.
- [ ] Spacing: `Ui.dp(this, N)` unikal dəyərlər yalnız {0,1,2,4,6,8,12,16,20,24,48}.
- [ ] `Table.java` işləyir: 3 sütun, grid 2.3:1, zebra, 2dp accent üst xətli yekun,
      mono rəqəm sağa, vahid ayrı sütunda.
- [ ] Toxunma hədəfləri ≥ 48dp (tab, input, düymə, ikon, link).
- [ ] `leftMargin`/`rightMargin` yoxdur, `setMarginStart/End`.
- [ ] Mətn ≥ 12sp.
- [ ] Vizual yoxlama: 360dp en, 1.0 və 1.3 font scale, tünd və işıqlı.

**P1, "Hiss və vəziyyət" (1-2 PR, ~2 gün)**

- [ ] Ripple bütün basıla bilən elementlərdə, pressed scale 0.98.
- [ ] Input fokus animasiyası, xəta vəziyyəti, suffix vahid.
- [ ] Tab indikator animasiyası, kontent fade keçidi.
- [ ] Dəyər nəbzi, yekun sayımı, animator scale=0 dəstəyi.
- [ ] `onSaveInstanceState` + `Prefs` draft, tema dəyişikliyində girişlər itmir.
- [ ] CSV/TSV paylaşma və kopyalama, sətir uzun basma.
- [ ] Dialoq şəffaf fon + radius, progress animasiyası.
- [ ] Kontrast: bütün mətn cütləri ≥ 4.5, UI haşiyələri ≥ 3.0 (grid istisna, sənədləşdirilib).

**P2, "Cila" (ayrı PR-lar)**

- [ ] fx düstur zolağı, opsional sütun hərfləri, "Excel görünüşü" ayarı.
- [ ] Empty state kəsikli haşiyə + "Nümunəni yüklə".
- [ ] Snackbar, banner hündürlük animasiyası, `↻` fırlanması.
- [ ] Görünüş ayarı (Sistem/Açıq/Tünd), custom toggle.
- [ ] Font scale > 1.5 üçün tək sütun input.
- [ ] `strings.xml` təmizliyi, `GOOD` istifadəsi və ya silinməsi.

---

## 8. Risklər və mitigasiya

### 8.1 Texniki

| Risk | Təsir | Mitigasiya |
|---|---|---|
| `static final int` inline problemi | Tema runtime-da dəyişmir | `final` silinir + `Ui.init` (bölmə 3.7, Yol A) |
| `configChanges`-də `uiMode` | Sistem teması dəyişəndə UI yenilənmir | manifest-dən çıxar + `onSaveInstanceState` |
| `recreate()` girişləri sıfırlayır | İstifadəçi məlumatı itir | draft saxla, `Prefs` bərpa |
| `GradientDrawable` dash API 29 | Empty state kəsikli haşiyə | `Drawable` alt sinfi + `DashPathEffect` |
| `width` animasiyası | Tab indikator sıçrayışı | `ValueAnimator` + `layout()` |
| `setBackground` ripple-ı əvəz edir | Pressed vəziyyət itir | `StateListDrawable`/`RippleDrawable` bir dəfə qurulur |
| AndroidX yoxdur | RecyclerView/Material yox | `LinearLayout` + ≤12 sətir, virtualizasiya lazım deyil |
| `javac --release 8` | yeni dil funksiyaları yox | lambda, anonim sinif, `Build.VERSION` yoxlamaları |
| `Typeface.MONOSPACE` fərqli cihazlarda | sütun eni dəyişir | sabit en `layout_weight`, `ellipsize` |
| `font scale` 2.0 | 2 sütun sığmır | `minHeight`, `WRAP_CONTENT`, P2 tək sütun |
| RTL | margin tərs düşür | `setMarginStart/End`, `setPaddingRelative` |
| `setAccessibilityHeading` API 28 | min 26-da `NoSuchMethod` | `Build.VERSION.SDK_INT >= 28` |
| `getColor(int)` API 23 | min 26-da təhlükəsiz | problem yox |

### 8.2 Məhsul / UX

| Risk | Təsir | Mitigasiya |
|---|---|---|
| `VERSION_CODE` artımı `Prefs.resetValues` çağırır (`MainActivity.java:57-59`) | Hər yeniləmədə istifadəçi qiymətləri silinir, 2.0 release notes bunu təsdiqləyir | `uiSchemaVersion` ayrılsın, dizayn dəyişikliyi məlumat silməsin |
| Sürüm üç yerdə təkrarlanır (`MainActivity.java:29`, `version.properties`, `AndroidManifest.xml:4`) | Sürüm uyğunsuzluğu, yeniləmə dövrü pozulur | Tək mənbə: `aapt2`-dən `BuildConfig` əvəzi yaratmaq və ya ən azı README-də yoxlama siyahısı |
| Rəqəm formatı dəyişikliyi köhnə paylaşma mətnini dəyişir | İstifadəçi vərdişi | `Ui.n` saxlanılır, yalnız ayırıcı sabitlənir |
| Yeni light tema fon rəngləri OEM-lərdə fərqli | Görünüş pozulur | yalnız resurs rəngləri, `forceDarkAllowed=false` |
| `theme` ayarı + `configChanges` | iki mənbə konflikti | manifest düzəlişi P0-da birlikdə |

### 8.3 Sürüm və build

Dizayn dəyişikliyi sürüm bumpı tələb edir. `build.sh` manifestə `version.properties`-dən
`versionCode` yazır, amma `MainActivity.VERSION_CODE` ayrı literal-dır. Bump zamanı üç yeri
(manifest 4, `MainActivity.java:29`, `version.properties`) sinxronlaşdırmaq lazımdır, əks halda
`Prefs.prefsVersion != VERSION_CODE` yanlış işləyər. Tövsiyə: dizayn PR-ında sürümü artırmaq,
yalnız ayrı release PR-ında artırmaq və `Prefs` məntiqini düzəltmək.

---

## 9. Yoxlama (QA) siyahısı

Dizayn tətbiqindən sonra əl ilə yoxlama (build/run bu planın əhatəsində deyil):

1. **Rejimlər:** tünd, işıqlı, sistem dəyişikliyi (Ayarlar → Görünüş), `recreate` sonrası
   girişlər qorunur.
2. **Ölçülər:** 320dp, 360dp, 411dp, 600dp en, font scale 1.0 / 1.3 / 2.0.
3. **Kontrast:** `Ui` token cütləri üçün skript nəticəsi ≥ 4.5 (mətn) / ≥ 3.0 (input haşiyə).
4. **Toxunma:** hər interaktiv element ən azı 48x48dp (`Layout Inspector` və ya
   `getHitRect` yoxlaması).
5. **Cədvəl:** 10 sətir, zolaq düzgün, yekun üst xətti 2dp, rəqəmlər sütun boyu düzlənir,
   uzun etiket `ellipsize` işləyir, `long press` kopyalayır.
6. **RTL:** `Developer options → Force RTL layout direction`, margin-lər düzgün, cədvəl
   sütunları tərs, rəqəmlər sağa düzülü.
7. **TalkBack:** hər düymə oxunur, cədvəl sətri tək vahid kimi, yekun dəyər "polite"
   elan edilir, hər vuruşda çatmır.
8. **Klaviatura:** `NEXT` zənciri, `DONE` klaviaturanı bağlayır, input görünən sahədə qalır.
9. **Animasiya:** `Developer options → Animator duration scale = 0` bütün animasiyaları
   söndürür, heç bir funksiya pozulmur.
10. **Performans:** input yazarkən frame drop yox, `recalc` 16ms-dən az, `Prefs` yazısı
    yalnız `onPause`-da.
11. **Proses ölümü:** `Don't keep activities` açıq, tab dəyiş, geri qayıt, girişlər qorunur.
12. **Yeniləmə axını:** banner görünür, dialog açılır, endirmə progress animasiyası, quraşdırma.

---

## 10. Xülasə qərar cədvəli

| Sual | Qərar |
|---|---|
| Naviqasiya | Üst sticky segmented, 48dp, hərəkətli indikator |
| Cədvəl sütunları | 3: Göstərici / Dəyər / Vahid |
| Rəqəm şrifti | `Typeface.MONOSPACE`, sağa düzülü |
| Yekun vurğusu | `accentSoft` fon + 2dp üst `accent` + "YEKUN" + qalın mono |
| Grid | 1dp `grid`, 2.29:1 (tünd) / 1.80:1 (işıqlı), Excel davranışı |
| Radius | 8 / 10 / 12 / 16 / 20 / 999 |
| Spacing | 4 / 8 / 12 / 16 / 24 / 32 |
| Tema | `values` + `values-night`, `Ui.init`, manifest `uiMode` çıxarılır |
| Tema seçimi | Sistem / Açıq / Tünd (P2, `Prefs`) |
| Toxunma hədəfi | 48dp minimum, input 52dp |
| Animasiya | fast 90 / base 150 / slow 240 / page 140 ms, scale=0 dəstəyi |
| Paylaşma | Mətn + TSV/CSV (Excel-ə yapışdırma) |
| Boş hal | Kəsikli `Drawable` + "Nümunəni yüklə" |
| Prioritet | P0 təməl, P1 hiss, P2 cila (bölmə 7.6) |
