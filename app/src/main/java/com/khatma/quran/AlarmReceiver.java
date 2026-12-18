package com.khatma.quran;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import androidx.core.content.ContextCompat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Intent service = new Intent(context, AlarmService.class);
        service.putExtra("days", intent.getIntExtra("days", 30));
        service.putExtra("startDate", intent.getStringExtra("startDate"));
        ContextCompat.startForegroundService(context, service);
        AlarmScheduler.scheduleFromPrefs(context);
    }
}
