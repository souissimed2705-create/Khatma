package com.khatma.quran;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;

public class AlarmActivity extends Activity {
    private int gold = Color.rgb(210, 174, 104);
    private TextView button(String text, int color) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextColor(Color.WHITE); v.setTextSize(21);
        v.setTypeface(Typeface.DEFAULT, Typeface.BOLD); v.setGravity(Gravity.CENTER);
        v.setPadding(18, 22, 18, 22);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color); bg.setCornerRadius(28); v.setBackground(bg);
        return v;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        getWindow().setStatusBarColor(Color.rgb(8, 19, 16));
        getWindow().setNavigationBarColor(Color.rgb(8, 19, 16));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(28, 36, 28, 36);
        root.setBackgroundColor(Color.rgb(8, 19, 16));
        TextView symbol = new TextView(this);
        symbol.setText("☾"); symbol.setTextColor(gold); symbol.setTextSize(66);
        symbol.setGravity(Gravity.CENTER);
        TextView title = new TextView(this);
        title.setText("حان وقت وردك من القرآن الكريم");
        title.setTextColor(Color.WHITE); title.setTextSize(27);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD); title.setGravity(Gravity.CENTER);
        title.setPadding(8, 20, 8, 18);
        TextView subtitle = new TextView(this);
        subtitle.setText("خذ وقتك مع كتاب الله");
        subtitle.setTextColor(gold); subtitle.setTextSize(18); subtitle.setGravity(Gravity.CENTER);
        TextView stop = button("إيقاف التنبيه", Color.rgb(166, 48, 43));
        TextView open = button("الذهاب إلى الورد", Color.rgb(39, 104, 78));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.setMargins(0, 26, 0, 0);
        root.addView(symbol); root.addView(title); root.addView(subtitle);
        root.addView(stop, bp); root.addView(open, bp);
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, AlarmService.class));
            finish();
        });
        open.setOnClickListener(v -> {
            stopService(new Intent(this, AlarmService.class));
            Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (launch != null) { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP); startActivity(launch); }
            finish();
        });
        setContentView(root);
    }
}