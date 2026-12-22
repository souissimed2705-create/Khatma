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
import android.webkit.WebResourceResponse;
import android.webkit.JavascriptInterface;
import android.app.AlarmManager;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

public class MainActivity extends Activity {
    private WebView webView;
    private WebViewAssetLoader assetLoader;
    private static final int REQUEST_NOTIFICATIONS = 4109;

    private void scheduleReminderIfAllowed() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (!am.canScheduleExactAlarms()) return;
        }
        AlarmScheduler.scheduleFromPrefs(this);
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

    private void showLoading() {
        android.widget.TextView message = new android.widget.TextView(this);
        message.setText("خَتْمَة\n\nجارٍ التحقق من التحديثات...");
        message.setTextColor(Color.rgb(238, 218, 177));
        message.setTextSize(21);
        message.setGravity(Gravity.CENTER);
        message.setPadding(30, 30, 30, 30);
        message.setBackgroundColor(Color.rgb(18, 16, 13));
        setContentView(message);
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

    private void startWebApp() {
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
                    Uri uri = request.getUrl();
                    String path = uri.getPath();
                    final String prefix = "/assets/";
                    if (path != null && path.startsWith(prefix)) {
                        String relative = path.substring(prefix.length());
                        File updated = IncrementalUpdateManager.findUpdatedAsset(MainActivity.this, relative);
                        if (updated != null) {
                            try {
                                return new WebResourceResponse(
                                    IncrementalUpdateManager.mimeType(relative),
                                    "UTF-8",
                                    new FileInputStream(updated)
                                );
                            } catch (IOException ignored) { }
                        }
                    }
                    return assetLoader.shouldInterceptRequest(uri);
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
    public void onCreate(Bundle state) {
        super.onCreate(state);
        hideBars();
        showLoading();
        // Updates are optional: when offline or when a server is unavailable, the last
        // installed web bundle (or the assets bundled in this APK) still opens normally.
        new Thread(() -> {
            IncrementalUpdateManager.checkAndInstall(getApplicationContext());
            runOnUiThread(this::startWebApp);
        }, "Khatma-Web-Update").start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        scheduleReminderIfAllowed();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) ensureReminderSetup();
            else AlarmScheduler.cancel(this);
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
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
