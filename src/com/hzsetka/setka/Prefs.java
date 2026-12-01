package com.hzsetka.setka;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private static final String FILE = "setka";
    static final String[] CURRENCIES = {"₺", "$", "€", "₽", "so'm"};

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static String lang(Context c) {
        return sp(c).getString("lang", "tr");
    }

    static void setLang(Context c, String v) {
        sp(c).edit().putString("lang", v).apply();
    }

    static int currency(Context c) {
        int i = sp(c).getInt("cur", 0);
        return (i < 0 || i >= CURRENCIES.length) ? 0 : i;
    }

    static void setCurrency(Context c, int v) {
        sp(c).edit().putInt("cur", v).apply();
    }

    static String curSymbol(Context c) {
        return CURRENCIES[currency(c)];
    }

    static float f(Context c, String key, float def) {
        return sp(c).getFloat(key, def);
    }

    static void setF(Context c, String key, float v) {
        sp(c).edit().putFloat(key, v).apply();
    }

    static boolean autoCheck(Context c) {
        return sp(c).getBoolean("auto", true);
    }

    static void setAutoCheck(Context c, boolean v) {
        sp(c).edit().putBoolean("auto", v).apply();
    }
}
