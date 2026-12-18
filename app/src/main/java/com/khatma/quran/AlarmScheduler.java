package com.khatma.quran;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.util.Calendar;

public final class AlarmScheduler {
    private AlarmScheduler() {}

    public static void schedule(Context context, int hour, int minute, int days, String startDate) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent intent = new Intent(context, AlarmReceiver.class);
        intent.putExtra("days", days);
        intent.putExtra("startDate", startDate);
        PendingIntent pending = PendingIntent.getBroadcast(context, 4107, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Calendar when = Calendar.getInstance();
        when.set(Calendar.HOUR_OF_DAY, hour);
        when.set(Calendar.MINUTE, minute);
        when.set(Calendar.SECOND, 0);
        when.set(Calendar.MILLISECOND, 0);
        if (!when.after(Calendar.getInstance())) when.add(Calendar.DAY_OF_YEAR, 1);
        if (Build.VERSION.SDK_INT >= 23) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when.getTimeInMillis(), pending);
        } else {
            manager.setExact(AlarmManager.RTC_WAKEUP, when.getTimeInMillis(), pending);
        }
    }

    public static void scheduleFromPrefs(Context context) {
        android.content.SharedPreferences p = context.getSharedPreferences("khatma_reminder", Context.MODE_PRIVATE);
        if (!p.getBoolean("enabled", false)) return;
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (!manager.canScheduleExactAlarms()) return;
        }
        int hour = p.getInt("hour", 9), minute = p.getInt("minute", 0);
        int days = p.getInt("days", 30);
        String startDate = p.getString("startDate", "");
        schedule(context, hour, minute, days, startDate);
    }

    public static void cancel(Context context) {
        Intent intent = new Intent(context, AlarmReceiver.class);
        PendingIntent pending = PendingIntent.getBroadcast(context, 4107, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        manager.cancel(pending);
    }
}
