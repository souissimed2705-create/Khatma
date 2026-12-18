package com.khatma.quran;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.View;
import android.view.Gravity;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.JavascriptInterface;
import android.app.AlarmManager;
import android.app.TimePickerDialog;
import android.app.NotificationManager;
import android.app.AlertDialog;
import android.widget.TimePicker;
import java.util.Locale;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import androidx.webkit.WebViewAssetLoader;

public class MainActivity extends Activity {
    private WebView webView;
    private WebViewAssetLoader assetLoader;
    private static final int REQUEST_NOTIFICATIONS = 4109;
    private static final String PERMISSION_PREFS = "khatma_permission_setup";

    private void scheduleReminderIfAllowed() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (!am.canScheduleExactAlarms()) return;
        }
        AlarmScheduler.scheduleFromPrefs(this);
    }

    // Ask for reminder-related access once, when the app is first opened.
    private void continueFirstLaunchPermissionSetup() {
        SharedPreferences p = getSharedPreferences(PERMISSION_PREFS, MODE_PRIVATE);
        if (p.getBoolean("complete", false)) return;

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !p.getBoolean("notification_prompted", false)) {
            p.edit().putBoolean("notification_prompted", true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
            return;
        }

        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (!am.canScheduleExactAlarms() && !p.getBoolean("exact_prompted", false)) {
                p.edit().putBoolean("exact_prompted", true).apply();
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName())));
                    return;
                } catch (Exception ignored) { }
            }
        }

        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && !nm.canUseFullScreenIntent() && !p.getBoolean("fullscreen_prompted", false)) {
                p.edit().putBoolean("fullscreen_prompted", true).apply();
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:" + getPackageName())));
                    return;
                } catch (Exception ignored) { }
            }
        }

        if (Build.VERSION.SDK_INT >= 23) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())
                    && !p.getBoolean("battery_prompted", false)) {
                p.edit().putBoolean("battery_prompted", true).apply();
                new AlertDialog.Builder(this)
                    .setTitle("السماح بالتنبيه في موعده")
                    .setMessage("للمحافظة على وصول تذكير القرآن في وقته، يُستحسن السماح لتطبيق خَتْمَة بالعمل دون تقييد البطارية. هل تريد فتح إعداد السماح؟")
                    .setPositiveButton("فتح الإعدادات", (dialog, which) -> {
                        try {
                            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName()));
                            startActivity(intent);
                        } catch (Exception ignored) {
                            try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
                            catch (Exception ignoredAgain) { }
                        }
                    })
                    .setNegativeButton("ليس الآن", (dialog, which) -> {
                        p.edit().putBoolean("complete", true).apply();
                    })
                    .setOnCancelListener(dialog -> p.edit().putBoolean("complete", true).apply())
                    .show();
                return;
            }
        }
        p.edit().putBoolean("complete", true).apply();
    }

    private void ensureReminderSetup() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
            return;
        }
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (!am.canScheduleExactAlarms()) {
                try { startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))); }
                catch (Exception ignored) { }
                return;
            }
        }
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager notifications = getSystemService(NotificationManager.class);
            if (notifications != null && !notifications.canUseFullScreenIntent()) {
                try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName()))); }
                catch (Exception ignored) { }
                return;
            }
        }
        scheduleReminderIfAllowed();
    }

    private class ReminderBridge {
        @JavascriptInterface
        public void scheduleDailyReminder(int hour, int minute, int days, String startDate) {
            SharedPreferences p = getSharedPreferences("khatma_reminder", MODE_PRIVATE);
            p.edit().putBoolean("enabled", true).putInt("hour", Math.max(0, Math.min(23, hour)))
                .putInt("minute", Math.max(0, Math.min(59, minute)))
                .putInt("days", Math.max(1, Math.min(365, days)))
                .putString("startDate", startDate == null ? "" : startDate).apply();
            runOnUiThread(() -> ensureReminderSetup());
        }

        @JavascriptInterface
        public void pickReminderTime(int hour, int minute) {
            runOnUiThread(() -> {
                TimePickerDialog picker = new TimePickerDialog(MainActivity.this,
                    (TimePicker view, int selectedHour, int selectedMinute) -> {
                        if (webView != null) {
                            String value = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute);
                            webView.evaluateJavascript("window.setReminderTime && window.setReminderTime('" + value + "')", null);
                        }
                    }, Math.max(0, Math.min(23, hour)), Math.max(0, Math.min(59, minute)), true);
                picker.setTitle("اختيار موعد ورد القرآن");
                picker.show();
            });
        }

        @JavascriptInterface
        public void stopCurrentAlarm() {
            runOnUiThread(() -> stopService(new Intent(MainActivity.this, AlarmService.class)));
        }

        @JavascriptInterface
        public void disableDailyReminder() {
            getSharedPreferences("khatma_reminder", MODE_PRIVATE).edit().putBoolean("enabled", false).apply();
            runOnUiThread(() -> AlarmScheduler.cancel(MainActivity.this));
        }
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
    }

    private void showError(Throwable t) {
        android.widget.TextView message = new android.widget.TextView(this);
        message.setText("تعذّر تشغيل خَتْمَة\n\n" + t.getClass().getSimpleName() + "\n" + String.valueOf(t.getMessage()));
        message.setTextColor(Color.WHITE);
        message.setTextSize(18);
        message.setGravity(Gravity.CENTER);
        message.setPadding(30, 30, 30, 30);
        message.setBackgroundColor(Color.rgb(18, 16, 13));
        setContentView(message);
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            hideBars();
            assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(getApplicationContext()))
                .build();

            webView = new WebView(this);
            webView.setBackgroundColor(Color.rgb(9, 8, 7));
            webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setBuiltInZoomControls(false);
            settings.setDisplayZoomControls(false);
            settings.setSupportZoom(false);
            settings.setLoadsImagesAutomatically(true);
            settings.setLoadWithOverviewMode(true);
            settings.setUseWideViewPort(true);

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, android.webkit.WebResourceRequest request) {
                    return assetLoader.shouldInterceptRequest(request.getUrl());
                }
                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    if (getIntent() != null && getIntent().getBooleanExtra("open_wird", false)) {
                        view.evaluateJavascript("window.khatmaOpenToday && window.khatmaOpenToday()", null);
                        getIntent().removeExtra("open_wird");
                    }
                }
            });
            webView.setWebChromeClient(new WebChromeClient());
            webView.addJavascriptInterface(new ReminderBridge(), "AndroidReminder");
            setContentView(webView);
            webView.loadUrl("https://appassets.androidplatform.net/assets/www/index.html");
        } catch (Throwable t) {
            showError(t);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        continueFirstLaunchPermissionSetup();
        scheduleReminderIfAllowed();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS) {
            continueFirstLaunchPermissionSetup();
            scheduleReminderIfAllowed();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars();
    }

    @Override
    public void onBackPressed() {
        if (webView == null) {
            super.onBackPressed();
            return;
        }
        webView.evaluateJavascript(
            "window.khatmaHandleBack ? window.khatmaHandleBack() : false",
            value -> {
                if (!"true".equals(value)) finish();
            }
        );
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra("open_wird", false) && webView != null) {
            webView.evaluateJavascript("window.khatmaOpenToday && window.khatmaOpenToday()", null);
            intent.removeExtra("open_wird");
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
