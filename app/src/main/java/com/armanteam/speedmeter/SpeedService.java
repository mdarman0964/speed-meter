package com.armanteam.speedmeter;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Foreground service: every second reads TrafficStats counters and
 * updates a persistent low-importance notification with live
 * download/upload speed and today's usage. Nothing leaves the phone.
 */
public class SpeedService extends Service {
    static final String ACTION_STOP = "com.armanteam.speedmeter.STOP";
    private static final String CHANNEL = "speed";
    private static final int NOTIF_ID = 1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long prevRx = -1, prevTx = -1, prevTime = 0;
    private String lastIconLabel = "";
    private Bitmap lastIconBitmap = null;
    private boolean ticking = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            long rx = Stats.rx(), tx = Stats.tx();
            long down = 0, up = 0;
            if (prevRx >= 0 && now > prevTime) {
                double sec = (now - prevTime) / 1000.0;
                if (rx > prevRx) down = (long) ((rx - prevRx) / sec);
                if (tx > prevTx) up = (long) ((tx - prevTx) / sec);
            }
            prevRx = rx;
            prevTx = tx;
            prevTime = now;
            Stats.accumulate(SpeedService.this);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.notify(NOTIF_ID, buildNotification(down, up));
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, Stats.t(this, "ইন্টারনেট স্পিড", "Internet Speed"),
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription(Stats.t(this, "লাইভ ডাউনলোড/আপলোড স্পিড",
                    "Live download/upload speed"));
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            getSharedPreferences(Stats.PREFS, MODE_PRIVATE)
                    .edit().putBoolean(Stats.KEY_RUNNING, false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        getSharedPreferences(Stats.PREFS, MODE_PRIVATE)
                .edit().putBoolean(Stats.KEY_RUNNING, true).apply();
        Notification n = buildNotification(0, 0);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
        if (!ticking) {
            ticking = true;
            prevRx = -1;
            handler.post(tick);
        }
        return START_STICKY;
    }

    private Notification buildNotification(long down, long up) {
        NotificationManager nm0 = getSystemService(NotificationManager.class);
        if (nm0 != null) {
            String name = Stats.t(this, "ইন্টারনেট স্পিড", "Internet Speed");
            NotificationChannel existing = nm0.getNotificationChannel(CHANNEL);
            if (existing == null || !name.contentEquals(existing.getName())) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL, name, NotificationManager.IMPORTANCE_LOW);
                ch.setDescription(Stats.t(this, "লাইভ ডাউনলোড/আপলোড স্পিড",
                        "Live download/upload speed"));
                ch.setShowBadge(false);
                nm0.createNotificationChannel(ch);
            }
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, SpeedService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(Icon.createWithBitmap(speedIcon(down)))
                .setContentTitle("↓ " + Stats.speed(down) + "   ↑ " + Stats.speed(up))
                .setContentText(Stats.t(this, "আজ: ↓ ", "Today: ↓ ")
                        + Stats.size(Stats.todayRx(this))
                        + "  ↑ " + Stats.size(Stats.todayTx(this)))
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .addAction(new Notification.Action.Builder(null,
                        Stats.t(this, "বন্ধ করুন", "Stop"), stopPi).build())
                .build();
    }

    /**
     * Draws the current download speed as the notification small icon.
     *
     * The canvas MUST be square and filled edge to edge: Android scales the
     * small icon into a square status-bar slot, so the old wide 240x160
     * bitmap (number occupying only the left part, arrow on the right) was
     * shrunk until the digits were unreadable on Boss's phone. Now the
     * number sits in the top strip of a 256x256 canvas and the unit in
     * the bottom strip. No arrow/symbol (Boss: "চিহ্ন দেওয়া লাগবে না").
     *
     * The font size is FIXED, derived once from a 3-digit reference
     * ("888", the widest digits): Boss wants the number always the same
     * size as when 3 digits are shown (his screenshot: 155 KB/s), not
     * growing huge for 1 digit and shrinking for 3. So 8, 55 and 155
     * all render at identical digit height, just centred. White on
     * transparent, because Android tints small icons by their alpha.
     * Cached while the label is unchanged.
     */
    private Bitmap speedIcon(long down) {
        String value = Stats.iconValue(down);
        String unit = Stats.iconUnit(down);
        String label = value + unit;
        if (label.equals(lastIconLabel) && lastIconBitmap != null) return lastIconBitmap;
        int s = 256;
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        // Condensed bold keeps 3 digits wide-and-tall instead of narrow;
        // fake-bold thickens strokes so they survive the tiny status size.
        paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        paint.setFakeBoldText(true);
        // Number: fixed size from the 3-digit reference, centred.
        drawFixed(c, paint, value, "888", s / 2f, 0f, s - 4f, 176f);
        // Unit below, also fixed size. No arrow/symbol anywhere.
        drawFixed(c, paint, unit, "KB/s", s / 2f, 182f, s - 4f, 72f);
        lastIconLabel = label;
        lastIconBitmap = bmp;
        return bmp;
    }

    /**
     * Draws text centred at cx with its glyph box starting at top, at a
     * FIXED font size: the size is computed from {@code reference} fitted
     * into maxW x maxH, then the actual text is drawn at that same size
     * whatever its length. Digit height therefore never changes with
     * digit count. Uses real glyph bounds, not font metrics.
     */
    private void drawFixed(Canvas c, Paint paint, String text, String reference,
                           float cx, float top, float maxW, float maxH) {
        android.graphics.Rect ref = new android.graphics.Rect();
        paint.setTextSize(100f);
        paint.getTextBounds(reference, 0, reference.length(), ref);
        float scale = Math.min(maxW / ref.width(), maxH / ref.height());
        paint.setTextSize(100f * scale);
        // Baseline from the reference's glyph top, so every value sits at
        // exactly the same height/position as the 3-digit reference.
        paint.getTextBounds(reference, 0, reference.length(), ref);
        float baseline = top - ref.top;
        android.graphics.Rect bounds = new android.graphics.Rect();
        paint.getTextBounds(text, 0, text.length(), bounds);
        float x = cx - bounds.width() / 2f - bounds.left;
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText(text, x, baseline, paint);
    }

    /** If the system/swipe kills us while Boss wants it on, come back. */
    private void scheduleRestart() {
        boolean wanted = getSharedPreferences(Stats.PREFS, MODE_PRIVATE)
                .getBoolean(Stats.KEY_RUNNING, false);
        if (!wanted) return;
        AlarmManager am = getSystemService(AlarmManager.class);
        if (am == null) return;
        Intent i = new Intent(this, SpeedService.class);
        PendingIntent pi = PendingIntent.getForegroundService(this, 2, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long at = System.currentTimeMillis() + 2000;
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        scheduleRestart();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        ticking = false;
        scheduleRestart();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
