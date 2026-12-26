package com.armanteam.speedmeter;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.net.Uri;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * স্পিড মিটার — Boss's own internet speed meter.
 * No ads, no tracking, no location, no internet permission:
 * speed is read locally from Android TrafficStats counters.
 */
public class MainActivity extends Activity {
    private static final int REQ_NOTIFICATIONS = 1001;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView downView, upView, todayView, totalView, statusView;
    private TextView subView, downLabel, upLabel, noteView, histTitle, langLabel;
    private Button batteryButton, bnButton, enButton;
    private CheckBox bootBox;
    private TableLayout historyTable;
    private int tickCount = 0;
    private Button startButton, stopButton;
    private long prevRx = -1, prevTx = -1, prevTime = 0;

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
            downView.setText("↓ " + Stats.speed(down));
            upView.setText("↑ " + Stats.speed(up));
            todayView.setText(t("আজকের খরচ:  ↓ ", "Today:  ↓ ")
                    + Stats.size(Stats.todayRx(MainActivity.this))
                    + "   ↑ " + Stats.size(Stats.todayTx(MainActivity.this)));
            totalView.setText(t("ফোন চালু হওয়ার পর মোট:  ↓ ", "Since phone restart:  ↓ ")
                    + Stats.size(rx) + "   ↑ " + Stats.size(tx));
            refreshButtons();
            if (++tickCount % 10 == 1) refreshHistory();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences prefs = getSharedPreferences(Stats.PREFS, MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(Color.rgb(13, 17, 23));

        TextView title = text("⚡ Speed Meter", 30, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        subView = text("", 15, Color.rgb(180, 190, 205));
        subView.setGravity(Gravity.CENTER);
        subView.setPadding(0, dp(6), 0, dp(14));
        root.addView(subView);

        // Language switch: English by default, বাংলা option, remembered.
        langLabel = text("Language / ভাষা", 14, Color.rgb(150, 160, 175));
        langLabel.setGravity(Gravity.CENTER);
        root.addView(langLabel);
        LinearLayout langRow = new LinearLayout(this);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        langRow.setGravity(Gravity.CENTER);
        langRow.setPadding(0, dp(8), 0, dp(20));
        bnButton = button("বাংলা", Color.rgb(71, 85, 105));
        enButton = button("English", Color.rgb(71, 85, 105));
        bnButton.setTextSize(16);
        enButton.setTextSize(16);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(130),
                LinearLayout.LayoutParams.WRAP_CONTENT);
        llp.rightMargin = dp(10);
        bnButton.setLayoutParams(llp);
        enButton.setLayoutParams(new LinearLayout.LayoutParams(dp(130),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        bnButton.setOnClickListener(v -> setLanguage(false));
        enButton.setOnClickListener(v -> setLanguage(true));
        langRow.addView(bnButton);
        langRow.addView(enButton);
        root.addView(langRow);

        downView = text("↓ 0 B/s", 40, Color.rgb(88, 214, 141));
        downView.setGravity(Gravity.CENTER);
        root.addView(downView);
        downLabel = text("", 14, Color.rgb(150, 160, 175));
        downLabel.setGravity(Gravity.CENTER);
        downLabel.setPadding(0, 0, 0, dp(14));
        root.addView(downLabel);

        upView = text("↑ 0 B/s", 40, Color.rgb(96, 165, 250));
        upView.setGravity(Gravity.CENTER);
        root.addView(upView);
        upLabel = text("", 14, Color.rgb(150, 160, 175));
        upLabel.setGravity(Gravity.CENTER);
        upLabel.setPadding(0, 0, 0, dp(20));
        root.addView(upLabel);

        todayView = text("", 17, Color.WHITE);
        todayView.setGravity(Gravity.CENTER);
        root.addView(todayView);
        totalView = text("", 15, Color.rgb(180, 190, 205));
        totalView.setGravity(Gravity.CENTER);
        totalView.setPadding(0, dp(6), 0, dp(22));
        root.addView(totalView);

        statusView = text("", 15, Color.rgb(180, 190, 205));
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, 0, 0, dp(10));
        root.addView(statusView);

        startButton = button("", Color.rgb(22, 163, 74));
        startButton.setOnClickListener(v -> startSpeed());
        root.addView(startButton);

        stopButton = button("", Color.rgb(185, 28, 28));
        stopButton.setOnClickListener(v -> {
            stopService(new Intent(this, SpeedService.class));
            prefs.edit().putBoolean(Stats.KEY_RUNNING, false).apply();
            refreshButtons();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        stopButton.setLayoutParams(lp);
        root.addView(stopButton);

        bootBox = new CheckBox(this);
        bootBox.setTextColor(Color.WHITE);
        bootBox.setTextSize(16);
        bootBox.setChecked(prefs.getBoolean(Stats.KEY_BOOT, true));
        bootBox.setOnCheckedChangeListener((v, checked) ->
                prefs.edit().putBoolean(Stats.KEY_BOOT, checked).apply());
        bootBox.setPadding(0, dp(18), 0, 0);
        root.addView(bootBox);

        batteryButton = button("", Color.rgb(71, 85, 105));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(16);
        batteryButton.setLayoutParams(blp);
        batteryButton.setOnClickListener(v -> {
            PowerManager pm = getSystemService(PowerManager.class);
            if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
                statusView.setText(t("● ব্যাটারি ছাড় আগেই দেওয়া আছে", "● Battery exemption already granted"));
                return;
            }
            try {
                startActivity(new Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });
        root.addView(batteryButton);

        noteView = text("", 14, Color.rgb(150, 160, 175));
        noteView.setPadding(0, dp(16), 0, 0);
        root.addView(noteView);

        histTitle = text("", 19, Color.WHITE);
        histTitle.setPadding(0, dp(24), 0, dp(8));
        root.addView(histTitle);
        historyTable = new TableLayout(this);
        historyTable.setStretchAllColumns(true);
        root.addView(historyTable);
        refreshHistory();

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(13, 17, 23));
        scroll.addView(root);
        setContentView(scroll);
        applyLanguage();
        refreshButtons();
    }

    /** Date / Mobile / WiFi / Total table, like the Lite app screenshot. */
    private void refreshHistory() {
        if (historyTable == null) return;
        historyTable.removeAllViews();
        historyTable.addView(historyRow(t("তারিখ", "Date"), t("মোবাইল", "Mobile"), "WiFi", t("মোট", "Total"), true));
        List<String> dates = new ArrayList<>();
        List<long[]> rows = Stats.historyMobileWifi(this, dates);
        long weekMobile = 0, weekWifi = 0, monthMobile = 0, monthWifi = 0;
        String thisMonth = dates.isEmpty() ? "" : dates.get(0).substring(0, 7);
        for (int i = 0; i < rows.size(); i++) {
            long mobile = rows.get(i)[0], wifi = rows.get(i)[1];
            String label = i == 0 ? t("আজ", "Today") : dates.get(i);
            historyTable.addView(historyRow(label, Stats.size(mobile),
                    Stats.size(wifi), Stats.size(mobile + wifi), false));
            if (i < 7) { weekMobile += mobile; weekWifi += wifi; }
            if (dates.get(i).startsWith(thisMonth)) { monthMobile += mobile; monthWifi += wifi; }
        }
        historyTable.addView(historyRow(t("শেষ ৭ দিন", "Last 7 days"), Stats.size(weekMobile),
                Stats.size(weekWifi), Stats.size(weekMobile + weekWifi), true));
        historyTable.addView(historyRow(t("এই মাস", "This month"), Stats.size(monthMobile),
                Stats.size(monthWifi), Stats.size(monthMobile + monthWifi), true));
    }

    private TableRow historyRow(String a, String b, String c, String d, boolean header) {
        TableRow row = new TableRow(this);
        row.setBackgroundColor(header ? Color.rgb(30, 58, 95) : Color.rgb(22, 30, 43));
        String[] cells = {a, b, c, d};
        for (int i = 0; i < cells.length; i++) {
            TextView t = text(cells[i], 14, header ? Color.WHITE : Color.rgb(210, 220, 235));
            t.setPadding(dp(8), dp(6), dp(8), dp(6));
            t.setGravity(i == 0 ? Gravity.START : Gravity.END);
            row.addView(t);
        }
        return row;
    }

    private void startSpeed() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATIONS);
            return;
        }
        startForegroundService(new Intent(this, SpeedService.class));
        getSharedPreferences(Stats.PREFS, MODE_PRIVATE)
                .edit().putBoolean(Stats.KEY_RUNNING, true)
                .putBoolean(Stats.KEY_BOOT, true).apply();
        refreshButtons();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATIONS
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startSpeed();
        }
    }

    private String t(String bn, String en) {
        return Stats.t(this, bn, en);
    }

    private void setLanguage(boolean english) {
        Stats.setEnglish(this, english);
        applyLanguage();
        refreshButtons();
        refreshHistory();
        // If the service is running, its next 1-second tick rebuilds the
        // notification in the new language automatically.
    }

    /** Applies the remembered language (English default) to every label. */
    private void applyLanguage() {
        boolean en = Stats.english(this);
        subView.setText(t("বিজ্ঞাপন নেই, ট্র্যাকিং নেই, লোকেশন নেই",
                "No ads, no tracking, no location"));
        downLabel.setText(t("ডাউনলোড স্পিড", "Download speed"));
        upLabel.setText(t("আপলোড স্পিড", "Upload speed"));
        startButton.setText(t("▶ স্পিড দেখানো শুরু করো", "▶ Start showing speed"));
        stopButton.setText(t("⏹ বন্ধ করো", "⏹ Stop"));
        bootBox.setText(t("ফোন চালু হলে নিজে থেকে শুরু হবে",
                "Start automatically when the phone turns on"));
        batteryButton.setText(t("🔋 ব্যাটারি সাশ্রয় থেকে ছাড় দিন",
                "🔋 Allow battery exemption"));
        noteView.setText(t(
                "শুরু করলে উপরের স্ট্যাটাস বারেই স্পিডের সংখ্যা দেখা যাবে, নোটিফিকেশনেও লাইভ স্পিড থাকবে। "
                + "নোটিফিকেশনের অনুমতি চাইলে Allow দিন, না দিলে স্পিড দেখা যাবে না। "
                + "স্পিড ব্যাকগ্রাউন্ডে সবসময় চলবে — অ্যাপ সরিয়ে দিলেও বা ফোন আবার চালু হলেও নিজে শুরু হবে। "
                + "ব্যাটারি ছাড় না দিলে কিছু ফোনে বন্ধ হয়ে যেতে পারে, তাই উপরের বাটনে ছাড় দিয়ে দিন। "
                + "Samsung/Xiaomi-তে অ্যাপের ব্যাটারি সেটিং Unrestricted / No restrictions করে দিন।",
                "Once started, the speed number shows in the status bar at the top, "
                + "and the notification shows live speed too. "
                + "Allow the notification permission when asked, or the speed will not show. "
                + "It keeps running in the background — even if you swipe the app away "
                + "or restart the phone, it starts again by itself. "
                + "Some phones may stop it without the battery exemption, so grant it with the button above. "
                + "On Samsung/Xiaomi, set the app battery setting to Unrestricted / No restrictions."));
        histTitle.setText(t("📅 দিন অনুযায়ী ডেটা খরচ", "📅 Daily data usage"));
        // Highlight the selected language.
        bnButton.setAlpha(en ? 0.45f : 1f);
        enButton.setAlpha(en ? 1f : 0.45f);
    }

    private void refreshButtons() {
        boolean running = getSharedPreferences(Stats.PREFS, MODE_PRIVATE)
                .getBoolean(Stats.KEY_RUNNING, false);
        startButton.setEnabled(!running);
        startButton.setAlpha(running ? 0.4f : 1f);
        stopButton.setEnabled(running);
        stopButton.setAlpha(running ? 1f : 0.4f);
        statusView.setText(running
                ? t("● স্পিড দেখানো চলছে — নোটিফিকেশনে দেখুন",
                        "● Speed display is on — see the notification")
                : t("○ স্পিড দেখানো বন্ধ আছে", "○ Speed display is off"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        prevRx = -1;
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private Button button(String s, int bg) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(18);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(14));
        b.setBackground(d);
        b.setPadding(dp(16), dp(14), dp(16), dp(14));
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
