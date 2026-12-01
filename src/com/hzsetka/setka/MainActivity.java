package com.hzsetka.setka;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;
import java.util.function.IntConsumer;

public class MainActivity extends Activity {
    static final int VERSION_CODE = 2;
    static final String VERSION_NAME = "1.1";

    private static final int[] SPACINGS = {10, 15, 20};
    private static final int[] WIRES = {6, 8, 10, 12};

    private TextView[] tabs;
    private FrameLayout content;
    private View[] screens;
    private TextView banner;

    private EditText bWidth, bLength, bLayers, bWaste, bPrice;
    private TextView bPriceLabel;
    private ChipRow bSpacing, bWire;
    private TextView rArea, rKgM2, rKg, rKgWaste, rPanels, rCost;

    private EditText cPerim, cHeight, cPanelW, cRows, cGates, cGateW, cPanelPrice, cPostPrice;
    private TextView cPanelLabel, cPostLabel;
    private TextView r2Panels, r2Posts, r2Wire, r2Brace, r2Cost;

    private Updater.Info availableUpdate;
    private Updater.Info pendingUpdate;
    private String bShareText = "";
    private String cShareText = "";
    private boolean checking = false;
    private boolean autoChecked = false;
    private boolean updatePrompted = false;

    @Override
    protected void attachBaseContext(Context base) {
        String lang = Prefs.lang(base);
        Locale locale = new Locale(lang);
        Locale.setDefault(locale);
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.setLocale(locale);
        super.attachBaseContext(base.createConfigurationContext(cfg));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);

        // Build screens first so result views exist before recalculating.
        View beton = buildBeton();
        View ceper = buildCeper();
        View settings = buildSettings();
        screens = new View[]{beton, ceper, settings};
        content = new FrameLayout(this);
        for (View s : screens) {
            content.addView(s, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        }

        setContentView(buildRoot());
        showTab(0);
        recalcAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingUpdate != null && canInstallPackages()) {
            Updater.Info info = pendingUpdate;
            pendingUpdate = null;
            downloadAndInstall(info);
            return;
        }
        if (!autoChecked && Prefs.autoCheck(this)) {
            autoChecked = true;
            checkForUpdate(false);
        }
    }

    // ---------------------------------------------------------------- root UI

    private View buildRoot() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout header = Ui.row(this);
        int hp = Ui.dp(this, 16);
        header.setPadding(hp, Ui.dp(this, 14), hp, Ui.dp(this, 8));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        header.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));

        LinearLayout titles = Ui.column(this);
        titles.setPadding(Ui.dp(this, 12), 0, 0, 0);
        titles.addView(Ui.bold(this, getString(R.string.app_name), 19f, Ui.TEXT));
        titles.addView(Ui.tv(this, getString(R.string.tagline), 11f, Ui.MUTED));
        header.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView refresh = Ui.tv(this, "↻", 19f, Ui.ACCENT);
        refresh.setGravity(Gravity.CENTER);
        refresh.setBackground(Ui.box(this, Ui.FIELD, 12, Ui.LINE));
        refresh.setPadding(Ui.dp(this, 11), Ui.dp(this, 7), Ui.dp(this, 11), Ui.dp(this, 7));
        refresh.setOnClickListener(v -> checkForUpdate(true));
        header.addView(refresh);

        root.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        banner = Ui.bold(this, "", 13f, Ui.ACCENT);
        banner.setBackground(Ui.box(this, 0x1AFFB020, 12, 0x55FFB020));
        banner.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        banner.setVisibility(View.GONE);
        banner.setOnClickListener(v -> {
            if (availableUpdate != null) showUpdateDialog(availableUpdate);
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = Ui.dp(this, 16);
        blp.rightMargin = Ui.dp(this, 16);
        blp.bottomMargin = Ui.dp(this, 8);
        root.addView(banner, blp);

        root.addView(buildTabs());

        root.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private View buildTabs() {
        LinearLayout wrap = Ui.row(this);
        wrap.setBackground(Ui.box(this, Ui.FIELD, 14, Ui.LINE));
        int p = Ui.dp(this, 4);
        wrap.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 16);
        lp.rightMargin = Ui.dp(this, 16);
        lp.bottomMargin = Ui.dp(this, 4);
        wrap.setLayoutParams(lp);

        String[] labels = {getString(R.string.tab_beton), getString(R.string.tab_ceper),
                getString(R.string.tab_settings)};
        tabs = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView t = Ui.tv(this, labels[i], 13f, Ui.MUTED);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
            final int idx = i;
            t.setOnClickListener(v -> showTab(idx));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            wrap.addView(t, tp);
            tabs[i] = t;
        }
        return wrap;
    }

    private void showTab(int index) {
        for (int i = 0; i < screens.length; i++) {
            boolean on = i == index;
            screens[i].setVisibility(on ? View.VISIBLE : View.GONE);
            tabs[i].setTextColor(on ? 0xFF12151A : Ui.MUTED);
            tabs[i].setBackground(on ? Ui.box(this, Ui.ACCENT, 10, 0) : null);
            tabs[i].setTypeface(null, on ? android.graphics.Typeface.BOLD
                    : android.graphics.Typeface.NORMAL);
        }
    }

    // ------------------------------------------------------------- beton tab

    private View buildBeton() {
        ScrollView sv = new ScrollView(this);
        LinearLayout v = Ui.column(this);
        int p = Ui.dp(this, 16);
        v.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 40));
        v.addView(subtitle(getString(R.string.beton_sub)));

        LinearLayout c1 = Ui.card(this);
        c1.setLayoutParams(topMargin(12));
        c1.addView(Ui.section(this, getString(R.string.sec_dims)));

        bWidth = Ui.field(this, "10");
        bLength = Ui.field(this, "10");
        bLayers = Ui.field(this, "1");
        bWaste = Ui.field(this, "5");

        LinearLayout r1 = Ui.row(this);
        r1.addView(Ui.labelled(this, getString(R.string.width_m), bWidth), weight(1f, 10));
        r1.addView(Ui.labelled(this, getString(R.string.length_m), bLength), weight(1f, 0));
        c1.addView(r1);

        LinearLayout r2 = Ui.row(this);
        r2.setPadding(0, Ui.dp(this, 10), 0, 0);
        r2.addView(Ui.labelled(this, getString(R.string.layers), bLayers), weight(1f, 10));
        r2.addView(Ui.labelled(this, getString(R.string.waste), bWaste), weight(1f, 0));
        c1.addView(r2);
        v.addView(c1);

        LinearLayout c2 = Ui.card(this);
        c2.setLayoutParams(topMargin(12));
        c2.addView(Ui.section(this, getString(R.string.sec_mesh)));

        c2.addView(Ui.tv(this, getString(R.string.spacing), 12f, Ui.MUTED));
        bSpacing = new ChipRow(new String[]{"10", "15", "20"}, 1, idx -> recalcBeton());
        c2.addView(bSpacing, topMargin(6));

        TextView wireLabel = Ui.tv(this, getString(R.string.wire), 12f, Ui.MUTED);
        wireLabel.setPadding(0, Ui.dp(this, 12), 0, 0);
        c2.addView(wireLabel);
        bWire = new ChipRow(new String[]{"6", "8", "10", "12"}, 1, idx -> recalcBeton());
        c2.addView(bWire, topMargin(6));

        LinearLayout priceRow = Ui.row(this);
        priceRow.setPadding(0, Ui.dp(this, 12), 0, 0);
        bPrice = Ui.field(this, trim(Prefs.f(this, "price_kg", 25f)));
        bPriceLabel = Ui.tv(this, getString(R.string.price_kg) + " ("
                + Prefs.curSymbol(this) + ")", 12f, Ui.MUTED);
        priceRow.addView(Ui.labelledView(this, bPriceLabel, bPrice), weight(1f, 0));
        c2.addView(priceRow);
        v.addView(c2);

        LinearLayout rc = Ui.card(this);
        rc.setLayoutParams(topMargin(12));
        rc.addView(Ui.section(this, getString(R.string.result)));
        TextView bigLabel = Ui.tv(this, getString(R.string.cost), 11f, Ui.MUTED);
        rCost = Ui.bold(this, "—", 27f, Ui.ACCENT);
        rc.addView(rCost);
        rc.addView(bigLabel);
        rArea = rowItem(rc, getString(R.string.area));
        rKgM2 = rowItem(rc, getString(R.string.kg_per_m2));
        rKg = rowItem(rc, getString(R.string.total_weight));
        rKgWaste = rowItem(rc, getString(R.string.weight_waste));
        rPanels = rowItem(rc, getString(R.string.panels));
        TextView note = Ui.tv(this, getString(R.string.note_panel), 11f, Ui.MUTED);
        note.setPadding(0, Ui.dp(this, 10), 0, 0);
        rc.addView(note);
        rc.addView(ghostButton(getString(R.string.share), () -> shareText(bShareText)),
                topMargin(12));
        v.addView(rc);

        watchAll(this::recalcBeton, bWidth, bLength, bLayers, bWaste, bPrice);
        sv.addView(v);
        return sv;
    }

    private void recalcBeton() {
        if (bWidth == null || rCost == null) return;
        int spacing = SPACINGS[bSpacing == null ? 1 : bSpacing.selected];
        int wire = WIRES[bWire == null ? 1 : bWire.selected];
        int layers = (int) Math.max(1, Math.min(4, Math.round(Ui.num(bLayers, 1))));
        double price = Ui.num(bPrice, 0);
        Calc.Beton r = Calc.beton(Ui.num(bWidth, 0), Ui.num(bLength, 0), layers,
                spacing, wire, Ui.num(bWaste, 5), price);
        Prefs.setF(this, "price_kg", (float) price);

        String cur = Prefs.curSymbol(this);
        rCost.setText(Ui.money(r.cost, cur));
        rArea.setText(Ui.n(r.area, 2) + " " + getString(R.string.m2));
        rKgM2.setText(Ui.n(r.kgPerM2, 2) + " " + getString(R.string.kg) + "/m²");
        rKg.setText(Ui.n(r.kg, 1) + " " + getString(R.string.kg));
        rKgWaste.setText(Ui.n(r.kgWaste, 1) + " " + getString(R.string.kg));
        rPanels.setText(r.panels + " " + getString(R.string.piece));

        bShareText = getString(R.string.beton_sub) + "\n"
                + Ui.n(Ui.num(bWidth, 0), 1) + " x " + Ui.n(Ui.num(bLength, 0), 1) + " m · "
                + layers + " " + getString(R.string.layers) + " · "
                + spacing + " cm · " + wire + " mm · "
                + getString(R.string.waste) + " %" + Ui.n(Ui.num(bWaste, 5), 0) + "\n"
                + getString(R.string.area) + ": " + Ui.n(r.area, 2) + " m²\n"
                + getString(R.string.weight_waste) + ": " + Ui.n(r.kgWaste, 1) + " kg\n"
                + getString(R.string.panels) + ": " + r.panels + " " + getString(R.string.piece) + "\n"
                + getString(R.string.cost) + ": " + Ui.money(r.cost, cur);
    }

    // ------------------------------------------------------------- ceper tab

    private View buildCeper() {
        ScrollView sv = new ScrollView(this);
        LinearLayout v = Ui.column(this);
        int p = Ui.dp(this, 16);
        v.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 40));
        v.addView(subtitle(getString(R.string.ceper_sub)));

        LinearLayout c1 = Ui.card(this);
        c1.setLayoutParams(topMargin(12));
        c1.addView(Ui.section(this, getString(R.string.sec_dims)));

        cPerim = Ui.field(this, "50");
        cHeight = Ui.field(this, "2");
        cPanelW = Ui.field(this, "2,5");
        cRows = Ui.field(this, "2");
        cGates = Ui.field(this, "0");
        cGateW = Ui.field(this, "3");

        LinearLayout r1 = Ui.row(this);
        r1.addView(Ui.labelled(this, getString(R.string.perimeter), cPerim), weight(1f, 10));
        r1.addView(Ui.labelled(this, getString(R.string.height), cHeight), weight(1f, 0));
        c1.addView(r1);

        LinearLayout r2 = Ui.row(this);
        r2.setPadding(0, Ui.dp(this, 10), 0, 0);
        r2.addView(Ui.labelled(this, getString(R.string.panel_width), cPanelW), weight(1f, 10));
        r2.addView(Ui.labelled(this, getString(R.string.brace_rows), cRows), weight(1f, 0));
        c1.addView(r2);

        LinearLayout r3 = Ui.row(this);
        r3.setPadding(0, Ui.dp(this, 10), 0, 0);
        r3.addView(Ui.labelled(this, getString(R.string.gates), cGates), weight(1f, 10));
        r3.addView(Ui.labelled(this, getString(R.string.gate_width), cGateW), weight(1f, 0));
        c1.addView(r3);
        v.addView(c1);

        LinearLayout c2 = Ui.card(this);
        c2.setLayoutParams(topMargin(12));
        c2.addView(Ui.section(this, getString(R.string.sec_prices)));

        cPanelPrice = Ui.field(this, trim(Prefs.f(this, "price_panel", 850f)));
        cPostPrice = Ui.field(this, trim(Prefs.f(this, "price_post", 450f)));
        cPanelLabel = Ui.tv(this, getString(R.string.panel_price) + " ("
                + Prefs.curSymbol(this) + ")", 12f, Ui.MUTED);
        cPostLabel = Ui.tv(this, getString(R.string.post_price) + " ("
                + Prefs.curSymbol(this) + ")", 12f, Ui.MUTED);
        LinearLayout r4 = Ui.row(this);
        r4.addView(Ui.labelledView(this, cPanelLabel, cPanelPrice), weight(1f, 10));
        r4.addView(Ui.labelledView(this, cPostLabel, cPostPrice), weight(1f, 0));
        c2.addView(r4);
        v.addView(c2);

        LinearLayout rc = Ui.card(this);
        rc.setLayoutParams(topMargin(12));
        rc.addView(Ui.section(this, getString(R.string.result)));
        TextView bigLabel = Ui.tv(this, getString(R.string.cost), 11f, Ui.MUTED);
        r2Cost = Ui.bold(this, "—", 27f, Ui.ACCENT);
        rc.addView(r2Cost);
        rc.addView(bigLabel);
        r2Panels = rowItem(rc, getString(R.string.panels));
        r2Posts = rowItem(rc, getString(R.string.posts));
        r2Wire = rowItem(rc, getString(R.string.wire_area));
        r2Brace = rowItem(rc, getString(R.string.brace_len));
        rc.addView(ghostButton(getString(R.string.share), () -> shareText(cShareText)),
                topMargin(12));
        v.addView(rc);

        watchAll(this::recalcCeper, cPerim, cHeight, cPanelW, cRows, cGates, cGateW,
                cPanelPrice, cPostPrice);
        sv.addView(v);
        return sv;
    }

    private void recalcCeper() {
        if (cPerim == null || r2Cost == null) return;
        double panelPrice = Ui.num(cPanelPrice, 0);
        double postPrice = Ui.num(cPostPrice, 0);
        Calc.Ceper r = Calc.ceper(Ui.num(cPerim, 0), Ui.num(cHeight, 0),
                Ui.num(cPanelW, 2.5), (int) Math.round(Ui.num(cRows, 0)),
                (int) Math.round(Ui.num(cGates, 0)), Ui.num(cGateW, 3),
                panelPrice, postPrice);
        Prefs.setF(this, "price_panel", (float) panelPrice);
        Prefs.setF(this, "price_post", (float) postPrice);

        r2Cost.setText(Ui.money(r.cost, Prefs.curSymbol(this)));
        r2Panels.setText(r.panels + " " + getString(R.string.piece));
        r2Posts.setText(r.posts + " " + getString(R.string.piece));
        r2Wire.setText(Ui.n(r.wireM2, 1) + " " + getString(R.string.m2));
        r2Brace.setText(Ui.n(r.braceM, 0) + " " + getString(R.string.m));

        cShareText = getString(R.string.ceper_sub) + "\n"
                + getString(R.string.perimeter) + ": " + Ui.n(Ui.num(cPerim, 0), 1) + " m · "
                + getString(R.string.height) + ": " + Ui.n(Ui.num(cHeight, 0), 1) + " m\n"
                + getString(R.string.panels) + ": " + r.panels + " " + getString(R.string.piece) + "\n"
                + getString(R.string.posts) + ": " + r.posts + " " + getString(R.string.piece) + "\n"
                + getString(R.string.wire_area) + ": " + Ui.n(r.wireM2, 1) + " m²\n"
                + getString(R.string.brace_len) + ": " + Ui.n(r.braceM, 0) + " m\n"
                + getString(R.string.cost) + ": " + Ui.money(r.cost, Prefs.curSymbol(this));
    }

    // ---------------------------------------------------------- settings tab

    private View buildSettings() {
        ScrollView sv = new ScrollView(this);
        LinearLayout v = Ui.column(this);
        int p = Ui.dp(this, 16);
        v.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 40));

        LinearLayout langCard = Ui.card(this);
        langCard.addView(Ui.section(this, getString(R.string.sec_lang)));
        final String[] codes = {"tr", "ru"};
        int langSel = "ru".equals(Prefs.lang(this)) ? 1 : 0;
        ChipRow langChips = new ChipRow(new String[]{"Türkçe", "Русский"}, langSel, idx -> {
            String code = codes[idx];
            if (!code.equals(Prefs.lang(MainActivity.this))) {
                Prefs.setLang(MainActivity.this, code);
                recreate();
            }
        });
        langCard.addView(langChips);
        v.addView(langCard);

        LinearLayout curCard = Ui.card(this);
        curCard.setLayoutParams(topMargin(12));
        curCard.addView(Ui.section(this, getString(R.string.currency)));
        ChipRow curChips = new ChipRow(Prefs.CURRENCIES, Prefs.currency(this), idx -> {
            Prefs.setCurrency(MainActivity.this, idx);
            recalcAll();
        });
        curCard.addView(curChips);
        v.addView(curCard);

        LinearLayout updCard = Ui.card(this);
        updCard.setLayoutParams(topMargin(12));
        updCard.addView(Ui.section(this, getString(R.string.sec_updates)));
        updCard.addView(Ui.tv(this, getString(R.string.version) + " " + VERSION_NAME
                + " (" + VERSION_CODE + ")", 13f, Ui.TEXT));

        Switch auto = new Switch(this);
        auto.setText(getString(R.string.auto_check));
        auto.setTextSize(13f);
        auto.setTextColor(Ui.TEXT);
        auto.setChecked(Prefs.autoCheck(this));
        auto.setOnCheckedChangeListener((b, on) -> Prefs.setAutoCheck(this, on));
        auto.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        updCard.addView(auto);

        TextView checkBtn = button(getString(R.string.check_updates), () -> checkForUpdate(true));
        updCard.addView(checkBtn, topMargin(6));
        v.addView(updCard);

        LinearLayout about = Ui.card(this);
        about.setLayoutParams(topMargin(12));
        about.addView(Ui.section(this, getString(R.string.app_name)));
        about.addView(Ui.tv(this, getString(R.string.about), 13f, Ui.MUTED));
        TextView link = Ui.tv(this, "github.com/hzsecx/setka-hesap", 12f, Ui.ACCENT);
        link.setPadding(0, Ui.dp(this, 8), 0, 0);
        link.setOnClickListener(x -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/hzsecx/setka-hesap")));
            } catch (Exception ignored) {
            }
        });
        about.addView(link);
        v.addView(about);

        sv.addView(v);
        return sv;
    }

    // --------------------------------------------------------------- updates

    private void checkForUpdate(final boolean manual) {
        if (checking) return;
        checking = true;
        if (manual) toast(getString(R.string.update_checking));
        new Thread(() -> {
            Updater.Info found = null;
            try {
                found = Updater.fetch();
            } catch (Exception ignored) {
            }
            final Updater.Info info = found;
            runOnUiThread(() -> {
                checking = false;
                if (info == null) {
                    if (manual) toast(getString(R.string.update_error));
                    return;
                }
                if (info.code > VERSION_CODE) {
                    availableUpdate = info;
                    banner.setText(getString(R.string.new_update_banner, info.name)
                            + " · " + getString(R.string.update_now) + " →");
                    banner.setVisibility(View.VISIBLE);
                    if (manual || !updatePrompted) {
                        updatePrompted = true;
                        showUpdateDialog(info);
                    }
                } else if (manual) {
                    toast(getString(R.string.update_none));
                }
            });
        }, "update-check").start();
    }

    private void showUpdateDialog(final Updater.Info info) {
        String msg = info.notes == null || info.notes.isEmpty()
                ? getString(R.string.version) + " " + info.name
                : info.notes;
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.update_title) + " · v" + info.name)
                .setMessage(msg)
                .setPositiveButton(R.string.update_now, (d, w) -> startUpdate(info))
                .setNegativeButton(R.string.update_later, null)
                .show();
    }

    private boolean canInstallPackages() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || getPackageManager().canRequestPackageInstalls();
    }

    private void startUpdate(Updater.Info info) {
        if (!canInstallPackages()) {
            pendingUpdate = info;
            toast(getString(R.string.install_permission));
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                toast(getString(R.string.update_error));
            }
            return;
        }
        downloadAndInstall(info);
    }

    private void downloadAndInstall(final Updater.Info info) {
        final Dialog dlg = new Dialog(this);
        LinearLayout box = Ui.column(this);
        box.setBackground(Ui.box(this, Ui.CARD, 18, Ui.LINE));
        int p = Ui.dp(this, 20);
        box.setPadding(p, p, p, p);

        final TextView label = Ui.bold(this, getString(R.string.downloading), 15f, Ui.TEXT);
        box.addView(label);

        final ProgressBar bar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(0);
        try {
            bar.getProgressDrawable().setColorFilter(Ui.ACCENT,
                    android.graphics.PorterDuff.Mode.SRC_IN);
        } catch (Exception ignored) {
        }
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 6));
        blp.topMargin = Ui.dp(this, 14);
        box.addView(bar, blp);

        dlg.setContentView(box);
        dlg.setCancelable(false);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.86),
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        new Thread(() -> {
            try {
                File apk = Updater.download(MainActivity.this, info.url, pct ->
                        runOnUiThread(() -> {
                            bar.setProgress(pct);
                            label.setText(getString(R.string.downloading) + "  %" + pct);
                        }));
                runOnUiThread(() -> label.setText(getString(R.string.preparing)));
                Updater.install(MainActivity.this, apk);
                //noinspection ResultOfMethodCallIgnored
                apk.delete();
                runOnUiThread(() -> {
                    dlg.dismiss();
                    toast(getString(R.string.install_started));
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    dlg.dismiss();
                    toast(getString(R.string.update_error) + ": " + e.getMessage());
                });
            }
        }, "update-download").start();
    }

    // ---------------------------------------------------------------- helpers

    private void recalcAll() {
        refreshPriceLabels();
        recalcBeton();
        recalcCeper();
    }

    private void refreshPriceLabels() {
        String cur = Prefs.curSymbol(this);
        if (bPriceLabel != null) {
            bPriceLabel.setText(getString(R.string.price_kg) + " (" + cur + ")");
        }
        if (cPanelLabel != null) {
            cPanelLabel.setText(getString(R.string.panel_price) + " (" + cur + ")");
            cPostLabel.setText(getString(R.string.post_price) + " (" + cur + ")");
        }
    }

    private void watchAll(Runnable r, EditText... fields) {
        for (EditText f : fields) Ui.watch(f, r);
    }

    private TextView subtitle(String text) {
        TextView t = Ui.tv(this, text, 12f, Ui.MUTED);
        t.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 4));
        return t;
    }

    private TextView rowItem(LinearLayout parent, String label) {
        LinearLayout r = Ui.row(this);
        TextView l = Ui.tv(this, label, 13f, Ui.MUTED);
        TextView val = Ui.bold(this, "—", 14f, Ui.TEXT);
        r.addView(l, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(val);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 9);
        parent.addView(r, lp);
        return val;
    }

    private TextView button(String text, Runnable action) {
        TextView b = Ui.bold(this, text, 14f, 0xFF12151A);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.box(this, Ui.ACCENT, 12, 0));
        b.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private TextView ghostButton(String text, Runnable action) {
        TextView b = Ui.bold(this, text, 13f, Ui.ACCENT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.box(this, 0x00000000, 12, 0x66FFB020));
        b.setPadding(0, Ui.dp(this, 9), 0, Ui.dp(this, 9));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void shareText(String text) {
        if (text == null || text.isEmpty()) return;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        try {
            startActivity(Intent.createChooser(send, getString(R.string.share_chooser)));
        } catch (Exception ignored) {
        }
    }

    private LinearLayout.LayoutParams weight(float w, int marginRightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, w);
        lp.rightMargin = Ui.dp(this, marginRightDp);
        return lp;
    }

    private LinearLayout.LayoutParams topMargin(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, dp);
        return lp;
    }

    private static String trim(float v) {
        if (v == Math.round(v)) return String.valueOf((int) v);
        return String.valueOf(v).replace('.', ',');
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    /** Segmented control: a row of mutually exclusive pill buttons. */
    private final class ChipRow extends LinearLayout {
        final TextView[] views;
        int selected;
        final IntConsumer listener;

        ChipRow(String[] labels, int sel, IntConsumer listener) {
            super(MainActivity.this);
            this.listener = listener;
            this.selected = Math.max(0, Math.min(labels.length - 1, sel));
            setOrientation(HORIZONTAL);
            views = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                TextView t = Ui.tv(MainActivity.this, labels[i], 13f, Ui.TEXT);
                t.setGravity(Gravity.CENTER);
                t.setPadding(0, Ui.dp(MainActivity.this, 8), 0,
                        Ui.dp(MainActivity.this, 8));
                final int idx = i;
                t.setOnClickListener(v -> select(idx));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp.rightMargin = i == labels.length - 1 ? 0 : Ui.dp(MainActivity.this, 6);
                addView(t, lp);
                views[i] = t;
            }
            paint();
        }

        void select(int idx) {
            selected = idx;
            paint();
            if (listener != null) listener.accept(idx);
        }

        private void paint() {
            for (int i = 0; i < views.length; i++) {
                boolean on = i == selected;
                views[i].setBackground(on
                        ? Ui.box(MainActivity.this, Ui.ACCENT, 10, 0)
                        : Ui.box(MainActivity.this, Ui.FIELD, 10, Ui.LINE));
                views[i].setTextColor(on ? 0xFF12151A : Ui.TEXT);
                views[i].setTypeface(null, on ? android.graphics.Typeface.BOLD
                        : android.graphics.Typeface.NORMAL);
            }
        }
    }
}
