package com.khatma.quran;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.View;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.JavascriptInterface;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.AlertDialog;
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
    private static final String PERMISSION_PREFS = "khatma_permission_setup_v2";

    private boolean permissionDialogVisible = false;

    private boolean reminderPermissionsGranted() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) return false;
        }
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && !nm.canUseFullScreenIntent()) return false;
        }
        return true;
    }

    private void scheduleReminderIfAllowed() {
        if (reminderPermissionsGranted()) AlarmScheduler.scheduleFromPrefs(this);
    }

    // Guide the user through only the permissions Android actually requires.
    // Battery-optimization exemption is optional and is deliberately not part of this flow.
    private void continueFirstLaunchPermissionSetup() {
        SharedPreferences p = getSharedPreferences(PERMISSION_PREFS, MODE_PRIVATE);
        if (p.getBoolean("complete", false)) return;

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (!p.getBoolean("notification_requested", false)) {
                p.edit().putBoolean("notification_requested", true).apply();
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
                return;
            }
            showPermissionDialog("السماح بالإشعارات",
                "يلزم السماح بالإشعارات حتى يصل تذكير الورد ويستطيع Android إظهار شاشة التنبيه.",
                () -> {
                    Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                    i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                    startActivity(i);
                });
            return;
        }

        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                showPermissionDialog("السماح بالتنبيه في وقته",
                    "فعّل السماح بالمنبّهات الدقيقة لتصل رسالة الورد في الموعد الذي اخترته.",
                    () -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName()))));
                return;
            }
        }

        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null && !nm.canUseFullScreenIntent()) {
                showPermissionDialog("السماح بملء الشاشة",
                    "فعّل السماح بعرض تنبيهات خَتْمَة بملء الشاشة حتى تظهر واجهة الورد فوق شاشة القفل.",
                    () -> startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:" + getPackageName()))));
                return;
            }
        }

        p.edit().putBoolean("complete", true).apply();
        scheduleReminderIfAllowed();
    }

    private void showPermissionDialog(String title, String message, Runnable openSettings) {
        if (permissionDialogVisible || isFinishing()) return;
        permissionDialogVisible = true;
        new AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("السماح الآن", (dialog, which) -> {
                permissionDialogVisible = false;
                try { openSettings.run(); }
                catch (Exception ignored) {
                    new AlertDialog.Builder(this)
                        .setMessage("تعذّر فتح صفحة الصلاحية تلقائياً. افتح إعدادات التطبيق وفعّل الصلاحية المطلوبة.")
                        .setPositiveButton("حسناً", null).show();
                }
            })
            .setNegativeButton("لاحقاً", (dialog, which) -> permissionDialogVisible = false)
            .setOnCancelListener(dialog -> permissionDialogVisible = false)
            .show();
    }

    private void ensureReminderSetup() {
        getSharedPreferences(PERMISSION_PREFS, MODE_PRIVATE).edit().putBoolean("complete", false).apply();
        continueFirstLaunchPermissionSetup();
        if (reminderPermissionsGranted()) scheduleReminderIfAllowed();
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
                // Numeric hour/minute wheels replace Android's circular analog clock face.
                LinearLayout pickerLayout = new LinearLayout(MainActivity.this);
                pickerLayout.setOrientation(LinearLayout.HORIZONTAL);
                pickerLayout.setGravity(Gravity.CENTER);
                pickerLayout.setPadding(dp(18), dp(8), dp(18), dp(8));

                NumberPicker hourPicker = new NumberPicker(MainActivity.this);
                hourPicker.setMinValue(0);
                hourPicker.setMaxValue(23);
                hourPicker.setValue(Math.max(0, Math.min(23, hour)));
                hourPicker.setFormatter(value -> String.format(Locale.US, "%02d", value));
                hourPicker.setWrapSelectorWheel(true);
                hourPicker.setContentDescription("الساعة");

                NumberPicker minutePicker = new NumberPicker(MainActivity.this);
                minutePicker.setMinValue(0);
                minutePicker.setMaxValue(59);
                minutePicker.setValue(Math.max(0, Math.min(59, minute)));
                minutePicker.setFormatter(value -> String.format(Locale.US, "%02d", value));
                minutePicker.setWrapSelectorWheel(true);
                minutePicker.setContentDescription("الدقيقة");

                LinearLayout hourColumn = new LinearLayout(MainActivity.this);
                hourColumn.setOrientation(LinearLayout.VERTICAL);
                hourColumn.setGravity(Gravity.CENTER);
                TextView hourLabel = new TextView(MainActivity.this);
                hourLabel.setText("الساعة");
                hourLabel.setTextColor(Color.rgb(48, 43, 34));
                hourLabel.setTextSize(16);
                hourLabel.setGravity(Gravity.CENTER);
                hourColumn.addView(hourLabel, new LinearLayout.LayoutParams(dp(100), dp(30)));
                hourColumn.addView(hourPicker, new LinearLayout.LayoutParams(dp(100), dp(150)));

                LinearLayout minuteColumn = new LinearLayout(MainActivity.this);
                minuteColumn.setOrientation(LinearLayout.VERTICAL);
                minuteColumn.setGravity(Gravity.CENTER);
                TextView minuteLabel = new TextView(MainActivity.this);
                minuteLabel.setText("الدقيقة");
                minuteLabel.setTextColor(Color.rgb(48, 43, 34));
                minuteLabel.setTextSize(16);
                minuteLabel.setGravity(Gravity.CENTER);
                minuteColumn.addView(minuteLabel, new LinearLayout.LayoutParams(dp(100), dp(30)));
                minuteColumn.addView(minutePicker, new LinearLayout.LayoutParams(dp(100), dp(150)));

                TextView colon = new TextView(MainActivity.this);
                colon.setText(":");
                colon.setTextColor(Color.rgb(48, 43, 34));
                colon.setTextSize(30);
                colon.setGravity(Gravity.CENTER);
                pickerLayout.addView(hourColumn);
                pickerLayout.addView(colon, new LinearLayout.LayoutParams(dp(28), dp(150)));
                pickerLayout.addView(minuteColumn);

                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("اختيار وقت التنبيه")
                    .setMessage("اختر الساعة والدقيقة بالأرقام.")
                    .setView(pickerLayout)
                    .setPositiveButton("اعتماد الوقت", (dialog, which) -> {
                        if (webView != null) {
                            String value = String.format(Locale.US, "%02d:%02d",
                                hourPicker.getValue(), minutePicker.getValue());
                            webView.evaluateJavascript(
                                "window.setReminderTime && window.setReminderTime('" + value + "')", null);
                        }
                    })
                    .setNegativeButton("إلغاء", null)
                    .show();
            });
        }

        private int dp(float value) {
            return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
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
            if (Build.VERSION.SDK_INT >= 33 && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                continueFirstLaunchPermissionSetup();
            } else {
                continueFirstLaunchPermissionSetup();
            }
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
