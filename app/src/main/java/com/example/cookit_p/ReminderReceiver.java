package com.example.cookit_p;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import java.util.Calendar;

/**
 * Handles two kinds of alarms (AlarmManager + BroadcastReceiver):
 *  - the daily evening reminder
 *  - the cooking timer that fires when a recipe timer ends
 * Also re-arms the daily reminder after a device reboot.
 */
public class ReminderReceiver extends BroadcastReceiver {

    public static final String CHANNEL_ID = "kitchen_reminders";
    public static final String ACTION_DAILY = "com.example.cookit_p.ACTION_DAILY";
    public static final String ACTION_TIMER = "com.example.cookit_p.ACTION_TIMER";
    public static final String EXTRA_TITLE = "title";

    private static final int REQ_DAILY = 2001;
    private static final int REQ_TIMER = 2002;

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            scheduleDaily(context);
            return;
        }
        if (ACTION_DAILY.equals(action)) {
            show(context, 1001, context.getString(R.string.notif_daily_title),
                    context.getString(R.string.notif_daily_text));
            scheduleDaily(context); // re-arm for tomorrow
        } else if (ACTION_TIMER.equals(action)) {
            String name = intent.getStringExtra(EXTRA_TITLE);
            show(context, 1002, context.getString(R.string.notif_timer_title),
                    name == null ? "" : name);
        }
    }

    private void show(Context context, int id, String title, String text) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL_ID,
                    context.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_HIGH));
        }
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);
        nm.notify(id, b.build());
    }

    // ---------- Scheduling helpers ----------

    private static PendingIntent pending(Context c, String action, int req, String title) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(action);
        if (title != null) i.putExtra(EXTRA_TITLE, title);
        return PendingIntent.getBroadcast(c, req, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void setAlarm(Context c, long whenMs, PendingIntent pi) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi);
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pi);
        }
    }

    /** Schedules (or cancels) the next daily reminder according to the saved settings. */
    public static void scheduleDaily(Context c) {
        PrefsManager prefs = new PrefsManager(c);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = pending(c, ACTION_DAILY, REQ_DAILY, null);
        if (!prefs.isReminderEnabled()) {
            if (am != null) am.cancel(pi);
            return;
        }
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, prefs.getReminderHour());
        cal.set(Calendar.MINUTE, prefs.getReminderMinute());
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1);
        setAlarm(c, cal.getTimeInMillis(), pi);
    }

    /** Schedules the "cooking timer finished" notification. */
    public static void scheduleTimer(Context c, long delayMs, String recipeTitle) {
        setAlarm(c, System.currentTimeMillis() + delayMs, pending(c, ACTION_TIMER, REQ_TIMER, recipeTitle));
    }

    public static void cancelTimer(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pending(c, ACTION_TIMER, REQ_TIMER, null));
    }
}
