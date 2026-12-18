package com.khatma.quran;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import androidx.core.app.NotificationCompat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class AlarmService extends Service {
    private static final String CHANNEL = "khatma_daily_wird";
    private static final int NOTIFICATION_ID = 4108;
    private AudioTrack alarmTrack;
    private final Handler handler = new Handler();
    private final Runnable repeatSound = new Runnable() {
        @Override public void run() {
            if (ringtone != null && !ringtone.isPlaying()) ringtone.play();
            handler.postDelayed(this, 10000);
        }
    };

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
        startAlarmTone();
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
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        Intent fullScreen = new Intent(this, AlarmActivity.class);
        fullScreen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent fullScreenPending = PendingIntent.getActivity(this, 4112, fullScreen,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent openPending = PendingIntent.getActivity(this, 4110, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, StopAlarmReceiver.class);
        PendingIntent stopPending = PendingIntent.getBroadcast(this, 4111, stop,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("حان وقت وردك من القرآن الكريم")
            .setContentText(pages + " • " + todayDates())
            .setStyle(new NotificationCompat.BigTextStyle().bigText(pages + "\\n" + todayDates() + " — اضغط إيقاف التنبيه لإسكات الصوت."))
            .setContentIntent(fullScreenPending)
            .setFullScreenIntent(fullScreenPending, true)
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

    private void startAlarmTone() {
        try {
            final int rate = 22050;
            final int seconds = 3;
            short[] pcm = new short[rate * seconds];
            double[] notes = {659.25, 783.99, 987.77, 783.99, 659.25, 523.25};
            int noteLength = rate / 2;
            for (int i = 0; i < pcm.length; i++) {
                int note = Math.min(notes.length - 1, i / noteLength);
                int local = i % noteLength;
                double t = local / (double) rate;
                double attack = Math.min(1.0, local / (rate * 0.035));
                double decay = Math.exp(-3.2 * t);
                double fundamental = Math.sin(2 * Math.PI * notes[note] * t);
                double harmonic = 0.28 * Math.sin(2 * Math.PI * notes[note] * 2.01 * t);
                double soft = 0.12 * Math.sin(2 * Math.PI * notes[note] * 3.0 * t);
                double sample = (fundamental + harmonic + soft) * attack * decay * 0.28;
                pcm[i] = (short)(Math.max(-1, Math.min(1, sample)) * Short.MAX_VALUE);
            }
            int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            alarmTrack = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(Math.max(min, pcm.length * 2))
                .setTransferMode(AudioTrack.MODE_STATIC).build();
            alarmTrack.write(pcm, 0, pcm.length);
            alarmTrack.setLoopPoints(0, pcm.length, -1);
            alarmTrack.play();
        } catch (Exception ignored) { }
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (alarmTrack != null) {
            try { alarmTrack.stop(); alarmTrack.release(); } catch (Exception ignored) { }
            alarmTrack = null;
        }
        stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
