package com.khatma.quran;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

public class AlarmActivity extends Activity {
    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView makeText(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().setStatusBarColor(Color.rgb(7, 18, 15));
        getWindow().setNavigationBarColor(Color.rgb(7, 18, 15));

        final int gold = Color.rgb(225, 190, 112);
        final int cream = Color.rgb(250, 244, 229);
        final int dark = Color.rgb(12, 29, 24);

        LinearLayout screen = new LinearLayout(this);
        screen.setGravity(Gravity.CENTER);
        screen.setPadding(dp(22), dp(28), dp(22), dp(28));
        screen.setBackgroundColor(Color.rgb(7, 18, 15));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(22), dp(26), dp(22), dp(24));
        card.setBackground(shape(Color.rgb(20, 43, 35), 24));
        card.setElevation(dp(12));

        TextView emblem = makeText("☾", 48, gold, true);
        card.addView(emblem, new LinearLayout.LayoutParams(-1, dp(58)));

        TextView title = makeText("حان وقت وردك من القرآن الكريم", 23, cream, true);
        title.setLineSpacing(dp(3), 1.0f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(12);
        card.addView(title, titleParams);

        TextView sub = makeText(getIntent().getStringExtra("wird_pages") == null
            ? "خذ وقتك مع كتاب الله" : getIntent().getStringExtra("wird_pages"), 18, gold, true);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.topMargin = dp(14);
        subParams.bottomMargin = dp(24);
        card.addView(sub, subParams);

        TextView open = actionButton("📖   الذهاب إلى الختمة", gold, dark);
        LinearLayout.LayoutParams openParams = new LinearLayout.LayoutParams(-1, dp(68));
        openParams.bottomMargin = dp(14);
        card.addView(open, openParams);
        open.setOnClickListener(v -> {
            stopService(new Intent(this, AlarmService.class));
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(4108);
            Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (launch != null) {
                launch.putExtra("open_wird", true);
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(launch);
            }
            finish();
        });

        TextView stop = actionButton("⏹   إيقاف التنبيه", Color.rgb(177, 65, 58), Color.WHITE);
        card.addView(stop, new LinearLayout.LayoutParams(-1, dp(68)));
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, AlarmService.class));
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(4108);
            finish();
        });

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        screen.addView(card, cardParams);
        setContentView(screen);
    }

    private TextView actionButton(String label, int background, int foreground) {
        TextView button = makeText(label, 20, foreground, true);
        button.setSingleLine(false);
        button.setPadding(dp(10), dp(8), dp(10), dp(8));
        button.setBackground(shape(background, 16));
        button.setClickable(true);
        button.setFocusable(true);
        button.setElevation(dp(3));
        return button;
    }
}