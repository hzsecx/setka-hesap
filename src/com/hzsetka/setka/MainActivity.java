package com.hzsetka.setka;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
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

public class MainActivity extends Activity {
    private static final String MANAT = "₼";
    private static final long AUTO_LOCK_MS = 60_000L;

    private int versionCode = 1;
    private String versionName = "?";

    private TextView[] tabs;
    private FrameLayout content;
    private View[] screens;
    private TextView banner;

    // Beton
    private EditText bLong, bShort, bLen, bWid, bWire, bPrice, bLabor;
    private TextView rLong, rShort, rTotalM, rArea, rKgM2, rKg, rRate, rWireCost, rLabor, rCost;

    // Ceper
    private EditText cCellW, cWireD, cRollH, cRollLen, cRolls, cWirePrice, cLaborTotal, cExtra, cNote, cRollKg;
    private TextView r2M2, r2RollKg, r2RollPrice, r2Rolls, r2TotalKg, r2Rate, r2WireCost, r2Labor, r2Extra, r2Final;

    private Updater.Info availableUpdate;
    private Updater.Info pendingUpdate;
    private String bShareText = "";
    private String cShareText = "";
    private boolean checking = false;
    private boolean autoChecked = false;
    private boolean updatePrompted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            android.content.pm.PackageInfo pi = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            versionCode = pi.versionCode;
            versionName = pi.versionName;
        } catch (Exception ignored) {
        }
        if (Prefs.prefsVersion(this) != versionCode) {
            Prefs.resetValues(this, versionCode);
        }
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);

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
        long lockAt = Prefs.lockAt(this);
        if (lockAt > 0 && System.currentTimeMillis() - lockAt > AUTO_LOCK_MS) {
            Prefs.clearLockAt(this);
            startActivity(new Intent(this, LockActivity.class));
            return;
        }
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

    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations()) {
            Prefs.setLockAt(this, System.currentTimeMillis());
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
            wrap.addView(t, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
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
        c1.addView(Ui.section(this, getString(R.string.sec_bars)));

        bLong = Ui.field(this, "4");
        bShort = Ui.field(this, "12");
        bLen = Ui.field(this, "3");
        bWid = Ui.field(this, "0,75");

        LinearLayout r1 = Ui.row(this);
        r1.addView(Ui.labelled(this, getString(R.string.long_bars), bLong), weight(1f, 10));
        r1.addView(Ui.labelled(this, getString(R.string.short_bars), bShort), weight(1f, 0));
        c1.addView(r1);

        LinearLayout r2 = Ui.row(this);
        r2.setPadding(0, Ui.dp(this, 10), 0, 0);
        r2.addView(Ui.labelled(this, getString(R.string.mesh_len), bLen), weight(1f, 10));
        r2.addView(Ui.labelled(this, getString(R.string.mesh_w), bWid), weight(1f, 0));
        c1.addView(r2);
        v.addView(c1);

        LinearLayout c2 = Ui.card(this);
        c2.setLayoutParams(topMargin(12));
        c2.addView(Ui.section(this, getString(R.string.sec_costs)));

        bWire = Ui.field(this, "2,5");
        bPrice = Ui.field(this, trim(Prefs.f(this, "price_kg", 1.65f)));
        bLabor = Ui.field(this, trim(Prefs.f(this, "labor_beton", 0.15f)));

        LinearLayout r3 = Ui.row(this);
        r3.addView(Ui.labelled(this, getString(R.string.wire_mm), bWire), weight(1f, 10));
        r3.addView(Ui.labelled(this, getString(R.string.wire_price), bPrice), weight(1f, 0));
        c2.addView(r3);

        LinearLayout r4 = Ui.row(this);
        r4.setPadding(0, Ui.dp(this, 10), 0, 0);
        r4.addView(Ui.labelled(this, getString(R.string.labor_total), bLabor), weight(1f, 0));
        c2.addView(r4);
        v.addView(c2);

        LinearLayout rc = Ui.card(this);
        rc.setLayoutParams(topMargin(12));
        rc.addView(Ui.section(this, getString(R.string.result)));
        LinearLayout table = gridTable();
        rc.addView(table, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        rLong = gridRow(table, getString(R.string.long_total), false);
        rShort = gridRow(table, getString(R.string.short_total), false);
        rTotalM = gridRow(table, getString(R.string.bar_total), false);
        rArea = gridRow(table, getString(R.string.area), false);
        rKgM2 = gridRow(table, getString(R.string.kg_per_m2), false);
        rKg = gridRow(table, getString(R.string.weight), false);
        rRate = gridRow(table, getString(R.string.wire_price), false);
        rWireCost = gridRow(table, getString(R.string.wire_cost), false);
        rLabor = gridRow(table, getString(R.string.labor_cost), false);
        rCost = gridRow(table, getString(R.string.final_price), true);

        TextView formula = Ui.tv(this, getString(R.string.formula_beton), 11f, Ui.MUTED);
        formula.setPadding(0, Ui.dp(this, 10), 0, 0);
        rc.addView(formula);
        rc.addView(ghostButton(getString(R.string.share), () -> shareText(bShareText)),
                topMargin(12));
        v.addView(rc);

        watchAll(this::recalcBeton, bLong, bShort, bLen, bWid, bWire, bPrice, bLabor);
        sv.addView(v);
        return sv;
    }

    private void recalcBeton() {
        if (bLong == null || rCost == null) return;
        double price = Ui.num(bPrice, 0);
        double labor = Ui.num(bLabor, 0);
        Calc.Beton r = Calc.beton((int) Math.round(Ui.num(bLong, 0)),
                (int) Math.round(Ui.num(bShort, 0)), Ui.num(bLen, 0), Ui.num(bWid, 0),
                Ui.num(bWire, 0), price, labor);
        Prefs.setF(this, "price_kg", (float) price);
        Prefs.setF(this, "labor_beton", (float) labor);

        rLong.setText(Ui.n(r.longM, 2) + " " + getString(R.string.m));
        rShort.setText(Ui.n(r.shortM, 2) + " " + getString(R.string.m));
        rTotalM.setText(Ui.n(r.totalM, 2) + " " + getString(R.string.m));
        rArea.setText(Ui.n(r.area, 2) + " " + getString(R.string.m2));
        rKgM2.setText(Ui.n(r.kgPerM2, 3) + " " + getString(R.string.kg));
        rKg.setText(Ui.n(r.kg, 3) + " " + getString(R.string.kg));
        rRate.setText(Ui.n(price, 2) + " ₼");
        rWireCost.setText(money(r.wireCost));
        rLabor.setText(money(r.labor));
        rCost.setText(money(r.finalCost));

        bShareText = getString(R.string.beton_sub) + "\n"
                + getString(R.string.long_bars) + ": " + Math.round(Ui.num(bLong, 0)) + " · "
                + getString(R.string.short_bars) + ": " + Math.round(Ui.num(bShort, 0)) + "\n"
                + getString(R.string.mesh_len) + ": " + Ui.n(Ui.num(bLen, 0), 2) + " m · "
                + getString(R.string.mesh_w) + ": " + Ui.n(Ui.num(bWid, 0), 2) + " m\n"
                + getString(R.string.wire_mm) + ": " + Ui.n(Ui.num(bWire, 0), 1) + " mm · "
                + getString(R.string.wire_price) + ": " + money(Ui.num(bPrice, 0)) + "\n"
                + getString(R.string.bar_total) + ": " + Ui.n(r.totalM, 2) + " m\n"
                + getString(R.string.weight) + ": " + Ui.n(r.kg, 3) + " kq\n"
                + getString(R.string.wire_cost) + ": " + money(r.wireCost) + "\n"
                + getString(R.string.labor_cost) + ": " + money(r.labor) + "\n"
                + getString(R.string.final_price) + ": " + money(r.finalCost);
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
        c1.addView(Ui.section(this, getString(R.string.sec_cell)));

        cCellW = Ui.field(this, "2,5");
        cWireD = Ui.field(this, "2,5");
        cRollH = Ui.field(this, "1,5");
        cRollLen = Ui.field(this, "10");
        cRolls = Ui.field(this, "1");
        cRollKg = Ui.field(this, "");

        LinearLayout r1 = Ui.row(this);
        r1.addView(Ui.labelled(this, getString(R.string.cell_w), cCellW), weight(1f, 0));
        c1.addView(r1);

        LinearLayout r2 = Ui.row(this);
        r2.setPadding(0, Ui.dp(this, 10), 0, 0);
        r2.addView(Ui.labelled(this, getString(R.string.wire_mm), cWireD), weight(1f, 10));
        r2.addView(Ui.labelled(this, getString(R.string.roll_h), cRollH), weight(1f, 0));
        c1.addView(r2);

        LinearLayout r2b = Ui.row(this);
        r2b.setPadding(0, Ui.dp(this, 10), 0, 0);
        r2b.addView(Ui.labelled(this, getString(R.string.roll_len), cRollLen), weight(1f, 10));
        r2b.addView(Ui.labelled(this, getString(R.string.roll_count), cRolls), weight(1f, 0));
        c1.addView(r2b);
        v.addView(c1);

        LinearLayout c2 = Ui.card(this);
        c2.setLayoutParams(topMargin(12));
        c2.addView(Ui.section(this, getString(R.string.sec_costs)));

        cWirePrice = Ui.field(this, trim(Prefs.f(this, "wire_price", 2.5f)));
        cLaborTotal = Ui.field(this, trim(Prefs.f(this, "labor_total", 0f)));
        cExtra = Ui.field(this, trim(Prefs.f(this, "extra", 0f)));

        LinearLayout r3 = Ui.row(this);
        r3.addView(Ui.labelled(this, getString(R.string.wire_price), cWirePrice), weight(1f, 10));
        r3.addView(Ui.labelled(this, getString(R.string.labor_total), cLaborTotal), weight(1f, 0));
        c2.addView(r3);

        LinearLayout r4 = Ui.row(this);
        r4.setPadding(0, Ui.dp(this, 10), 0, 0);
        r4.addView(Ui.labelled(this, getString(R.string.extra_cost), cExtra), weight(1f, 10));
        r4.addView(Ui.labelled(this, getString(R.string.roll_kg_input), cRollKg), weight(1f, 0));
        c2.addView(r4);

        cNote = Ui.field(this, "");
        cNote.setInputType(InputType.TYPE_CLASS_TEXT);
        cNote.setHint(getString(R.string.note_hint));
        c2.addView(Ui.labelled(this, getString(R.string.note), cNote), topMargin(10));
        v.addView(c2);

        LinearLayout rc = Ui.card(this);
        rc.setLayoutParams(topMargin(12));
        rc.addView(Ui.section(this, getString(R.string.result)));
        LinearLayout table2 = gridTable();
        rc.addView(table2, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        r2M2 = gridRow(table2, getString(R.string.per_m2) + " (" + getString(R.string.kg) + ")", false);
        r2RollKg = gridRow(table2, getString(R.string.roll_kg), false);
        r2RollPrice = gridRow(table2, getString(R.string.roll_price), false);
        r2Rolls = gridRow(table2, getString(R.string.roll_count), false);
        r2TotalKg = gridRow(table2, getString(R.string.total_weight), false);
        r2Rate = gridRow(table2, getString(R.string.wire_price), false);
        r2WireCost = gridRow(table2, getString(R.string.wire_cost), false);
        r2Labor = gridRow(table2, getString(R.string.labor_cost), false);
        r2Extra = gridRow(table2, getString(R.string.extra_line), false);
        r2Final = gridRow(table2, getString(R.string.final_price), true);
        TextView formula = Ui.tv(this, getString(R.string.formula_note), 11f, Ui.MUTED);
        formula.setPadding(0, Ui.dp(this, 10), 0, 0);
        rc.addView(formula);
        rc.addView(ghostButton(getString(R.string.share), () -> shareText(cShareText)),
                topMargin(12));
        v.addView(rc);

        watchAll(this::recalcCeper, cCellW, cWireD, cRollH, cRollLen, cRolls, cWirePrice,
                cLaborTotal, cExtra, cRollKg, cNote);
        sv.addView(v);
        return sv;
    }

    private void recalcCeper() {
        if (cCellW == null || r2Final == null) return;
        double wirePrice = Ui.num(cWirePrice, 0);
        double labor = 0;
        double laborTotal = Ui.num(cLaborTotal, 0);
        double extra = Ui.num(cExtra, 0);
        Calc.Ceper r = Calc.ceper(Ui.num(cCellW, 0), Ui.num(cCellW, 0), Ui.num(cWireD, 0),
                Ui.num(cRollH, 0), Ui.num(cRollLen, 0), wirePrice, labor, laborTotal, extra,
                (int) Math.round(Ui.num(cRolls, 0)), Ui.num(cRollKg, 0));
        Prefs.setF(this, "wire_price", (float) wirePrice);
        Prefs.setF(this, "labor_total", (float) laborTotal);
        Prefs.setF(this, "extra", (float) extra);

        r2Final.setText(money(r.finalCost));
        r2M2.setText(Ui.n(r.kgPerM2, 2) + " " + getString(R.string.kg));
        r2RollKg.setText(Ui.n(r.rollKg, 2) + " " + getString(R.string.kg));
        r2RollPrice.setText(money(r.rollPrice));
        r2Rolls.setText(r.rolls + " " + getString(R.string.piece));
        r2TotalKg.setText(Ui.n(r.totalKg, 1) + " " + getString(R.string.kg));
        r2Rate.setText(Ui.n(wirePrice, 2) + " ₼");
        r2WireCost.setText(money(r.wireCost));
        r2Labor.setText(money(r.labor));
        r2Extra.setText(money(r.extra));

        String note = cNote.getText().toString().trim();
        cShareText = getString(R.string.ceper_sub) + "\n"
                + getString(R.string.cell_w) + ": " + Ui.n(Ui.num(cCellW, 0), 1) + " sm\n"
                + getString(R.string.wire_mm) + ": " + Ui.n(Ui.num(cWireD, 0), 1) + " mm\n"
                + getString(R.string.roll_h) + ": " + Ui.n(Ui.num(cRollH, 0), 1) + " m · "
                + getString(R.string.roll_len) + ": " + Ui.n(Ui.num(cRollLen, 0), 1) + " m\n"
                + getString(R.string.wire_price) + ": " + money(wirePrice) + "\n"
                + getString(R.string.roll_kg) + ": " + Ui.n(r.rollKg, 2) + " kq\n"
                + getString(R.string.roll_price) + ": " + money(r.rollPrice) + "\n"
                + getString(R.string.roll_count) + ": " + r.rolls + "\n"
                + getString(R.string.total_weight) + ": " + Ui.n(r.totalKg, 1) + " kq\n"
                + getString(R.string.wire_cost) + ": " + money(r.wireCost) + "\n"
                + getString(R.string.labor_cost) + ": " + money(r.labor) + "\n"
                + getString(R.string.extra_line) + ": " + money(r.extra) + "\n"
                + getString(R.string.final_price) + ": " + money(r.finalCost)
                + (note.isEmpty() ? "" : "\n" + getString(R.string.note) + ": " + note);
    }

    // ---------------------------------------------------------- settings tab

    private View buildSettings() {
        ScrollView sv = new ScrollView(this);
        LinearLayout v = Ui.column(this);
        int p = Ui.dp(this, 16);
        v.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 40));

        LinearLayout updCard = Ui.card(this);
        updCard.addView(Ui.section(this, getString(R.string.sec_updates)));
        updCard.addView(Ui.tv(this, getString(R.string.version) + " " + versionName
                + " (" + versionCode + ")", 13f, Ui.TEXT));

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

        LinearLayout secCard = Ui.card(this);
        secCard.setLayoutParams(topMargin(12));
        secCard.addView(Ui.section(this, getString(R.string.lock_security)));
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        final boolean deviceSecure = km != null && km.isDeviceSecure();
        if (deviceSecure) {
            Switch dev = new Switch(this);
            dev.setText(getString(R.string.lock_device_toggle));
            dev.setTextSize(13f);
            dev.setTextColor(Ui.TEXT);
            dev.setChecked(Prefs.useDeviceLock(this));
            dev.setPadding(0, Ui.dp(this, 10), 0, 0);
            dev.setOnCheckedChangeListener((b, on) -> Prefs.setUseDeviceLock(this, on));
            secCard.addView(dev);
        }

        if (LockStore.hasPin(this)) {
            TextView changePin = ghostButton(getString(R.string.lock_change_pin), () ->
                    startActivity(new Intent(this, LockActivity.class)
                            .putExtra(LockActivity.EXTRA_CHANGE, true)));
            secCard.addView(changePin, topMargin(8));
        }

        final boolean canBio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
        Switch bio = new Switch(this);
        bio.setText(getString(R.string.lock_bio_toggle));
        bio.setTextSize(13f);
        bio.setTextColor(Ui.TEXT);
        bio.setEnabled(canBio);
        bio.setChecked(canBio && LockStore.biometricEnabled(this));
        bio.setPadding(0, Ui.dp(this, 8), 0, 0);
        bio.setOnCheckedChangeListener((b, on) -> {
            if (on && !canBio) {
                b.setChecked(false);
                toast(getString(R.string.lock_bio_unavailable));
                return;
            }
            LockStore.setBiometricEnabled(this, on);
        });
        secCard.addView(bio);
        v.addView(secCard);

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
                if (info.code > versionCode) {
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
        recalcBeton();
        recalcCeper();
    }

    private String money(double v) {
        return Ui.n(v, 2) + " " + MANAT;
    }

    private TextView subtitle(String text) {
        TextView t = Ui.tv(this, text, 12f, Ui.MUTED);
        t.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 4));
        return t;
    }

    private LinearLayout gridTable() {
        LinearLayout t = Ui.column(this);
        t.setBackgroundColor(Ui.LINE);
        t.setPadding(1, 1, 1, 1);

        LinearLayout head = Ui.row(this);
        TextView h1 = Ui.bold(this, getString(R.string.col_metric), 11.5f, Ui.MUTED);
        h1.setBackgroundColor(0xFF232B36);
        h1.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        TextView h2 = Ui.bold(this, getString(R.string.col_value), 11.5f, Ui.MUTED);
        h2.setBackgroundColor(0xFF232B36);
        h2.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        h2.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));

        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0.55f);
        p1.rightMargin = 1;
        head.addView(h1, p1);
        head.addView(h2, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0.45f));
        t.addView(head);
        return t;
    }

    private TextView gridRow(LinearLayout table, String label, boolean strong) {
        int idx = table.getChildCount();
        int bg = strong ? 0xFF2A2418 : (idx % 2 == 0 ? 0xFF171C23 : 0xFF1B222B);

        LinearLayout row = Ui.row(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = 1;
        table.addView(row, rlp);

        TextView l = Ui.tv(this, label, 12.5f, strong ? Ui.ACCENT : Ui.MUTED);
        l.setBackgroundColor(bg);
        l.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
        if (strong) l.setTypeface(null, android.graphics.Typeface.BOLD);

        TextView v = Ui.bold(this, "—", 13.5f, strong ? Ui.ACCENT : Ui.TEXT);
        v.setBackgroundColor(bg);
        v.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        v.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));

        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0.55f);
        p1.rightMargin = 1;
        row.addView(l, p1);
        row.addView(v, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0.45f));
        return v;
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

    private void watchAll(Runnable r, EditText... fields) {
        for (EditText f : fields) Ui.watch(f, r);
    }
}
