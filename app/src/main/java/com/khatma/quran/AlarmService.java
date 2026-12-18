package com.khatma.quran;

import android.net.Uri;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;
import androidx.core.app.NotificationCompat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class AlarmService extends Service {
    private static final String CHANNEL = "khatma_daily_wird_v3";
    private static final int NOTIFICATION_ID = 4108;
    private MediaPlayer melody;

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        int days = intent == null ? 30 : intent.getIntExtra("days", 30);
        String startDate = intent == null ? "" : intent.getStringExtra("startDate");
        String pages = todayPages(days, startDate);
        startForeground(NOTIFICATION_ID, buildNotification(pages));
        startQuranAlarmAudio();
        return START_STICKY;
    }

    private String todayPages(int days, String startDate) {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            fmt.setLenient(false);
            Date start = fmt.parse(startDate);
            Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
            a.setTime(start);
            a.set(Calendar.HOUR_OF_DAY, 0); a.set(Calendar.MINUTE, 0); a.set(Calendar.SECOND, 0); a.set(Calendar.MILLISECOND, 0);
            b.set(Calendar.HOUR_OF_DAY, 0); b.set(Calendar.MINUTE, 0); b.set(Calendar.SECOND, 0); b.set(Calendar.MILLISECOND, 0);
            long diff = Math.max(0, b.getTimeInMillis() - a.getTimeInMillis());
            int day = (int)(diff / 86400000L) + 1;
            int d = Math.max(1, days), elapsed = Math.min(day, d);
            int first = (int)Math.floor((elapsed - 1) * 604.0 / d) + 1;
            int last = (int)Math.floor(elapsed * 604.0 / d);
            return "ورد اليوم: الصفحات " + first + " إلى " + last;
        } catch (Exception e) {
            return "حان وقت وردك من القرآن الكريم";
        }
    }

    private String todayDates() {
        Calendar now = Calendar.getInstance();
        String[] months = {"جانفي","فيفري","مارس","أفريل","ماي","جوان","جويلية","أوت","سبتمبر","أكتوبر","نوفمبر","ديسمبر"};
        String gregorian = now.get(Calendar.DAY_OF_MONTH) + " " + months[now.get(Calendar.MONTH)] + " " + now.get(Calendar.YEAR) + "م";
        String hijri = "";
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                android.icu.text.SimpleDateFormat fmt = new android.icu.text.SimpleDateFormat("d MMMM y", new android.icu.util.ULocale("ar_TN@calendar=islamic-umalqura"));
                hijri = fmt.format(now.getTime()) + " هـ";
            } catch (Exception ignored) { }
        }
        return "الميلادي: " + gregorian + (hijri.isEmpty() ? "" : " — الهجري: " + hijri);
    }

    private Notification buildNotification(String pages) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (launch == null) launch = new Intent(this, MainActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(this, 4110, launch,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent full = new Intent(this, AlarmActivity.class);
        full.putExtra("wird_pages", pages);
        full.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent fullPending = PendingIntent.getActivity(this, 4112, full,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, StopAlarmReceiver.class);
        PendingIntent stopPending = PendingIntent.getBroadcast(this, 4111, stop,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("حان وقت وردك من القرآن الكريم")
            .setContentText(pages + " • " + todayDates())
            .setStyle(new NotificationCompat.BigTextStyle().bigText(pages + "\n" + todayDates()))
            .setContentIntent(fullPending)
            .setFullScreenIntent(fullPending, true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(android.R.drawable.ic_menu_view, "فتح الورد", openPending)
            .addAction(android.R.drawable.ic_media_pause, "إيقاف التنبيه", stopPending)
            .build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                "تنبيه ورد القرآن", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("تنبيه يومي بموعد الورد القرآني");
            channel.setSound(null, null);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    // Play the embedded Quran reminder at the maximum clean digital output level.
    private void startQuranAlarmAudio() {
        if (melody != null) return;
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
            Uri audioUri = Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.ya_hamel_al_quran);
            melody = new MediaPlayer();
            melody.setAudioAttributes(attributes);
            melody.setDataSource(this, audioUri);
            melody.setLooping(true);
            melody.setVolume(1.0f, 1.0f);
            melody.setOnPreparedListener(player -> {
                try { player.start(); } catch (Exception ignored) { }
            });
            melody.setOnErrorListener((player, what, extra) -> {
                try { player.release(); } catch (Exception ignored) { }
                melody = null;
                return true;
            });
            melody.prepareAsync();
        } catch (Exception ignored) {
            if (melody != null) {
                try { melody.release(); } catch (Exception ignoredAgain) { }
                melody = null;
            }
        }
    }

    @Override public void onDestroy() {
        if (melody != null) {
            try { if (melody.isPlaying()) melody.stop(); } catch (Exception ignored) { }
            try { melody.release(); } catch (Exception ignored) { }
            melody = null;
        }
        stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}