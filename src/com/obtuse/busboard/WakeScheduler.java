package com.obtuse.busboard;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

public final class WakeScheduler {
    public static int TARGET_HOUR = 8;
    public static int TARGET_MINUTE = 50;
    public static int SHUTDOWN_HOUR = 9;
    public static int SHUTDOWN_MINUTE = 20;
    // Index 0=Sun, 1=Mon, ..., 6=Sat (Calendar.SUNDAY=1 .. SATURDAY=7)
    public static final boolean[] ACTIVE_DAYS = {false, true, true, true, true, true, false};
    public static boolean SKIP_HOLIDAYS = true;
    private static final int REQUEST_CODE = 850;
    private static final int SHUTDOWN_REQUEST_CODE = 920;

    private WakeScheduler() {}

    public static void scheduleNextWeekdayWakeup(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Calendar next = computeNextWeekdayAlarm(Calendar.getInstance());
        Intent intent = new Intent(context, WakeUpReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            AlarmManager.AlarmClockInfo info = new AlarmManager.AlarmClockInfo(next.getTimeInMillis(), pi);
            am.setAlarmClock(info, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pi);
        }

        scheduleNextWeekdayCooldown(context, am);
    }

    public static void scheduleNextWeekdayCooldown(Context context, AlarmManager am) {
        Calendar next = computeNextWeekdayTime(Calendar.getInstance(), SHUTDOWN_HOUR, SHUTDOWN_MINUTE);
        Intent intent = new Intent(context, CooldownShutdownReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getBroadcast(context, SHUTDOWN_REQUEST_CODE, intent, flags);
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pi);
    }

    public static Calendar computeNextWeekdayAlarm(Calendar now) {
        return computeNextWeekdayTime(now, TARGET_HOUR, TARGET_MINUTE);
    }

    public static Calendar computeNextWeekdayTime(Calendar now, int hour, int minute) {
        Calendar target = (Calendar) now.clone();
        target.set(Calendar.HOUR_OF_DAY, hour);
        target.set(Calendar.MINUTE, minute);
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);

        if (!target.after(now)) {
            target.add(Calendar.DAY_OF_YEAR, 1);
        }
        for (int guard = 0; guard < 7; guard++) {
            int dowIdx = target.get(Calendar.DAY_OF_WEEK) - 1;
            if (ACTIVE_DAYS[dowIdx]) break;
            target.add(Calendar.DAY_OF_YEAR, 1);
        }
        return target;
    }
}
