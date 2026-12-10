package com.obtuse.busboard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class CooldownShutdownReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        // Trigger TvQuickSettings 3-minute optical cool-down fan -> Sleep via root shell,
        // with a 3-minute fallback to KEYCODE_SLEEP if TvQuickSettings is not installed.
        new Thread(() -> {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{
                        "su", "-c",
                        "am broadcast -n com.obtuse.tvquicksettings/.receiver.CooldownReceiver || (sleep 180 && input keyevent 223)"
                });
                p.waitFor();
            } catch (Exception ignored) {
            }
        }).start();

        WakeScheduler.scheduleNextWeekdayWakeup(context);
    }
}
