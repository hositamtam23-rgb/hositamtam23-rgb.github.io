package kr.commute;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import java.util.Calendar;

/** Fires on weekday mornings (and after reboot) to post the briefing notification. */
public class AlarmReceiver extends BroadcastReceiver {
    private static final int FLAG_IMMUTABLE = 0x04000000; // PendingIntent.FLAG_IMMUTABLE, API 23 jar lacks it
    private static final String CHANNEL = "alarm"; // channel sound/importance are fixed once created, so new id

    @Override
    public void onReceive(final Context ctx, Intent intent) {
        final Context app = ctx.getApplicationContext();
        schedule(app);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        final PendingResult done = goAsync();
        new Thread(new Runnable() {
            public void run() {
                try {
                    postBriefing(app, Briefing.build(app));
                } finally {
                    done.finish();
                }
            }
        }).start();
    }

    /** Next weekday (Mon–Fri) at hour:minute strictly after `now`. */
    public static long nextTrigger(long now, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
        while (c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY || c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY)
            c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    public static void schedule(Context ctx) {
        SharedPreferences p = Briefing.prefs(ctx);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 0, new Intent(ctx, AlarmReceiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE);
        if (p.getString("from", "").isEmpty()) { am.cancel(pi); return; }
        long at = nextTrigger(System.currentTimeMillis(), p.getInt("hour", 7), p.getInt("minute", 0));
        try { // exact, Doze-proof alarm (shows the alarm icon in the status bar)
            PendingIntent show = PendingIntent.getActivity(ctx, 1, new Intent(ctx, MainActivity.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), pi);
        } catch (SecurityException e) { // exact-alarm permission revoked: still fire, maybe a few minutes late
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    static void postBriefing(Context ctx, String text) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        AudioAttributes alarm = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build();
        long[] buzz = {0, 800, 400, 800};
        Notification.Builder b = new Notification.Builder(ctx)
                .setSound(sound, alarm).setVibrate(buzz).setPriority(Notification.PRIORITY_MAX)
                .setCategory(Notification.CATEGORY_ALARM);
        if (Build.VERSION.SDK_INT >= 26) {
            try { // NotificationChannel is API 26; we compile against API 23, so go through reflection.
                Class<?> ch = Class.forName("android.app.NotificationChannel");
                Object channel = ch.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance(CHANNEL, "출근 알람", 4 /* IMPORTANCE_HIGH */);
                ch.getMethod("setSound", Uri.class, AudioAttributes.class).invoke(channel, sound, alarm);
                ch.getMethod("enableVibration", boolean.class).invoke(channel, true);
                ch.getMethod("setVibrationPattern", long[].class).invoke(channel, (Object) buzz);
                NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(nm, channel);
                Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, CHANNEL);
            } catch (Exception ignored) {
            }
        }
        PendingIntent open = PendingIntent.getActivity(ctx, 0, new Intent(ctx, MainActivity.class).putExtra("speak", true),
                PendingIntent.FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE);
        String first = text.contains("\n") ? text.substring(0, text.indexOf('\n')) : text;
        Notification n = b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("⏰ 오늘 출근 브리핑")
                .setContentText(first)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        n.flags |= Notification.FLAG_INSISTENT; // keep ringing until she taps or swipes it
        nm.notify(1, n);
    }

    public static void main(String[] a) {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.NOVEMBER, 30, 6, 0, 0); // Monday 06:00
        c.set(Calendar.MILLISECOND, 0);
        long mon6 = c.getTimeInMillis();
        check(nextTrigger(mon6, 7, 0) - mon6 == 3600_000L);                 // same day, later
        c.set(2026, Calendar.DECEMBER, 4, 8, 0, 0);                          // Friday 08:00
        Calendar n = Calendar.getInstance();
        n.setTimeInMillis(nextTrigger(c.getTimeInMillis(), 7, 0));
        check(n.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY && n.get(Calendar.DAY_OF_MONTH) == 7 && n.get(Calendar.HOUR_OF_DAY) == 7);
        c.set(2026, Calendar.DECEMBER, 1, 7, 0, 0);                          // Tuesday exactly 07:00 -> Wednesday
        n.setTimeInMillis(nextTrigger(c.getTimeInMillis(), 7, 0));
        check(n.get(Calendar.DAY_OF_WEEK) == Calendar.WEDNESDAY);
        System.out.println("Schedule OK");
    }

    private static void check(boolean b) { if (!b) throw new AssertionError(); }
}
