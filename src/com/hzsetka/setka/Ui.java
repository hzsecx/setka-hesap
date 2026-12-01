package com.hzsetka.setka;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.Locale;

final class Ui {
    static final int BG = 0xFF0E1116;
    static final int CARD = 0xFF171C23;
    static final int FIELD = 0xFF1F2630;
    static final int TEXT = 0xFFF2F4F7;
    static final int MUTED = 0xFF8B94A3;
    static final int ACCENT = 0xFFFFB020;
    static final int LINE = 0xFF39424F;
    static final int GOOD = 0xFF4CD07D;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable box(Context c, int fill, float radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(c, 1)), stroke);
        return g;
    }

    static TextView tv(Context c, CharSequence s, float sizeSp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        return t;
    }

    static TextView bold(Context c, CharSequence s, float sizeSp, int color) {
        TextView t = tv(c, s, sizeSp, color);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static TextView mono(Context c, CharSequence s, float sizeSp, int color) {
        TextView t = tv(c, s, sizeSp, color);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(box(c, CARD, 18, LINE));
        int p = dp(c, 14);
        l.setPadding(p, p, p, p);
        return l;
    }

    static EditText field(Context c, String value) {
        EditText e = new EditText(c);
        e.setText(value);
        e.setTextSize(16f);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setBackground(box(c, FIELD, 12, LINE));
        e.setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9));
        e.setSingleLine(true);
        return e;
    }

    static void watch(EditText e, Runnable r) {
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { r.run(); }
        });
    }

    /**
     * Accepts 2,5 / 2.5 / 1.234,5 / 1,234.5 and plain integers.
     * Anything unparsable falls back to the supplied default.
     */
    static double num(EditText e, double def) {
        String raw = e.getText().toString().trim();
        if (raw.isEmpty()) return def;
        String s = raw.replace(" ", "").replace("\u00A0", "").replace("₼", "");
        if (s.isEmpty()) return def;

        int lastComma = s.lastIndexOf(',');
        int lastDot = s.lastIndexOf('.');
        if (lastComma >= 0 && lastDot >= 0) {
            if (lastComma > lastDot) s = s.replace(".", "").replace(',', '.');
            else s = s.replace(",", "");
        } else if (lastComma >= 0) {
            if (s.indexOf(',') == lastComma && s.length() - lastComma - 1 == 3) {
                s = s.replace(",", "");
            } else {
                s = s.replace(',', '.');
            }
        } else if (lastDot >= 0) {
            int firstDot = s.indexOf('.');
            if (firstDot != lastDot) {
                String tail = s.substring(lastDot + 1);
                String head = s.substring(0, lastDot).replace(".", "");
                s = head + "." + tail;
            } else if (s.length() > 4 && s.length() - lastDot - 1 == 3) {
                s = s.replace(".", "");
            }
        }

        try {
            double v = Double.parseDouble(s);
            return Double.isNaN(v) || Double.isInfinite(v) ? def : v;
        } catch (Exception ex) {
            return def;
        }
    }

    static String n(double v, int dec) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.getDefault());
        f.setMinimumFractionDigits(dec);
        f.setMaximumFractionDigits(dec);
        return f.format(v);
    }

    static String money(double v, String symbol) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.getDefault());
        f.setMinimumFractionDigits(0);
        f.setMaximumFractionDigits(0);
        return f.format(v) + " " + symbol;
    }

    /** Section header inside a card. */
    static TextView section(Context c, String s) {
        TextView t = bold(c, s.toUpperCase(Locale.getDefault()), 11f, MUTED);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, 0, 0, dp(c, 8));
        return t;
    }

    /** Label + input pair stacked vertically. */
    static LinearLayout labelled(Context c, String label, EditText e) {
        return labelledView(c, tv(c, label, 12f, MUTED), e);
    }

    static LinearLayout labelledView(Context c, TextView label, EditText e) {
        LinearLayout v = column(c);
        label.setPadding(0, 0, 0, dp(c, 5));
        v.addView(label);
        v.addView(e, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return v;
    }

    static void gap(View v, Context c, int dpBottom) {
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) v.getLayoutParams();
        if (p == null) return;
        p.bottomMargin = dp(c, dpBottom);
        v.setLayoutParams(p);
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }
}
