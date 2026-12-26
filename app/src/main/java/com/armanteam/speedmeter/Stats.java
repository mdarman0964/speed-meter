package com.armanteam.speedmeter;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.TrafficStats;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Local-only speed/data accounting from Android TrafficStats counters. */
final class Stats {
    static final String PREFS = "speed_meter";
    static final String KEY_RUNNING = "running";
    static final String KEY_BOOT = "boot_start";
    static final String KEY_LANG = "language"; // "en" (default) or "bn"

    /** English by default (Boss 2026-12-26); choice is remembered. */
    static boolean english(Context ctx) {
        return !"bn".equals(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LANG, "en"));
    }

    static void setEnglish(Context ctx, boolean english) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_LANG, english ? "en" : "bn").apply();
    }

    static String t(Context ctx, String bn, String en) {
        return english(ctx) ? en : bn;
    }
    private static final String KEY_DAY = "day";
    private static final String KEY_TODAY_RX = "today_rx";
    private static final String KEY_TODAY_TX = "today_tx";
    private static final String KEY_LAST_RX = "last_rx";
    private static final String KEY_LAST_TX = "last_tx";
    private static final String KEY_TODAY_MOBILE = "today_mobile";
    private static final String KEY_TODAY_WIFI = "today_wifi";
    private static final String KEY_LAST_MOBILE_RX = "last_mobile_rx";
    private static final String KEY_LAST_MOBILE_TX = "last_mobile_tx";
    private static final String KEY_HISTORY = "history"; // date,mobile,wifi;... newest first

    private Stats() {}

    static long rx() {
        long v = TrafficStats.getTotalRxBytes();
        return v == TrafficStats.UNSUPPORTED ? 0 : v;
    }

    static long tx() {
        long v = TrafficStats.getTotalTxBytes();
        return v == TrafficStats.UNSUPPORTED ? 0 : v;
    }

    @SuppressWarnings("deprecation")
    private static long mobileRx() {
        long v = TrafficStats.getMobileRxBytes();
        return v == TrafficStats.UNSUPPORTED ? -1 : v;
    }

    @SuppressWarnings("deprecation")
    private static long mobileTx() {
        long v = TrafficStats.getMobileTxBytes();
        return v == TrafficStats.UNSUPPORTED ? -1 : v;
    }

    /** Called once per second by the service: accumulates today's usage. */
    static void accumulate(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        long rx = rx(), tx = tx();
        long mRx = mobileRx(), mTx = mobileTx();
        long todayRx = p.getLong(KEY_TODAY_RX, 0);
        long todayTx = p.getLong(KEY_TODAY_TX, 0);
        long todayMobile = p.getLong(KEY_TODAY_MOBILE, 0);
        long todayWifi = p.getLong(KEY_TODAY_WIFI, 0);
        long lastRx = p.getLong(KEY_LAST_RX, -1);
        long lastTx = p.getLong(KEY_LAST_TX, -1);
        long lastMRx = p.getLong(KEY_LAST_MOBILE_RX, -1);
        long lastMTx = p.getLong(KEY_LAST_MOBILE_TX, -1);
        String storedDay = p.getString(KEY_DAY, "");
        SharedPreferences.Editor e = p.edit();
        if (!today.equals(storedDay)) {
            // Archive the finished day into history (keep newest 60 days).
            if (!storedDay.isEmpty() && (todayMobile > 0 || todayWifi > 0)) {
                String entry = storedDay + "," + todayMobile + "," + todayWifi;
                String hist = p.getString(KEY_HISTORY, "");
                String[] parts = hist.isEmpty() ? new String[0] : hist.split(";");
                StringBuilder sb = new StringBuilder(entry);
                int kept = 1;
                for (String part : parts) {
                    if (kept >= 60) break;
                    if (!part.startsWith(storedDay + ",")) { sb.append(";").append(part); kept++; }
                }
                e.putString(KEY_HISTORY, sb.toString());
            }
            todayRx = 0; todayTx = 0; todayMobile = 0; todayWifi = 0;
            lastRx = rx; lastTx = tx; lastMRx = mRx; lastMTx = mTx;
        }
        // Counters reset on reboot; a negative diff is ignored, not subtracted.
        long dRx = (lastRx >= 0 && rx > lastRx) ? rx - lastRx : 0;
        long dTx = (lastTx >= 0 && tx > lastTx) ? tx - lastTx : 0;
        todayRx += dRx;
        todayTx += dTx;
        long dMobile = 0;
        if (mRx >= 0 && lastMRx >= 0 && mRx > lastMRx) dMobile += mRx - lastMRx;
        if (mTx >= 0 && lastMTx >= 0 && mTx > lastMTx) dMobile += mTx - lastMTx;
        long dTotal = dRx + dTx;
        if (dMobile > dTotal) dMobile = dTotal;
        // If the phone does not report mobile counters, everything counts as WiFi.
        todayMobile += dMobile;
        todayWifi += dTotal - dMobile;
        e.putString(KEY_DAY, today)
                .putLong(KEY_TODAY_RX, todayRx)
                .putLong(KEY_TODAY_TX, todayTx)
                .putLong(KEY_TODAY_MOBILE, todayMobile)
                .putLong(KEY_TODAY_WIFI, todayWifi)
                .putLong(KEY_LAST_RX, rx)
                .putLong(KEY_LAST_TX, tx)
                .putLong(KEY_LAST_MOBILE_RX, mRx)
                .putLong(KEY_LAST_MOBILE_TX, mTx)
                .apply();
    }

    /** Rows newest first: [date, mobileBytes, wifiBytes]; first row is today. */
    static List<long[]> historyMobileWifi(Context ctx, List<String> datesOut) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<long[]> rows = new ArrayList<>();
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        datesOut.add(today);
        rows.add(new long[]{p.getLong(KEY_TODAY_MOBILE, 0), p.getLong(KEY_TODAY_WIFI, 0)});
        String hist = p.getString(KEY_HISTORY, "");
        if (!hist.isEmpty()) {
            for (String part : hist.split(";")) {
                String[] f = part.split(",");
                if (f.length != 3 || f[0].equals(today)) continue;
                try {
                    datesOut.add(f[0]);
                    rows.add(new long[]{Long.parseLong(f[1]), Long.parseLong(f[2])});
                } catch (NumberFormatException ignored) {}
            }
        }
        return rows;
    }

    static long todayRx(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_TODAY_RX, 0);
    }

    static long todayTx(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_TODAY_TX, 0);
    }

    /** Short number for the status-bar icon, e.g. "8" or "2.4". */
    static String iconValue(long bytesPerSec) {
        double kb = bytesPerSec / 1024.0;
        if (kb < 999.5) return String.valueOf(Math.round(kb));
        double mb = kb / 1024.0;
        if (mb < 9.95) return String.format(Locale.US, "%.1f", mb);
        return String.valueOf(Math.round(mb));
    }

    static String iconUnit(long bytesPerSec) {
        return bytesPerSec / 1024.0 < 999.5 ? "KB/s" : "MB/s";
    }

    static String speed(long bytesPerSec) {
        if (bytesPerSec < 1024) return bytesPerSec + " B/s";
        if (bytesPerSec < 1024 * 1024)
            return String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1024.0);
        return String.format(Locale.US, "%.2f MB/s", bytesPerSec / 1048576.0);
    }

    static String size(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024)
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024)
            return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0);
    }
}
