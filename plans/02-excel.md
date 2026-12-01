# Setka Hesabı: Excel / cədvəl UX planı

- Repo: `/root/hesab`
- Sənəd: `plans/02-excel.md`
- Tarix: 2026-12-01
- Mövcud sürüm: 2.0 (`VERSION_CODE=11`)
- Əhatə: smeta cədvəli, düsturlar, CSV/XLSX/PDF ixracı, clipboard, undo, validasiya
- Məhdudiyyətlər: saf Java, AndroidX yoxdur, min API 26, UI proqramatik, `build.sh` ilə `javac --release 8`

---

## Özet

Məqsəd: hazırkı iki sabit kalkulyatoru (Beton, Çeper) real cədvəl təcrübəsi olan
çoxsətirli **Smeta** ilə tamamlamaq. İstifadəçi hər sətirdə bir iş və ya məhsul
yazır, ölçü/say/qiymət daxil edir, cəm avtomatik hesablanır, altda ara cəm,
endirim, ƏDV və yekun görünür. Cədvəl cihazda saxlanılır, CSV/XLSX/PDF kimi
ixrac olunur və paylaşılır.

Əsas qərarlar:

| Mövzu | Qərar | Səbəb |
|---|---|---|
| Cədvəlin yeri | Yeni 4-cü tab: **Smeta**, Beton və Çeperdən sonra | Mövcud axın pozulmur, `showTab` indeksləri artır |
| Render modeli | TextView hüceyrələr + **tək üzən EditText** redaktoru | 1000+ `EditText` ağır olur, IME idarəsi çətinləşir |
| Düstur modeli | Sütun düsturları `{SütunId}` tokenləri ilə, hər sətirdə təkrar | Sətir əlavə/silmədə A1 istinadlarının yenidən yazılması lazım deyil |
| Düstur mühərriki | Öz tokenizer/parser, `ScriptEngine` yox | Android-də Nashorn yoxdur, təhlükəsizlik və ölçü |
| Saxlama | `filesDir/smeta.tsv`, atomik yazı | `Prefs.resetValues` versiya dəyişəndə hər şeyi silir |
| Paylaşım | Öz `ContentProvider` + `ACTION_CREATE_DOCUMENT` (SAF) | AndroidX `FileProvider` yoxdur, `file://` API 24+ qadağandır |
| CSV | UTF-8 BOM, `;` ayırıcı, vergüllü onluq | Excel-in AZ/RU locale gözləntisi |
| XLSX | `ZipOutputStream` + minimal OOXML, inline string | Əlavə kitabxana yoxdur |
| PDF | `android.graphics.pdf.PdfDocument` | API 19+, vektor mətn, yaddaşa qənaət |
| Undo | Əməliyyat jurnalı + hüceyrə redaktəsində coalescing | Yaddaş və məntiq sadəliyi |

**P0 nəticəsi (bir buraxılış):** Smeta tabı, 7 sütunlu redaktə olunan cədvəl,
sətir əlavə/silmə, cəm düsturu, formula barı, yekun/ƏDV, cihazda saxlama,
CSV ixracı + paylaşım, tək hüceyrə copy/paste, undo/redo, decimal validasiyası.

**P1:** XLSX, PDF, çoxhüceyrəli TSV yapışdırma, sütun eni dəyişmə, şablonlar
(Beton/Çeper), sürətli klaviatura naviqasiyası, autosave göstəricisi.

**P2:** Sürüşdürmə ilə sütun eni, dondurulmuş sütun, aralıq seçimi, çap
(`PrintManager`), çoxlu smeta faylı, şirkət başlığı, avtomatik sütun eni.

---

## Hazırkı vəziyyət

### Fayl xəritəsi

| Fayl | Sətir | Rol |
|---|---:|---|
| `src/com/hzsetka/setka/MainActivity.java` | 731 | Bütün UI, tablar, giriş sahələri, nəticə cədvəlləri, paylaşım, yeniləmə |
| `src/com/hzsetka/setka/Calc.java` | 93 | Təmiz hesablama: beton çəkisi, çeper top çəkisi/qiyməti |
| `src/com/hzsetka/setka/Ui.java` | 163 | Rənglər, `dp`, `box`, `field`, `watch`, `num`, format |
| `src/com/hzsetka/setka/Prefs.java` | 43 | `SharedPreferences`, versiya sıfırlama |
| `src/com/hzsetka/setka/Updater.java` | 159 | `version.json`, APK endirmə, `PackageInstaller` |
| `AndroidManifest.xml` | 39 | Tək activity, receiver, icazələr |
| `res/values/strings.xml` | 118 | Bütün mətnlər, az |
| `test/.../CalcTest.java` | 41 | `Calc` üçün saf Java testləri |
| `test.sh` | 11 | `Calc.java` + `CalcTest.java` kompilyasiya və işə salma |
| `build.sh` | 61 | `aapt2 → javac --release 8 → d8 → zipalign → apksigner` |

### Mövcud axın

1. `onCreate` üç ekran qurur: `buildBeton()`, `buildCeper()`, `buildSettings()`.
   `screens` massivi 3 elementlidir, `buildTabs()` də 3 etiket yaradır.
2. Hər ekran `ScrollView` içində kartlardan ibarətdir. Girişlər `Ui.field()`
   ilə yaradılır: `TYPE_CLASS_NUMBER | TYPE_NUMBER_FLAG_DECIMAL`,
   `IME_ACTION_DONE`, tək sətir.
3. `watchAll()` hər `EditText`-ə `TextWatcher` bağlayır və hər simvol
   dəyişikliyində `recalcBeton()` / `recalcCeper()` çağırır.
4. Nəticə `gridTable()` + `gridRow()` ilə iki sütunlu, **yalnız oxuna bilən**
   cədvəl kimi qurulur. `gridTable` başlıq sətrini, `gridRow` isə bir
   "göstərici → dəyər" sətri əlavə edir, `TextView` qaytarır.
5. Paylaşım yalnız `ACTION_SEND` + `text/plain` + `EXTRA_TEXT` ilə işləyir
   (`shareText`). Fayl paylaşımı, export, icazə yoxdur.
6. `Calc` təmiz Java-dır, Android importu yoxdur, `test.sh` ilə yoxlanılır.
   Bu, gələcək model/düstur/CSV/XLSX sinifləri üçün doğru nümunədir.
7. `Prefs.resetValues()` `prefsVersion != VERSION_CODE` olduqda bütün
   `SharedPreferences` faylını təmizləyir, yalnız `auto` və `prefs_version`
   saxlayır. Smeta buraya yazılarsa, hər versiya yeniləməsində silinər.
8. `AndroidManifest.xml`-də `provider` yoxdur. `INTERNET` və
   `REQUEST_INSTALL_PACKAGES` var, yaddaş icazəsi yoxdur.
9. `MainActivity.VERSION_CODE = 11` və `VERSION_NAME = "2.0"` sərt kodlanıb,
   `version.properties` ilə əl ilə sinxron saxlanılır. Yeni sürümdə hər ikisi
   artırılmalıdır.

### Mövcud hesablama düsturları

- Beton: `totalM = longCount*len + shortCount*wid`,
  `kg = totalM * 0.00617 * d²`, `wireCost = kg * price`,
  `final = wireCost + labor`.
- Çeper: `kgPerM2 = 13.4 * d² / 2 * (1/cellXmm + 1/cellYmm)`,
  `rollKg = kgPerM2 * rollH * rollL`, `rollPrice = rollKg * price`,
  `final = rollPrice*rolls + laborTotal + extra`.
- `Calc.ceper` çağırışında `MainActivity` `cellW`-i həm en, həm hündürlük kimi
  ötürür (`Ui.num(cCellW, 0)` iki dəfə). Bu, mövcud məhdudiyyətdir, smeta
  modelində ayrıca sütunlarla həll olunmalıdır.

### Mövcud UI üslubu

- Rəng palitrası: `BG #0E1116`, `CARD #171C23`, `FIELD #1F2630`,
  `TEXT #F2F4F7`, `MUTED #8B94A3`, `ACCENT #FFB020`, `LINE #2B333E`.
- Kartlar 18dp radius, sahələr 12dp radius, 1dp `LINE` haşiyə.
- Başlıqlar `Ui.section()` ilə böyük hərf, 11sp, `letterSpacing 0.08`.
- Bütün UI kodla qurulur, XML layout yoxdur. Yeni ekran da bu üsluba uyğun
  olmalıdır ki, dizayn dili pozulmasın.

---

## Boşluqlar

| # | Boşluq | Sübut / təsir | Prioritet |
|---|---|---|---|
| G1 | Redaktə olunan cədvəl yoxdur | `gridTable`/`gridRow` yalnız `TextView` yaradır, giriş qəbul etmir | P0 |
| G2 | Çoxsətirli smeta yoxdur | Hər kalkulyator tək nəticə verir, iş sətirləri yoxdur | P0 |
| G3 | Sətir əlavə/silmə yoxdur | Sabit `TextView` siyahısı | P0 |
| G4 | Düstur görünmür | Düstur yalnız alt mətn kimi göstərilir (`formula_beton`) | P0 |
| G5 | Düstur redaktəsi və yenidən hesablama yoxdur | `Calc` sərt kodlanmış metodlardır | P0 |
| G6 | İxrac yoxdur | Yalnız `ACTION_SEND text/plain` | P0 (CSV), P1 (XLSX/PDF) |
| G7 | Fayl paylaşımı yoxdur | `FileProvider` yoxdur, `file://` API 24+ `FileUriExposedException` verir | P0 |
| G8 | Clipboard copy/paste yoxdur | `ClipboardManager` istifadə olunmur | P0/P1 |
| G9 | Undo/redo yoxdur | Hər dəyişiklik dərhal modelə yazılır | P0 |
| G10 | Giriş validasiyası zəifdir | `Ui.num` yalnız `,`→`.` edir, min/max, uzunluq, səhv göstəricisi yoxdur | P0 |
| G11 | Saxlama yoxdur | Smeta üçün model yoxdur, `Prefs` isə versiyada silinir | P0 |
| G12 | Klaviatura naviqasiyası yoxdur | Bütün sahələr `IME_ACTION_DONE`, `nextFocusForward` təyin edilmir | P1 |
| G13 | Sütun eni idarəsi yoxdur | `weight` ilə 50/50 bölgü | P1/P2 |
| G14 | Hüceyrə seçimi yoxdur | Fokus anlayışı yoxdur, yalnız `EditText` fokusu | P0/P1 |
| G15 | Çoxhüceyrəli yapışdırma yoxdur | Excel/Sheets-dən TSV yapışdırma dəstəklənmir | P1 |
| G16 | Böyük cədvəl performansı | Hər hüceyrə üçün `EditText` planlaşdırılmasa, 1000+ view donur | P1 |
| G17 | Eksport ölçü limitləri təyin edilməyib | Sətir/sütun/fayl limiti yoxdur | P0 |
| G18 | CSV formula injection qorunması yoxdur | İxracda `=`, `+`, `-`, `@` ilə başlayan mətn təhlükəlidir | P1 |
| G19 | RTL/LTR qarışıqlığı | `supportsRtl=true`, rəqəmli cədvəl LTR olmalıdır | P1 |
| G20 | `Calc.ceper` simmetrik göz qəbul edir | `cellH` parametri faktiki istifadə olunmur | P2 |

---

## Cədvəl UX

### 1. Məlumat modeli

Model Android-dən asılı olmayan saf Java olmalıdır ki, `test.sh` ilə yoxlanılsın.
`Sheet`, `Column`, `Row` sinifləri `org.json` və `android.*` import etməməlidir.

```java
// src/com/hzsetka/setka/Sheet.java  (saf Java)
final class Sheet {
    static final int TYPE_TEXT = 0;
    static final int TYPE_NUMBER = 1;
    static final int TYPE_MONEY = 2;
    static final int TYPE_FORMULA = 3;

    static final class Column {
        final String id;        // "ad", "olcu1", "say", "qiymet", "cem"
        String title;           // "İş / məhsul"
        int type;               // TYPE_*
        String formula;         // yalnız TYPE_FORMULA: "={say}*{qiymet}"
        int widthDp = 96;
        int decimals = 2;
        String suffix = "";     // "m", "m²", "kq", "₼"
        Column(String id, String title, int type) { ... }
    }

    static final class Row {
        final String[] raw;     // istifadəçinin yazdığı mətn, düstur "=" ilə başlayır
        Row(int n) { raw = new String[n]; }
        Row copy() { ... }
    }

    String title = "Smeta";
    final java.util.List<Column> columns = new java.util.ArrayList<>();
    final java.util.List<Row> rows = new java.util.ArrayList<>();
    double discountPercent, vatPercent = 18.0;
    int rowSeq;                 // nömrələmə
    // limitlər
    static final int MAX_ROWS = 500;
    static final int MAX_COLS = 12;
    static final int MAX_TEXT = 200;
}
```

Qaydalar:

- `raw` həmişə **istifadəçinin daxil etdiyi mətni** saxlayır, hesablanmış dəyəri yox.
  Beləliklə yuvarlaqlaşdırma itkisi olmur, düstur yenidən hesablanır.
- Sütun `id`-si sabitdir və düsturlarda istinad kimi işlədilir. Sütun başlığı
  dəyişsə də düstur pozulmur.
- `TYPE_FORMULA` sütunu birbaşa redaktə olunmur, yalnız formula barından.
  İstifadəçi həmin hüceyrəyə sabit dəyər yazsa, həmin sətirdə düstur əvəz olunur
  (override). Hüceyrə təmizləndikdə sütun düsturu bərpa olunur.
- Sətir sayı 1-dən az ola bilməz. Yeni smeta 5 boş sətirlə açılır.
- Boş sətir exportda buraxılmır, ancaq ekranda qalır.

### 2. Ekran quruluşu

```
FrameLayout (SheetScreen kökü)
└── LinearLayout (şaquli)
    ├── Toolbar: [Geri] [Təkrar]  |  [+] [☰]  |  [İxrac]
    ├── Formula barı: [ B4 ] [fx] [ EditText ................ ] [✓]
    ├── HorizontalScrollView (başlıq, sabit)
    │   └── LinearLayout headerRow (ümumi en = sütun enləri cəmi)
    ├── ScrollView (şaquli, weight=1)
    │   └── HorizontalScrollView (gövdə)
    │       └── LinearLayout bodyRows
    │           ├── row 3
    │           ├── row 4
    │           └── yekun bloku
    └── (üzən) EditText redaktoru + xəta paneli
```

- Başlıq və gövdə iki ayrı `HorizontalScrollView`-dur, üfüqi vəziyyət
  sinxronlaşdırılır:

```java
boolean syncing;
headHsv.setOnScrollChangeListener((v, x, y, ox, oy) -> {
    if (syncing) return;
    syncing = true;
    bodyHsv.scrollTo(x, 0);
    syncing = false;
});
```

- Hər sətir: `LinearLayout` (horizontal), ilk xana nömrə sütunu (36dp),
  sonra sütunlar. Hər xana `TextView`, `height=44dp`, `singleLine=true`,
  `ellipsize=END`, `gravity` sütun tipinə görə (mətn START, rəqəm END).
- Nömrə sütununa uzun basma → sətir menyusu: "Üstünə əlavə et",
  "Altına əlavə et", "Dublikat", "Sil".
- Başlığa uzun basma → sütun menyusu: "Adını dəyiş", "Tip", "Düstur",
  "Eni", "Gizlət" (P2).
- Altda yekun bloku: `Ara cəm`, `Endirim %`, `ƏDV %`, `Yekun`. Endirim və ƏDV
  redaktə olunan iki kiçik sahədir, qalanı hesablanır. Yekun sətri `ACCENT`
  rəngi və qalın şriftlə ayrılır.
- Klaviatura açılanda seçilmiş xana görünən sahəyə gətirilir:
  `cell.requestRectangleOnScreen(new Rect(0,0,0,dp(120)), true)`.

### 3. Tək redaktor prinsipi

1000 `EditText` yaratmaq aşağı səviyyəli cihazlarda 300-800 ms gecikmə və
yüksək yaddaş verir. Ona görə:

1. Bütün xanalar `TextView`-dur, `focusable=false`.
2. Xanaya toxunuş → `selectedRow/selectedCol` yenilənir, formula barı doldurulur,
   xana `ACCENT` haşiyə ilə işarələnir.
3. İkinci toxunuş, `fx` düyməsi, və ya hərf/rəqəm klaviaturası → üzən `EditText`
   həmin xananın üzərinə yerləşdirilir, mətn seçilir, klaviatura açılır.
4. Redaktor `FrameLayout`-a birbaşa əlavə olunur, koordinat
   `cell.getLocationInWindow()` ilə hesablanır. Sürüşmə baş verərsə redaktor
   bağlanır və dəyər commit olunur.
5. `IME_ACTION_NEXT` sağa, sətir sonunda aşağı soldakı xanaya keçir.
   `IME_ACTION_DONE` redaktoru bağlayır, klaviatura gizlədilir.
6. Fiziki klaviatura üçün `onKeyDown`: `TAB` sağa, `SHIFT+TAB` sola,
   `ENTER` aşağı, `DPAD` istiqamətləri seçimi hərəkət etdirir.

Alternativ (P2): tam `Canvas` əsaslı `SheetView`. O, 10 000 sətirə qədər
rahat işləyər, lakin IME, accessibility və mətn seçimi əl ilə yazılmalıdır.
P0/P1 üçün yuxarıdakı hibrid model daha az risklidir.

### 4. Seçim və naviqasiya

- **Tək toxunuş:** xana seçimi. Formula barında ünvan `B4`, sütun başlığı və
  dəyər/düstur görünür.
- **İkiqat toxunuş:** redaktor açılır.
- **Sürüşdürmə (P1):** barmağı sürüşdürməklə düzbucaqlı aralıq seçimi.
  Başlanğıc xana `ACTION_DOWN`, son xana `ACTION_MOVE`. Aralıq fonu
  `0x33FFB020`, aktiv xana `0x66FFB020`.
- **Sətir nömrəsinə toxunuş:** bütün sətir seçilir.
- **Başlığa toxunuş:** bütün sütun seçilir.
- **Kopyala:** seçim TSV kimi clipboard-a yazılır. Tək xana üçün xam mətn.
- **Yapışdır:** əvvəlcə clipboard oxunur, TSV/CSV parçalanır, hədəf aralığı
  üst-üstə düşürsə təsdiq dialoqu göstərilir. Bir əməliyyat kimi undo olunur.
- **Sil:** `Delete` düyməsi seçilmiş xanaları boşaldır, `Backspace` redaktə
  rejimində simvol silir.
- **Ctrl+C / Ctrl+V / Ctrl+Z / Ctrl+Y:** fiziki klaviatura üçün `onKeyDown`
  ilə dəstəklənir (P1).

### 5. Redaktə, validasiya, yanlış girişin qarşısı

Sütun tipinə görə `InputType`:

| Tip | InputType | Format | Limit |
|---|---|---|---|
| TEXT | `TYPE_CLASS_TEXT` | sərbəst | 200 simvol |
| NUMBER | `TYPE_CLASS_NUMBER \| DECIMAL` | `0,00` | 15 simvol, mənfi yox |
| MONEY | `TYPE_CLASS_NUMBER \| DECIMAL` | `0,00` | 12 simvol, mənfi yox |
| FORMULA | redaktor bağlı | `=...` | 300 simvol |

Qaydalar:

1. **Bir onluq ayırıcı.** `InputFilter` həm `,`, həm `.` qəbul edir, lakin
   commit zamanı normallaşdırılır. İki ayırıcıya icazə verilmir.
2. **Min/max.** Say ≥ 0, qiymət ≥ 0, ölçü ≥ 0. Endirim 0-100, ƏDV 0-100.
   Mənfi dəyər lazımdırsa (endirim sətri), yalnız `MONEY` sütununda icazə verilir.
3. **Boş = 0**, lakin boş xana "0" kimi göstərilmir, placeholder boş görünür.
4. **Yanlış giriş silinmir.** Xana qırmızı haşiyə (`0xFFE5484D`) alır, alt
   paneldə "2 xana yanlışdır" yazılır. Hesablamada 0 kimi iştirak edir, amma
   exportdan əvvəl xəbərdarlıq göstərilir. Səbəb: istifadəçinin yazdığını
   itirməmək.
5. **Yapışdırma normallaşdırması.** `1 234,56`, `1.234,56`, `1,234.56`,
   `12 ₼`, `1 234.5` hamısı düzgün oxunur. Alqoritm:

```java
// Num.java  (saf Java, test olunur)
static double parse(String raw, double def) {
    if (raw == null) return def;
    String s = raw.trim()
        .replace('\u00A0', ' ').replace('\u202F', ' ')
        .replace("₼", "").replace("AZN", "").replace("man", "")
        .replace(" ", "");
    if (s.isEmpty()) return def;
    boolean neg = s.startsWith("-");
    if (neg || s.startsWith("+")) s = s.substring(1);
    int comma = s.lastIndexOf(','), dot = s.lastIndexOf('.');
    if (comma >= 0 && dot >= 0) {
        char dec = comma > dot ? ',' : '.';
        char thou = dec == ',' ? '.' : ',';
        s = s.replace(String.valueOf(thou), "").replace(dec, '.');
    } else if (comma >= 0) {
        s = s.replace(",", ".");
    } else if (dot >= 0 && dot != s.lastIndexOf('.')) {
        s = s.replace(".", "");           // 1.234.567
    }
    try {
        double v = Double.parseDouble(s);
        if (Double.isNaN(v) || Double.isInfinite(v)) return def;
        return neg ? -v : v;
    } catch (NumberFormatException e) {
        return def;
    }
}
```

6. **Uzun mətn.** `MAX_TEXT`-dən sonra `InputFilter.LengthFilter`.
7. **Düstur xətası.** `#DIV/0!`, `#CIRC!`, `#AD?`, `#ERR` kimi kodlar xanada
   qırmızı mətnlə göstərilir, yekun hesablanmır, exportda həmin xana boş
   buraxılır və hesabatın sonunda qeyd olunur.
8. **Decimal dəqiqliyi.** Daxildə `double`, göstərişdə 2 onluq. Pul
   yuvarlaqlaşdırması `BigDecimal.setScale(2, HALF_UP)` ilə, yalnız göstəriş və
   exportda. Cəmlər yuvarlaqlaşdırılmamış dəyərlərdən hesablanır, sətirlərin
   cəmi ilə yekun arasında 0,01 fərq ola bilər, bu, sənəddə qeyd olunur.

### 6. Formula barı və düsturlar

Formula barı üç hissədən ibarətdir:

```
[ B4 · Say ] [fx] [ ={say}*{qiymet}                    ] [✓]
```

- **Ünvan çipi:** `A1` üslubunda sütun hərfi + sətir nömrəsi, yanında sütun adı.
- **fx:** toxunuşda `=` əlavə edir və redaktora fokus verir.
- **Redaktor:** cari xananın xam mətnini və ya düsturunu göstərir. Uzun düstur
  üfüqi sürüşür (`setHorizontallyScrolling(true)`).
- **Canlı önizləmə (P1):** sağda kiçik boz rəngdə hesablanmış dəyər.
- **✓ / IME Done:** düsturu parse edir, xəta varsa xananı qırmızı edir,
  uğurlu olduqda modelə yazır və aşağı sətrə keçir.
- **✗ / Escape:** dəyişikliyi ləğv edir, əvvəlki dəyəri bərpa edir.
- **"Düsturları göstər" rejimi (P1):** bütün düstur sütunlarında nəticə yerinə
  düstur mətni göstərilir. Excel-də `Ctrl+`` analoqu. Toolbar menyusunda.

Düstur sintaksisi:

```
expr    := term (('+'|'-') term)*
term    := unary (('*'|'/') unary)*
unary   := ('-'|'+')? primary
primary := number | '{' id '}' | '(' expr ')' | func '(' args ')'
func    := SUM | ROUND | MIN | MAX | IFERROR
args    := expr (';' expr)*
number  := rəqəmlər, onluq ayırıcı ',' və ya '.'
```

- Arqument ayırıcısı `;`-dir, çünki `,` onluq ayırıcıdır (AZ locale).
- `{say}` cari sətrin `say` sütununun dəyəridir.
- `SUM(cem)` bütün sətirlərin `cem` sütununun cəmidir.
- `SUM({cem})` cari sətirdə birdən çox dəyər olmadığı üçün eyni dəyəri verir,
  qarışıqlığın qarşısını almaq üçün sənədləşdirilir.
- Düstur mühərriki rekursiyanı dərinlik limiti (64) ilə məhdudlaşdırır,
  dövri istinadı `visiting` çoxluğu ilə aşkarlayır.
- `ScriptEngine`, `eval`, refleksiya istifadə edilmir. Yalnız öz parseri.

```java
// Formula.java (saf Java)
static final class Ctx {
    final java.util.Map<String, Double> row = new java.util.HashMap<>();
    final java.util.Map<String, Double> sums = new java.util.HashMap<>();
}
static double eval(String src, Ctx ctx) throws FormulaError { ... }
```

Standart sütun düsturları:

| Şablon | Sütunlar | Cəm düsturu |
|---|---|---|
| Boş | Ad, Ölçü 1, Ölçü 2, Say, Vahid qiymət, Cəm, Qeyd | `={say}*{qiymet}` |
| Beton | Ad, Uzunluq (m), En (m), Say, Vahid qiymət, Cəm | `={say}*{uzunluq}*{en}*{qiymet}` |
| Çeper | Ad, Uzunluq (m), Hündürlük (m), Say, Vahid qiymət, Cəm | `={say}*{uzunluq}*{hundurluk}*{qiymet}` |

Yekun bloku:

```
Ara cəm      = SUM(cem)
Endirim      = Ara cəm * endirim% / 100
ƏDV bazası   = Ara cəm - Endirim
ƏDV          = ƏDV bazası * edv% / 100
Yekun        = ƏDV bazası + ƏDV
```

### 7. Sətir və sütun əməliyyatları

- **Sətir əlavə:** toolbar `+` düyməsi seçilmiş sətrin altına boş sətir əlavə
  edir. Sətir nömrəsi menyusunda "Üstünə" variantı var.
- **Sətir sil:** ən azı bir sətir qalmalıdır. Silinən sətir undo üçün jurnalda
  saxlanılır (tam surəti ilə).
- **Dublikat:** sətirin bütün xam dəyərləri kopyalanır, dərhal altına yazılır.
- **Sütun eni (P1):** başlıqdakı 12dp ayırıcıya toxunub sağa/sola sürüşdürmə.
  Min 48dp, max 280dp. En `Sheet` modelində saxlanılır, exportda XLSX sütun
  eninə çevrilir. Sürüşdürmə zamanı yalnız başlıq və sətir `LayoutParams.width`
  dəyişir, tam yenidən qurma edilmir.
- **Sütun gizlət (P2):** modeldə `visible=false`, exportda sütun atlanır.
- **Şablon dəyişmə:** "Beton" və ya "Çeper" seçildikdə sütunlar yenidən qurulur,
  mövcud sətirlərin uyğun sütunları saxlanılır, uyğun olmayanlar silinir.
  Əməliyyat əvvəl təsdiq dialoqu tələb edir və undo olunur.

### 8. Clipboard və TSV

- **Kopyalama:** `ClipboardManager.setPrimaryClip(ClipData.newPlainText("Setka", tsv))`.
  Çoxhüceyrəli seçim sətirləri `\n`, sütunları `\t` ilə birləşdirir.
- **Yapışdırma:** `getPrimaryClip()` yalnız istifadəçi "Yapışdır" düyməsinə
  toxunduqda oxunur (Android 10+ fon clipboard məhdudiyyəti).
- **Parser:** əvvəlcə TSV, əgər tək sütundursa CSV (dırnaq qaydaları ilə),
  əgər tək dəyərdirsə bir xana. Excel/Google Sheets TSV verir, buna görə TSV
  əsas yoldur.
- **Genişlənmə:** yapışdırılan blok cari sərhədləri aşırsa, lazımi qədər sətir
  avtomatik əlavə olunur. Sütun sayı `MAX_COLS`-u aşırsa, artıq sütunlar
  yapışdırılmır və istifadəçiyə xəbərdarlıq göstərilir.
- **Üst-üstə düşmə:** hədəf xanaların bəziləri doludursa, "3 xana əvəz
  olunacaq, davam?" dialoqu. Təsdiqdən sonra tək undo addımı.
- **Ölçü limiti:** 100 000 simvoldan böyük clipboard məzmunu yapışdırılmır,
  "çox böyükdür" mesajı. Clipboard Binder limiti və UI donmasının qarşısı.
- **Normalizasiya:** hər xana `Num.parse` və ya `Tsv.clean` ilə təmizlənir,
  `\r` silinir, `\u00A0` boşluğa çevrilir.

```java
// Tsv.java (saf Java)
static java.util.List<String[]> parse(String text) { ... }
static String join(java.util.List<String[]> block) { ... }
```

### 9. Undo / redo

Snapshot hər dəyişiklikdə bütün cədvəli kopyalamaq 500 sətirdə bahalıdır.
Ona görə əməliyyat jurnalı:

```java
interface Change {
    void undo(Sheet s);
    void redo(Sheet s);
}
final class CellEdit implements Change { int row, col; String before, after; ... }
final class RowInsert implements Change { int index; Row row; ... }
final class RowDelete implements Change { int index; Row row; ... }
final class BlockPaste implements Change { int row, col; String[][] before, after; ... }
final class TotalsEdit implements Change { double beforeDiscount, afterDiscount, ... }
```

- `UndoStack` iki `ArrayDeque<Change>`, maksimum 50 əməliyyat və ya 2 MB.
- Hüceyrə redaktəsində coalescing: eyni xanada fokus itənə qədər ardıcıl
  dəyişikliklər bir `CellEdit` kimi saxlanılır. Fokus dəyişəndə və ya 700 ms
  fasilədən sonra commit olunur.
- Sətir əlavə/silmə, yapışdırma, şablon dəyişmə hər biri tək addımdır.
- UI: toolbar-da `Geri` və `Təkrar` oxları, mümkün olmayanda `alpha=0.35`.
- Undo zamanı seçim həmin xanaya qaytarılır və formula barı yenilənir.
- Undo tarixçəsi fayla yazılmır, tətbiq bağlananda sıfırlanır.
- `onPause` zamanı açıq redaktor commit olunur ki, yarımçıq dəyişiklik itməsin.

### 10. Saxlama

- Fayl: `getFilesDir()/smeta.tsv`.
- Format: başlıq sətirləri `#setka-sheet=1`, `#title=...`, `#discount=...`,
  `#vat=...`, sonra `#columns=` və hər sütun üçün `id|title|type|width|formula|suffix`,
  sonra `#rows`, sonra hər sətir üçün `\t` ilə ayrılmış escaped dəyərlər.
- Escape: `\\`, `\t`, `\n` ardıcıllıqları. Bu format saf Java ilə oxunur,
  `org.json` lazım deyil, `test.sh`-də yoxlanıla bilər.
- Atomik yazı:

```java
File tmp = new File(dir, "smeta.tsv.tmp");
try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), UTF_8)) {
    SheetStore.write(sheet, w);
}
if (!tmp.renameTo(target)) { /* köhnəni sil, yenidən cəhd */ }
```

- Autosave: hər dəyişiklikdən sonra 600 ms debounce, `Handler`
  (`Looper.getMainLooper()`). `onPause` və `onStop`-da dərhal flush.
- `Prefs`-dən ayrı saxlanılır, çünki `Prefs.resetValues()` versiya dəyişəndə
  hər şeyi silir. Bu, G11-in əsas səbəbidir.
- Yükləmə xətası: fayl zədəlidirsə, `smeta.tsv.bak`-a keçid, o da yoxdursa
  boş smeta və toast. Səssiz itki olmamalıdır.
- Miqrasiya: gələcək format dəyişikliyində `#setka-sheet=2` və köhnəni oxuyan
  adapter. Naməlum açar sətirləri ignore edilir.

### 11. Accessibility və dil

- Hər xana üçün `contentDescription`: "B4, Say, 3". `TextView` üçün
  `setContentDescription`.
- Toxunma hədəfi ən azı 44dp, tövsiyə 48dp.
- Şrift ölçüsü sistem ayarına uyğun (`sp`), lakin cədvəl sətir hündürlüyü
  sabit qaldığı üçün böyük şriftdə mətn kəsilir. P1-də `rowHeight` 44/52/60
  seçimləri.
- Cədvəl gövdəsi `setLayoutDirection(LAYOUT_DIRECTION_LTR)`, çünki rəqəmlər
  və düsturlar LTR-dir. Başlıqlar və mətn xanaları AZ üçün normal qalır.
- `strings.xml`-ə bütün yeni mətnlər əlavə olunur, kodda sərt mətn yazılmır.
- "Geri" düyməsi yalnız redaktor açıq olduqda redaktoru bağlayır, sonra
  activity-ni bitirmir. Bu, `onBackPressed` ilə idarə olunur (deprecated,
  lakin AndroidX olmadan ən sadə yol).

---

## İxrac

### 1. Ümumi axın

```
[İxrac] → dialoq: format (CSV / XLSX / PDF), əhatə (bütün smeta / seçim)
        → fon thread: cacheDir/exports/smeta-YYYYMMDD-HHmm.<ext>
        → nəticə: [Paylaş] [Faylı saxla] [Bağla]
```

- Bütün yazma işləri fon thread-ində (`new Thread(...)`), UI yalnız progress
  və nəticə göstərir. `AsyncTask` istifadə olunmur (deprecated).
- Fayl adı: `smeta-2026-12-01-1046.csv`. Tarix `SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US)`.
- `cacheDir/exports` hər exportdan əvvəl təmizlənir (köhnə fayllar yığılmasın).
- Nəticə dialoqunda fayl ölçüsü, sətir sayı və xəta sayı göstərilir.
- Xəta olarsa `Toast` + log, yarımçıq fayl silinir.

### 2. CSV

- Kodlaşdırma: UTF-8, faylın əvvəlində BOM `\uFEFF` (Excel Azərbaycan
  mətnini düzgün açsın).
- Ayırıcı: `;` (AZ/RU Excel default). Onluq: `,`.
- Alternativ "Universal" rejimi: `,` ayırıcı, `.` onluq. Bu, Google Sheets və
  proqramçı alətləri üçün. İstifadəçi dialoqda seçir, default `;`.
- Qaydalar (RFC 4180): dırnaq, ayırıcı, sətir sonu olan sahələr dırnağa alınır,
  daxili dırnaq ikiqat yazılır (`"` → `""`).
- Başlıq bloku:

```csv
"Setka Hesabı";"Smeta";"2026-12-01"
"İş / məhsul";"Ölçü 1 (m)";"Ölçü 2 (m)";"Say";"Vahid qiymət (₼)";"Cəm (₼)"
"Armatur tor";3;0,75;12;1,65;19,80
...
"Ara cəm";;;;19,80
"Endirim %";0;;;0,00
"ƏDV %";18;;;3,56
"Yekun";;;;23,36
```

- Rəqəmlər `Num.format(v, 2)` ilə, amma **locale-dən asılı olmayaraq** sabit
  qayda ilə yazılır. `Ui.n()` default locale istifadə edir, export üçün
  istifadə edilməməlidir.
- **Formula injection qoruması:** mətn xanası `=`, `+`, `-`, `@`, `\t`, `\r`
  ilə başlayırsa, qarşısına `'` qoyulur. Excel bunu mətn kimi göstərir.
  Bu, xüsusilə başqa istifadəçidən gələn yapışdırılmış məlumat üçün vacibdir.
- Sətir sayı 500-ə qədər, fayl adətən 50 KB-dan kiçik.
- `Csv.java` saf Java olur, `StringBuilder` və ya `Writer` qəbul edir,
  `test.sh`-də yoxlanılır.

### 3. XLSX (AndroidX və kitabxana olmadan)

XLSX əslində ZIP arxivdir. Minimal işlək OOXML faylı üçün 5 əsas hissə,
stillərlə birlikdə 6 hissə kifayətdir:

```
[Content_Types].xml
_rels/.rels
xl/workbook.xml
xl/_rels/workbook.xml.rels
xl/worksheets/sheet1.xml
xl/styles.xml            (tövsiyə olunur: başlıq qalın, pul formatı)
```

`xl/sharedStrings.xml` lazım deyil, çünki `t="inlineStr"` istifadə olunur.
Bu, yaddaş və kod baxımından daha sadədir.

```java
// XlsxWriter.java (saf Java, java.util.zip)
static void write(Sheet s, OutputStream out) throws IOException {
    ZipOutputStream z = new ZipOutputStream(out, StandardCharsets.UTF_8);
    entry(z, "[Content_Types].xml", contentTypes());
    entry(z, "_rels/.rels", rootRels());
    entry(z, "xl/workbook.xml", workbook(s.title));
    entry(z, "xl/_rels/workbook.xml.rels", workbookRels());
    entry(z, "xl/styles.xml", styles());
    entry(z, "xl/worksheets/sheet1.xml", sheetXml(s));
    z.finish();
}
```

`sheet1.xml` quruluşu:

```xml
<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetViews>
    <sheetView workbookViewId="0">
      <pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>
    </sheetView>
  </sheetViews>
  <cols>
    <col min="1" max="1" width="5" customWidth="1"/>
    <col min="2" max="2" width="34" customWidth="1"/>
  </cols>
  <sheetData>
    <row r="1">
      <c r="A1" t="inlineStr" s="1"><is><t>İş / məhsul</t></is></c>
      <c r="B1" t="inlineStr" s="1"><is><t>Say</t></is></c>
    </row>
    <row r="2">
      <c r="A2" t="inlineStr"><is><t>Armatur tor</t></is></c>
      <c r="B2"><v>12</v></c>
    </row>
  </sheetData>
</worksheet>
```

Texniki detallar:

- `s` atributu `styles.xml`-dəki `cellXfs` indeksidir. Ən azı 3 stil:
  `0` default, `1` qalın başlıq + fon, `2` pul formatı `#,##0.00`.
- Sütun hərfi: `A..Z`, sonra `AA..AZ`. 12 sütun üçün sadə döngü kifayətdir.
- XML escape: `& < > " '`. Nəzarət simvolları (`\u0000-\u001F`) silinir,
  çünki XML 1.0 onlara icazə vermir.
- Rəqəm: `Double.toString` deyil, `BigDecimal` ilə 2 onluq, `.` onluq ayırıcı.
- Sətir nömrəsi 1-dən başlayır, başlıq 1-ci sətirdir, məlumat 2-dən.
- `dimension` elementi mütləq deyil, lakin bəzi ofis proqramları üçün
  `<dimension ref="A1:G12"/>` əlavə etmək tövsiyə olunur.
- `zip` entry adları ASCII-dir, `UTF-8` charset problemi yoxdur.
- Sıxılma: `ZipOutputStream` default `DEFLATED`, 500 sətir üçün fayl ~20 KB.
- Excel, WPS Office, Google Sheets, LibreOffice ilə açılış yoxlanmalıdır.
  Xüsusilə `styles.xml`-də `numFmtId` 164 kimi xüsusi formatlar bəzi
  proqramlarda problem yaradır, ona görə `0.00` (id 2) kimi standart
  formatlardan istifadə etmək daha təhlükəsizdir.
- Formula yazmaq (P2): `<c r="G2"><f>E2*F2</f><v>19.8</v></c>`. P0/P1-də
  yalnız nəticə dəyərləri yazılır, çünki düstur sintaksisimiz OOXML ilə
  tam uyğun deyil. Bu, istifadəçinin Excel-də düsturu görməməsi deməkdir,
  sənəddə qeyd olunur.
- `XlsxWriter` saf Java olduğu üçün `test.sh`-də yoxlanıla bilər: yazılan
  `ByteArrayOutputStream`-u `ZipInputStream` ilə açıb `sheet1.xml`-də
  gözlənilən sətirləri yoxlamaq.

### 4. PDF

`android.graphics.pdf.PdfDocument` API 19-dan mövcuddur, əlavə kitabxana
tələb etmir.

```java
PdfDocument doc = new PdfDocument();
PdfDocument.PageInfo info =
    new PdfDocument.PageInfo.Builder(595, 842, pageNo).create(); // A4, 72 dpi
PdfDocument.Page page = doc.startPage(info);
Canvas c = page.getCanvas();
Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
p.setTextSize(9f);
...
doc.finishPage(page);
doc.writeTo(outputStream);
doc.close();
```

Səhifə düzümü:

- A4 portret, 595 × 842 pt, kənar 36 pt.
- Başlıq: "Setka Hesabı · Smeta", tarix, səhifə nömrəsi.
- Cədvəl başlığı: boz fon, qalın 9pt.
- Sətirlər: 16 pt hündürlük, mətn `Paint.breakText` ilə kəsilir, sonunda `…`.
- Rəqəmlər sağa düzülür, pul 2 onluq, `₼` simvolu.
- Səhifə dolanda `finishPage` + yeni `startPage`, başlıq təkrarlanır.
- Sonda yekun bloku: ara cəm, endirim, ƏDV, yekun, qalın.
- Altlıq: "Səhifə X / Y" və tarix.
- Şrift: sistem `sans-serif`. Azərbaycan hərfləri (`ə`, `ş`, `ç`, `ğ`, `ı`,
  `ö`, `ü`) Roboto-da var, lakin cihazda yoxlanmalıdır. Əgər hansısa cihazda
  `ə` düzbucaqlı kimi görünərsə, alternativ olaraq `sans-serif` yerinə
  `Typeface.DEFAULT` yoxlanılır. Xüsusi TTF embedding P2-dir, çünki font
  parseri və APK ölçüsü tələb edir.
- PDF yaddaşı: `PdfDocument` səhifələri `writeTo`-ya qədər saxlayır. 100 səhifə
  təxminən 5-15 MB RAM istifadə edə bilər. Ona görə maksimum 100 səhifə
  (təxminən 2500 sətir) limiti qoyulur, artıq olduqda "PDF üçün çox böyükdür,
  XLSX istifadə edin" mesajı.
- `PdfDocument` `OutputStream` qəbul edir, birbaşa `cacheDir` faylına yazılır.

Alternativ (P1): `PrintManager` + `PrintDocumentAdapter`. Sistem çap dialoqu
"PDF kimi saxla" imkanı verir, fayl icazəsi lazım deyil, lakin istifadəçi
əlavə addım atır və avtomatik paylaşım yoxdur. Ona görə əsas yol birbaşa
`PdfDocument`, çap isə P2 əlavədir.

### 5. FileProvider problemi və həlli

**Problem:** `androidx.core.content.FileProvider` yoxdur (AndroidX yoxdur),
`android.support.v4.content.FileProvider` də yoxdur. `file://` URI ilə
`ACTION_SEND` API 24+ üzərində `FileUriExposedException` verir. Birbaşa
`/data/user/0/...` yolunu başqa tətbiq oxuya bilmir.

**Həll 1 (əsas): öz `ContentProvider`-i.**

```java
public final class ExportProvider extends ContentProvider {
    static final String AUTHORITY = "com.hzsetka.setka.export";

    static Uri uriFor(Context c, File f) {
        return new Uri.Builder().scheme("content")
                .authority(AUTHORITY).appendPath(f.getName()).build();
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        File dir = new File(getContext().getCacheDir(), "exports");
        File f = new File(dir, uri.getLastPathSegment());
        try {
            String base = dir.getCanonicalPath() + File.separator;
            if (!f.getCanonicalPath().startsWith(base)) {
                throw new FileNotFoundException("outside export dir");
            }
        } catch (IOException e) { throw new FileNotFoundException(); }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] proj, String sel,
                                  String[] args, String sort) {
        File f = new File(new File(getContext().getCacheDir(), "exports"),
                uri.getLastPathSegment());
        MatrixCursor c = new MatrixCursor(new String[]{
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    @Override public String getType(Uri uri) {
        String n = uri.getLastPathSegment();
        if (n.endsWith(".csv")) return "text/csv";
        if (n.endsWith(".xlsx"))
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (n.endsWith(".pdf")) return "application/pdf";
        return "application/octet-stream";
    }
    // onCreate, insert, update, delete: minimal / null
}
```

Manifest:

```xml
<provider
    android:name=".ExportProvider"
    android:authorities="com.hzsetka.setka.export"
    android:exported="false"
    android:grantUriPermissions="true" />
```

Paylaşım:

```java
Uri uri = ExportProvider.uriFor(this, file);
Intent send = new Intent(Intent.ACTION_SEND);
send.setType(mime);
send.putExtra(Intent.EXTRA_STREAM, uri);
send.setClipData(ClipData.newUri(getContentResolver(), file.getName(), uri));
send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
startActivity(Intent.createChooser(send, getString(R.string.share_file)));
```

- `exported=false` + `grantUriPermissions=true` birlikdə işləyir, çünki
  `FLAG_GRANT_READ_URI_PERMISSION` konkret URI üçün müvəqqəti icazə verir.
- `ClipData` vacibdir: bəzi tətbiqlər (Gmail, Telegram) yalnız `EXTRA_STREAM`
  ilə icazəni götürmür.
- `query` metodu `OpenableColumns` qaytarmalıdır, əks halda bəzi qəbul edən
  tətbiqlər fayl adını göstərə bilmir.
- Yol kənara çıxma qoruması (`canonicalPath` yoxlaması) mütləqdir.

**Həll 2: SAF (`ACTION_CREATE_DOCUMENT`).**

- `Intent.ACTION_CREATE_DOCUMENT`, `type=mime`, `EXTRA_TITLE=fayl adı`.
- `onActivityResult(requestCode, RESULT_OK, data)` → `data.getData()` content URI.
- `getContentResolver().openOutputStream(uri)` ilə cache faylını kopyala.
- Heç bir yaddaş icazəsi lazım deyil, API 19+ işləyir, istifadəçi yer seçir.
- `MainActivity`-də `onActivityResult` yoxdur, əlavə olunmalıdır. AndroidX
  `ActivityResultLauncher` yoxdur, klassik üsul istifadə olunur.
- Bu, "Faylı saxla" düyməsinin əsas yoludur. Paylaşım üçün Həll 1.

**Həll 3 (ehtiyat): `MediaStore.Downloads`.**

- API 29+: `ContentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)`,
  `IS_PENDING=1`, yaz, sonra `IS_PENDING=0`. İcazə lazım deyil.
- API 26-28: `WRITE_EXTERNAL_STORAGE` runtime icazəsi tələb olunur, köhnə
  və arzuolunmazdır. Ona görə yalnız API 29+ üçün istifadə olunur.
- Üstünlük: fayl "Yükləmələr" qovluğunda qalır, paylaşım üçün content URI var.
- Çatışmazlıq: media scanner ləngliyi, silmə idarəsi, fərqli davranış.

**Tövsiyə:** P0-da SAF + `ExportProvider`. `WRITE_EXTERNAL_STORAGE` icazəsi
əlavə etmə, çünki target API 34-də məhduddur və Play siyasəti baxımından
əsassız icazədir.

### 6. Ölçü və resurs limitləri

| Resurs | Limit | Səbəb |
|---|---:|---|
| Sətir | 500 | UI və PDF yaddaşı, real smeta üçün kifayət |
| Sütun | 12 | Telefon eni, horizontal scroll |
| Mətn xanası | 200 simvol | Yaddaş, export ölçüsü |
| Düstur | 300 simvol | Parser dərinliyi |
| Clipboard yapışdırma | 100 000 simvol | Binder və UI donması |
| CSV fayl | ~5 MB | Praktik limit, 500 sətirdə çox kiçik |
| XLSX fayl | ~5 MB | ZIP sıxılma sayəsində adətən <100 KB |
| PDF səhifə | 100 | `PdfDocument` RAM |
| Undo | 50 əməliyyat / 2 MB | Yaddaş |
| Autosave faylı | 1 MB | `filesDir`, JSON/TSV |
| `Intent` extras | 1 MB (Binder) | Fayl məzmunu əsla extras-a qoyulmur |

- `TransactionTooLargeException`-dən qaçmaq üçün yalnız `content://` URI
  ötürülür, fayl baytları yox.
- `OutOfMemoryError` ehtimalına qarşı export əvvəlində `Runtime.maxMemory()`
  yoxlanılır, PDF üçün 64 MB-dan az sərbəst yaddaş varsa XLSX təklif olunur.

### 7. Təhlükəsizlik

- **CSV formula injection:** yuxarıda təsvir olunan `'` prefiksi. Mətn
  xanaları exportda həmişə yoxlanılır.
- **Path traversal:** provider yalnız `cacheDir/exports` daxilində oxuyur,
  `canonicalPath` yoxlaması var.
- **İcazə:** provider `exported=false`, grant yalnız seçilmiş URI-yə.
- **Məxfilik:** export faylları `cacheDir`-də saxlanılır, paylaşımdan sonra
  istifadəçi "Təmizlə" ilə silə bilər, tətbiq bağlananda köhnə fayllar
  təmizlənir.
- **Xarici mətn:** yapışdırılan mətn HTML deyil, düz mətn kimi qəbul edilir,
  heç bir `Html.fromHtml` istifadə olunmur.

---

## Tətbiq addımları

### Fayl xəritəsi (yeni və dəyişən)

| Fayl | Növ | Təxmini LOC | Prioritet |
|---|---|---:|---|
| `src/.../Sheet.java` | yeni, saf Java | 220 | P0 |
| `src/.../SheetEngine.java` | yeni, saf Java | 320 | P0 |
| `src/.../Formula.java` | yeni, saf Java | 260 | P0/P1 |
| `src/.../Num.java` | yeni, saf Java | 90 | P0 |
| `src/.../Tsv.java` | yeni, saf Java | 130 | P0/P1 |
| `src/.../Csv.java` | yeni, saf Java | 90 | P0 |
| `src/.../XlsxWriter.java` | yeni, saf Java | 300 | P1 |
| `src/.../SheetStore.java` | yeni, Android IO | 160 | P0 |
| `src/.../ExportProvider.java` | yeni | 110 | P0 |
| `src/.../Exporter.java` | yeni, Android | 240 | P0/P1 |
| `src/.../PdfWriter.java` | yeni, Android | 280 | P1 |
| `src/.../SheetScreen.java` | yeni, UI | 700 | P0 |
| `src/.../MainActivity.java` | dəyişir | +80 | P0 |
| `res/values/strings.xml` | dəyişir | +70 sətir | P0 |
| `AndroidManifest.xml` | dəyişir | +6 sətir | P0 |
| `test/.../SheetTest.java` | yeni | 250 | P0 |
| `test.sh` | dəyişir | +10 sətir | P0 |
| `README.md` | dəyişir | +20 sətir | P1 |

Ümumi yeni kod: təxminən 2500-2800 sətir. P0 hissəsi ~1400 sətir.

### P0: işlək smeta və CSV (1 buraxılış)

**Addım 0. Hazırlıq (0,5 gün)**

1. `plans/02-excel.md`-i oxu, mövcud `Ui` üslubunu qoru.
2. `version.properties`-də `VERSION_CODE=12`, `VERSION_NAME=2.1` planla,
   amma kod dəyişikliyi ilə birlikdə artır.
3. `strings.xml`-ə yeni açarları əlavə et: `tab_smeta`, `smeta_title`,
   `col_name`, `col_dim1`, `col_dim2`, `col_qty`, `col_unit_price`, `col_total`,
   `col_note`, `row_add`, `row_delete`, `row_duplicate`, `undo`, `redo`,
   `formula_bar`, `invalid_cells`, `export`, `export_csv`, `export_xlsx`,
   `export_pdf`, `share_file`, `save_file`, `totals_subtotal`, `totals_discount`,
   `totals_vat`, `totals_grand`, `confirm_overwrite`, `confirm_delete_row`,
   `clipboard_too_large`, `export_failed`, `export_done`, `no_rows`.
4. `Ui.java`-ya yalnız lazım olan köməkçiləri əlavə et: `frame(Context)`,
   `fixedWidth(int dp)`, `errorBox(Context)`. Mövcud metodları dəyişmə.

**Addım 1. Saf model və testlər (1,5 gün)**

1. `Sheet.java`: `Column`, `Row`, limitlər, `copy()`, `addRow`, `insertRow`,
   `removeRow`, `setValue`, `value(row, colId)`.
2. `Num.java`: `parse`, `format`, `round2`, `isValid`. Yuxarıdakı alqoritm.
3. `Formula.java`: tokenizer, parser, `Ctx`, `FormulaError`. Əvvəlcə yalnız
   `+ - * /`, mötərizə, `{id}`, ədəd. Sonra `SUM`, `ROUND`.
4. `SheetEngine.java`: hər sətir üçün `Ctx` qurur, sütun düsturlarını
   hesablayır, xətaları toplayır, yekunları hesablayır.
   `Result { double[][] values; String[][] errors; double subtotal, discount, vat, grand; }`.
5. `SheetTest.java`: ən azı 20 test:
   - `Num.parse("1 234,56") == 1234.56`
   - `Num.parse("1.234,56") == 1234.56`
   - `Num.parse("1,234.56") == 1234.56`
   - `Num.parse("12 ₼") == 12`
   - `Num.parse("abc", 0) == 0`
   - `Formula.eval("2+3*4") == 14`
   - `Formula.eval("(2+3)*4") == 20`
   - `{say}*{qiymet}` düzgün nəticə
   - dövri istinad `#CIRC!`
   - sıfıra bölmə `#DIV/0!`
   - `SUM` sütun cəmi
   - mənfi ədəd, onluq vergül, çox boşluq
6. `test.sh`-ə yeni faylları əlavə et:

```bash
javac -d "$OUT" \
  "$ROOT/src/com/hzsetka/setka/Calc.java" \
  "$ROOT/src/com/hzsetka/setka/Num.java" \
  "$ROOT/src/com/hzsetka/setka/Sheet.java" \
  "$ROOT/src/com/hzsetka/setka/Formula.java" \
  "$ROOT/src/com/hzsetka/setka/SheetEngine.java" \
  "$ROOT/src/com/hzsetka/setka/Tsv.java" \
  "$ROOT/src/com/hzsetka/setka/Csv.java" \
  "$ROOT/test/com/hzsetka/setka/CalcTest.java" \
  "$ROOT/test/com/hzsetka/setka/SheetTest.java"
java -cp "$OUT" com.hzsetka.setka.CalcTest
java -cp "$OUT" com.hzsetka.setka.SheetTest
```

Qəbul meyarı: `./test.sh` "ALL TESTS PASSED" verir, heç bir Android importu
saf siniflərdə yoxdur.

**Addım 2. `SheetScreen` UI skeleti (2 gün)**

1. `SheetScreen` `FrameLayout` qaytarır, içində yuxarıdakı struktur.
2. Toolbar: undo/redo, `+`, menyu, ixrac. Düymələr `Ui.bold` + `Ui.box`,
   mövcud üslubda.
3. Formula barı: ünvan `TextView`, `fx` `TextView`, `EditText`
   (`Ui.field`-ə bənzər, lakin `singleLine=false` deyil, üfüqi sürüşən),
   `✓` `TextView`.
4. Başlıq sətri modeldən qurulur, enlər `Column.widthDp`.
5. Gövdə: hər sətir üçün `LinearLayout`, xanalar `TextView`. 5 boş sətir.
6. Seçim: `selectedRow`, `selectedCol`, fon dəyişikliyi, formula barının
   yenilənməsi.
7. Sətir əlavə/silmə/dublikat, yekun bloku.
8. Klaviatura: `IME_ACTION_NEXT`, `IME_ACTION_DONE`, redaktor bağlanması.
9. `MainActivity`: `screens` massivini 4-ə çıxar, `buildTabs` etiketlərinə
   "Smeta" əlavə et, `showTab` indekslərini yoxla, `recalcAll`-a smeta
   hesablamasını əlavə et.

Qəbul meyarı: tətbiq açılır, Smeta tabında 5 sətir görünür, xana seçilir,
dəyər yazılır, cəm dərhal yenilənir, sətir əlavə/silmə işləyir, tablar
arasında keçid pozulmur.

**Addım 3. Saxlama və undo (1 gün)**

1. `SheetStore.write/read` TSV formatı, atomik yazı, `filesDir`.
2. `SheetScreen`-də autosave debounce, `onPause` flush.
3. `UndoStack` və `Change` sinifləri. Hüceyrə redaktəsində coalescing.
4. Toolbar düymələrinin vəziyyəti.
5. `onCreate`-da yükləmə, xəta halında boş smeta + toast.
6. `Prefs.resetValues` ilə heç bir əlaqə yoxdur, bunu kod şərhində qeyd et.

Qəbul meyarı: tətbiqi öldürüb açanda smeta qalır, versiya dəyişikliyi
simulyasiyası (`prefsVersion` fərqi) smetanı silmir, undo 10 addım geri
qaytarır.

**Addım 4. Validasiya və clipboard (1 gün)**

1. `Num.parse` bütün girişlərdə istifadə olunur, `Ui.num` yalnız köhnə
   ekranlarda qalır.
2. Sütun tipinə görə `InputFilter` və `InputType`.
3. Xəta fonu, alt panel, "ilk xətaya keç" davranışı.
4. `ClipboardManager` copy/paste, TSV parser, təsdiq dialoqu.
5. `TsvTest` əlavə testlər.

Qəbul meyarı: `12,5`, `12.5`, `1 234,56` qəbul olunur, `12,5,6` rədd edilir
və qırmızı göstərilir, Excel-dən 3×4 blok yapışdırılır, undo bir addımda
geri qaytarır.

**Addım 5. CSV + paylaşım (1 gün)**

1. `Csv.java`: RFC 4180, `;`/`,` rejimi, BOM, injection qoruması.
2. `ExportProvider` + manifest.
3. `Exporter.exportCsv(Sheet, File)` və `share(File)`.
4. İxrac dialoqu: format, əhatə, "Paylaş" / "Saxla".
5. SAF `ACTION_CREATE_DOCUMENT` + `onActivityResult`.
6. Xəta idarəsi: yazma uğursuz, yer yox, provider tapılmadı.

Qəbul meyarı: CSV Excel-də Azərbaycan hərfləri ilə açılır, sütunlar düzgün
bölünür, onluq vergüllə görünür, Gmail/Telegram/WhatsApp ilə paylaşılır,
"Faylı saxla" ilə seçilmiş qovluğa yazılır.

**Addım 6. P0 sınaq və buraxılış (1 gün)**

- `./test.sh`, `./build.sh`.
- API 26, 29, 33/34 emulyator/real cihaz.
- 500 sətir stress testi.
- CSV-ni Excel, LibreOffice, Google Sheets-də aç.
- `version.properties`, `version.json`, README yenilə.

### P1: peşəkar cədvəl (növbəti buraxılış)

1. **XLSX** (`XlsxWriter`, `Exporter`), dialoqda üçüncü format, testlər.
2. **PDF** (`PdfWriter`), səhifələmə, AZ hərfləri sınağı.
3. **Çoxhüceyrəli seçim** (sürüşdürmə), aralıq copy/paste.
4. **Sütun eni** sürüşdürmə, enin saxlanması, XLSX-ə ötürülməsi.
5. **Şablonlar**: Boş / Beton / Çeper, mövcud `Calc` ilə əlaqə.
   "Beton ekranından smetaya köçür" düyməsi.
6. **Klaviatura**: fiziki Tab/Enter, `nextFocusForward`, redaktorun
   avtomatik sürüşməsi.
7. **"Düsturları göstər"** rejimi, formula barında canlı önizləmə.
8. **Xəta paneli**: ilk xətaya keçid, exportdan əvvəl xəbərdarlıq.
9. **Accessibility**: contentDescription, 48dp hədəf, böyük şrift sınağı.
10. **Autosave göstəricisi**: "Saxlanıldı · 10:46".

### P2: genişlənmə

1. `Canvas` əsaslı `SheetView` (10 000 sətir).
2. Dondurulmuş ilk sütun və başlıq, sürüşdürmə kölgələri.
3. Çap (`PrintManager` + `PrintDocumentAdapter`).
4. Çoxlu smeta faylı, adlandırma, silmə, duplikat.
5. Şirkət başlığı, loqo, müştəri adı, smeta nömrəsi.
6. XLSX-də real düsturlar (`<f>`), sütun formatları, birləşdirilmiş
   yekun xanaları.
7. Avtomatik sütun eni (`Paint.measureText`).
8. `Calc.ceper`-də ayrı `cellH` dəstəyi və smeta şablonunda istifadə.
9. Bulud sinxronizasiyası yoxdur, yalnız yerli fayl export/import.

### Test planı

**Avtomatik (saf Java, `test.sh`):**

- `NumTest`: 20 giriş variantı.
- `FormulaTest`: prioritet, mötərizə, dövri istinad, bölmə sıfır, SUM,
  ROUND, mənfi, boş.
- `SheetEngineTest`: 3 sətirli smeta, yekun, endirim, ƏDV, sütun düsturu,
  override.
- `TsvTest`: TSV/CSV parse, dırnaq, sətir sonu, boş xana, böyük blok.
- `CsvTest`: quoting, BOM, `;`/`,`, injection.
- `XlsxTest`: ZIP entry adları, `sheet1.xml` məzmunu, XML escape.
- `UndoTest`: əməliyyatların geri/qaytarılması, coalescing.

**Manual matris:**

| Ssenari | API 26 | API 29 | API 34 |
|---|---|---|---|
| Smeta açılışı, 5 sətir | ☐ | ☐ | ☐ |
| 50 sətir scroll | ☐ | ☐ | ☐ |
| 500 sətir performans | ☐ | ☐ | ☐ |
| Klaviatura Next/Done | ☐ | ☐ | ☐ |
| Excel-dən 4×5 yapışdırma | ☐ | ☐ | ☐ |
| CSV Excel/WPS/Sheets | ☐ | ☐ | ☐ |
| XLSX Excel/WPS/Sheets | ☐ | ☐ | ☐ |
| PDF AZ hərfləri | ☐ | ☐ | ☐ |
| Gmail/Telegram/WhatsApp paylaşım | ☐ | ☐ | ☐ |
| SAF saxla, yenidən aç | ☐ | ☐ | ☐ |
| Tətbiqi öldür, smeta qalır | ☐ | ☐ | ☐ |
| Versiya yeniləməsi smetanı silmir | ☐ | ☐ | ☐ |
| Undo 20 addım | ☐ | ☐ | ☐ |
| RTL cihaz, LTR cədvəl | ☐ | ☐ | ☐ |

### `MainActivity` inteqrasiyası (dəqiq dəyişikliklər)

1. `screens` massivi:

```java
View sheet = new SheetScreen(this).build();
screens = new View[]{beton, ceper, sheet, settings};
```

2. `buildTabs` etiketləri:

```java
String[] labels = {
    getString(R.string.tab_beton),
    getString(R.string.tab_ceper),
    getString(R.string.tab_smeta),
    getString(R.string.tab_settings)
};
```

3. `showTab` `screens.length` istifadə etdiyi üçün avtomatik uyğunlaşır,
   amma `tabs` uzunluğu da `labels.length` olmalıdır. Mövcud kod bunu edir.
4. `recalcAll()`-a `sheetScreen.recalc()` əlavə et və ya `SheetScreen`
   öz hesablamasını `onResume`-da etsin.
5. `onPause`-da `sheetScreen.flush()` çağır.
6. `onActivityResult` əlavə et, SAF nəticəsini `Exporter`-ə ötür.
7. `onBackPressed`-da açıq redaktor varsa bağla, yoxsa `super`.
8. `VERSION_CODE`/`VERSION_NAME`-i `version.properties` ilə sinxronlaşdır.
   İdeal halda `build.sh` bu iki dəyəri `BuildConfig` kimi generasiya edir,
   lakin hazırda əl ilədir, sənəddə qeyd olunur.

### `AndroidManifest.xml` dəyişikliyi

```xml
<provider
    android:name=".ExportProvider"
    android:authorities="com.hzsetka.setka.export"
    android:exported="false"
    android:grantUriPermissions="true" />
```

Yeni icazə lazım deyil: SAF heç bir yaddaş icazəsi tələb etmir, provider
yalnız öz cache qovluğunu paylaşır.

### Kod nümunələri (istinad üçün)

**Sütun tərifi:**

```java
Sheet.Column c = new Sheet.Column("cem", "Cəm (₼)", Sheet.TYPE_FORMULA);
c.formula = "={say}*{qiymet}";
c.decimals = 2;
c.widthDp = 100;
c.suffix = "₼";
sheet.columns.add(c);
```

**Xana dəyərinin göstərilməsi:**

```java
String display(Sheet s, SheetEngine.Result r, int row, int col) {
    Sheet.Column c = s.columns.get(col);
    if (r.errors[row][col] != null) return r.errors[row][col];
    if (c.type == Sheet.TYPE_FORMULA || c.type == Sheet.TYPE_NUMBER
            || c.type == Sheet.TYPE_MONEY) {
        return Num.format(r.values[row][col], c.decimals) + " " + c.suffix;
    }
    return s.rows.get(row).raw[col];
}
```

**Sətir əlavə etmə (undo ilə):**

```java
void insertRow(int index) {
    Sheet.Row r = new Sheet.Row(sheet.columns.size());
    sheet.rows.add(index, r);
    undo.push(new RowInsert(index, r));
    rebuildBody();
    select(index, 0);
}
```

**Export seçimi:**

```java
void export(Format fmt, boolean all) {
    new Thread(() -> {
        try {
            File f = Exporter.write(this, sheet, fmt, all);
            runOnUiThread(() -> showExportDialog(f, fmt));
        } catch (Exception e) {
            runOnUiThread(() -> toast(getString(R.string.export_failed)));
        }
    }, "export").start();
}
```

### Sənədləşdirmə

- `README.md`-yə "Smeta" bölməsi: sütunlar, düsturlar, ixrac formatları,
  fayl paylaşımı, limitlər.
- `plans/02-excel.md` bu sənəd olaraq qalır, gələcək dəyişikliklər burada
  izlənir.
- `version.json` qeydlərində yeni funksiyalar qısa yazılır.
- Kod şərhləri Azərbaycan dilində, mövcud üslubda.

---

## Risklər

| # | Risk | Ehtimal | Təsir | Azaltma |
|---|---|---|---|---|
| R1 | `PdfDocument` yaddaşı 500 sətirdə OOM | Orta | Yüksək | 100 səhifə limiti, XLSX təklifi, `maxMemory` yoxlaması |
| R2 | AndroidX `FileProvider` yoxdur, paylaşım işləmir | Yüksək | Yüksək | Öz provider + SAF, 3 tətbiqdə manual test |
| R3 | Bəzi qəbul edən tətbiqlər `content://`-i açmır | Orta | Orta | `ClipData` + `EXTRA_STREAM`, SAF fallback, "Faylı saxla" |
| R4 | CSV ayırıcı/onluq locale qarışıqlığı | Yüksək | Orta | `;`/`,` seçimi, BOM, Excel/Sheets-də test |
| R5 | XLSX bəzi ofis proqramlarında açılmır | Orta | Yüksək | Minimal OOXML, standart stillər, 4 proqramda test |
| R6 | EditText redaktoru scroll zamanı yerdəyişir | Yüksək | Orta | Sürüşmədə redaktoru bağla, koordinatı yenilə |
| R7 | 500 sətir UI donması | Orta | Yüksək | Tək redaktor, TextView, sətir səviyyəsində yeniləmə |
| R8 | Autosave versiya yeniləməsində silinir | Orta | Yüksək | `Prefs`-dən ayrı fayl, test ssenarisi |
| R9 | Düstur parserində dövri istinad / sonsuz rekursiya | Orta | Yüksək | `visiting` çoxluğu, dərinlik limiti, testlər |
| R10 | Ondalıq yuvarlaqlaşdırma fərqi (sətir cəmi ≠ yekun) | Yüksək | Aşağı | Yuvarlaqlaşdırılmamış hesablama, sənədləşdirmə, 2 onluq göstəriş |
| R11 | AZ hərfləri PDF-də düzbucaqlı | Aşağı | Orta | `sans-serif` testi, lazım olsa `Typeface.DEFAULT`, P2 font embed |
| R12 | CSV formula injection | Orta | Yüksək | `'` prefiksi, bütün mətn xanalarında |
| R13 | Provider path traversal | Aşağı | Yüksək | `canonicalPath` yoxlaması, yalnız export qovluğu |
| R14 | Clipboard böyük məzmun UI donması | Orta | Orta | 100k simvol limiti, fon parse |
| R15 | `--release 8` məhdudiyyətləri (var, List.of, isBlank) | Orta | Aşağı | Kodda Java 8 API-ləri, `android.jar` API 26 yoxlaması |
| R16 | `resetValues` gələcəkdə smetanı silə bilər | Aşağı | Yüksək | Ayrı fayl, kod şərhi, test |
| R17 | RTL cihazda cədvəl tərs görünür | Orta | Orta | Gövdəyə `LAYOUT_DIRECTION_LTR`, manual test |
| R18 | Scope creep: Canvas grid, çoxlu smeta, bulud | Yüksək | Orta | P0/P1/P2 ciddi şəkildə ayır, hər buraxılışda bir format |
| R19 | `version.json`/APK sürüm uyğunsuzluğu | Orta | Orta | Buraxılış yoxlama siyahısı, `version.properties` tək mənbə |
| R20 | Vergi/qiymət dəyişikliyi (ƏDV 18% sabit) | Aşağı | Orta | ƏDV redaktə olunan sahə, default 18, saxlanılır |

### Kritik qərar nöqtələri

1. **Grid modeli:** hibrid TextView + tək redaktor P0 üçün seçilir. Əgər
   istifadəçi 1000+ sətir tələb edərsə, P2-də Canvas-a keçid planlaşdırılır.
2. **Düstur sintaksisi:** `{sütunId}` modeli seçilir, A1 istinadları P2-yə
   qalır. Bu, sətir əlavə/silməni sadələşdirir.
3. **XLSX-də düstur:** P1-də yalnız dəyərlər yazılır. İstifadəçi Excel-də
   düsturu görmək istəyirsə, P2-də `<f>` dəstəyi əlavə olunur.
4. **Paylaşım:** öz provider + SAF. `WRITE_EXTERNAL_STORAGE` əlavə edilmir.
5. **Saxlama:** `filesDir/smeta.tsv`, `Prefs` deyil. Bu qərar dəyişməməlidir.

---

## Əlavə: yekun buraxılış yoxlama siyahısı

- [ ] `./test.sh` keçir, yeni testlər daxil
- [ ] `./build.sh` keçir, APK imzalanır
- [ ] `version.properties` və `MainActivity` sabitləri uyğundur
- [ ] `version.json` `versionCode` artırılıb
- [ ] Smeta tabı 4-cü yerdədir, tab keçidi pozulmayıb
- [ ] 500 sətir stress testi keçir
- [ ] CSV Excel, WPS, Google Sheets-də açılır
- [ ] XLSX eyni üç proqramda açılır
- [ ] PDF AZ hərfləri ilə düzgün görünür
- [ ] Gmail, Telegram, WhatsApp paylaşımı işləyir
- [ ] SAF ilə saxlanan fayl yenidən açılır
- [ ] Tətbiq öldürüləndə smeta qalır
- [ ] Versiya yeniləməsi smetanı silmir
- [ ] Undo/redo 20 addım işləyir
- [ ] Xətalı xanalar qırmızı göstərilir, exportda xəbərdarlıq var
- [ ] CSV injection testi keçir
- [ ] RTL cihazda cədvəl LTR qalır
- [ ] README yenilənib
