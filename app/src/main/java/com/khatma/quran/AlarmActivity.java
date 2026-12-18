package com.khatma.quran;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class AlarmActivity extends Activity {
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
        getWindow().setStatusBarColor(Color.rgb(8, 20, 17));
        getWindow().setNavigationBarColor(Color.rgb(8, 20, 17));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(28, 42, 28, 42);
        root.setBackgroundColor(Color.rgb(8, 20, 17));

        TextView emblem = new TextView(this);
        emblem.setText("☾");
        emblem.setTextColor(Color.rgb(218, 180, 99));
        emblem.setTextSize(58);
        emblem.setGravity(Gravity.CENTER);
        root.addView(emblem, new LinearLayout.LayoutParams(-1, 90));

        TextView title = new TextView(this);
        title.setText("حان وقت وردك من القرآن الكريم");
        title.setTextColor(Color.rgb(248, 239, 218));
        title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView sub = new TextView(this);
        String pages = getIntent().getStringExtra("wird_pages");
        sub.setText(pages == null ? "خذ وقتك مع كتاب الله" : pages);
        sub.setTextColor(Color.rgb(218, 180, 99));
        sub.setTextSize(18);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = 20;
        root.addView(sub, sp);

        Button stop = new Button(this);
        stop.setText("إيقاف التنبيه");
        stop.setTextSize(21);
        stop.setTextColor(Color.WHITE);
        stop.setAllCaps(false);
        stop.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(174, 48, 48)));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, 74);
        bp.topMargin = 54;
        root.addView(stop, bp);
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, AlarmService.class));
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(4108);
            finish();
        });

        Button open = new Button(this);
        open.setText("الذهاب إلى الورد");
        open.setTextSize(19);
        open.setTextColor(Color.rgb(20, 18, 13));
        open.setAllCaps(false);
        open.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(218, 180, 99)));
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(-1, 66);
        op.topMargin = 18;
        root.addView(open, op);
        open.setOnClickListener(v -> {
            stopService(new Intent(this, AlarmService.class));
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(4108);
            Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (launch != null) { launch.putExtra("open_wird", true); launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP); startActivity(launch); }
            finish();
        });
        setContentView(root);
    }
}