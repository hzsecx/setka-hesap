package com.hzsetka.setka;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Self-update: reads version.json, downloads the APK and hands it to PackageInstaller. */
final class Updater {
    static final String INSTALL_ACTION = "com.hzsetka.setka.INSTALL_RESULT";

    /** Update manifest sources, freshest first. The release asset is never cached. */
    private static final String[] VERSION_SOURCES = {
            "https://github.com/hzsecx/setka-hesap/releases/latest/download/version.json",
            "https://raw.githubusercontent.com/hzsecx/setka-hesap/main/version.json",
            "https://cdn.jsdelivr.net/gh/hzsecx/setka-hesap@main/version.json"
    };

    private Updater() {}

    static final class Info {
        int code;
        String name = "?";
        String url = "";
        String notes = "";
    }

    interface Progress {
        void onProgress(int percent);
    }

    static Info fetch() throws Exception {
        Exception last = null;
        for (String source : VERSION_SOURCES) {
            try {
                return fetchFrom(source);
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("no source");
    }

    private static Info fetchFrom(String base) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(
                base + "?t=" + System.currentTimeMillis()).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "SetkaHesap");
        c.setRequestProperty("Cache-Control", "no-cache");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            String body = readAll(c.getInputStream());
            JSONObject o = new JSONObject(body);
            Info i = new Info();
            i.code = o.optInt("versionCode", 0);
            i.name = o.optString("versionName", "?");
            i.url = o.optString("apkUrl", "");
            i.notes = o.optString("notes", "");
            if (i.url.isEmpty()) throw new IOException("apkUrl missing");
            return i;
        } finally {
            c.disconnect();
        }
    }

    static File download(Context ctx, String url, Progress cb) throws Exception {
        File out = new File(ctx.getCacheDir(), "update.apk");
        if (out.exists() && !out.delete()) throw new IOException("cache file locked");

        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "SetkaHesap");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            long total = c.getContentLengthLong();
            try (InputStream in = c.getInputStream();
                 OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[64 * 1024];
                long done = 0;
                int n;
                int last = -1;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    done += n;
                    if (total > 0) {
                        int pct = (int) (done * 100 / total);
                        if (pct != last) {
                            last = pct;
                            if (cb != null) cb.onProgress(pct);
                        }
                    }
                }
            }
        } finally {
            c.disconnect();
        }
        return out;
    }

    /** Installs the APK through a PackageInstaller session (works for self-update). */
    static void install(Context ctx, File apk) throws Exception {
        PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(ctx.getPackageName());

        int id = pi.createSession(params);
        try (PackageInstaller.Session session = pi.openSession(id)) {
            try (OutputStream os = session.openWrite("base.apk", 0, apk.length());
                 FileInputStream in = new FileInputStream(apk)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                session.fsync(os);
            }

            Intent callback = new Intent(ctx, InstallReceiver.class).setAction(INSTALL_ACTION);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags |= PendingIntent.FLAG_MUTABLE;
            }
            PendingIntent pending = PendingIntent.getBroadcast(ctx, id, callback, flags);
            session.commit(pending.getIntentSender());
        }
    }

    private static String readAll(InputStream in) throws IOException {
        byte[] buf = new byte[8192];
        StringBuilder sb = new StringBuilder();
        int n;
        try {
            while ((n = in.read(buf)) > 0) {
                sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
            }
        } finally {
            in.close();
        }
        return sb.toString();
    }
}
