package com.hzsetka.setka;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.SecureRandom;
import java.security.spec.KeySpec;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** PIN + biometric gate. Kept in its own prefs file so value resets never touch it. */
final class LockStore {
    private static final String FILE = "setka_lock";
    private static final int ITERATIONS = 100_000;
    private static final int MAX_FAILS = 5;
    private static final long LOCK_MS = 30_000L;

    private LockStore() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean hasPin(Context c) {
        return sp(c).getString("hash", null) != null;
    }

    static void setPin(Context c, String pin) {
        try {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] hash = hash(pin, salt);
            sp(c).edit()
                    .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                    .putString("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
                    .putInt("fails", 0)
                    .remove("lock_until")
                    .apply();
        } catch (Exception ignored) {
        }
    }

    static boolean checkPin(Context c, String pin) {
        try {
            String saltB64 = sp(c).getString("salt", null);
            String hashB64 = sp(c).getString("hash", null);
            if (saltB64 == null || hashB64 == null) return false;
            byte[] salt = Base64.decode(saltB64, Base64.NO_WRAP);
            byte[] expected = Base64.decode(hashB64, Base64.NO_WRAP);
            byte[] actual = hash(pin, salt);
            if (expected.length != actual.length) return false;
            int diff = 0;
            for (int i = 0; i < expected.length; i++) diff |= expected[i] ^ actual[i];
            return diff == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] hash(String pin, byte[] salt) throws Exception {
        KeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256);
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    }

    static boolean biometricEnabled(Context c) {
        return sp(c).getBoolean("bio", false);
    }

    static void setBiometricEnabled(Context c, boolean on) {
        sp(c).edit().putBoolean("bio", on).apply();
    }

    // ---------------------------------------------------------- attempts

    static int fails(Context c) {
        return sp(c).getInt("fails", 0);
    }

    static long lockUntil(Context c) {
        return sp(c).getLong("lock_until", 0L);
    }

    static void resetFails(Context c) {
        sp(c).edit().putInt("fails", 0).remove("lock_until").apply();
    }

    /** @return remaining lockout milliseconds (0 = can try). */
    static long registerFailure(Context c) {
        int fails = fails(c) + 1;
        long until = 0L;
        if (fails >= MAX_FAILS) {
            until = System.currentTimeMillis() + LOCK_MS;
            fails = 0;
        }
        sp(c).edit().putInt("fails", fails).putLong("lock_until", until).apply();
        return Math.max(0L, until - System.currentTimeMillis());
    }

    static long remainingLock(Context c) {
        return Math.max(0L, lockUntil(c) - System.currentTimeMillis());
    }
}
