package com.hzsetka.setka;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private static final String FILE = "setka";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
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
