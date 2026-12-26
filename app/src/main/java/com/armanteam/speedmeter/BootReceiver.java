package com.armanteam.speedmeter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the speed notification after reboot, only if Boss enabled it. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        boolean enabled = context.getSharedPreferences(Stats.PREFS, Context.MODE_PRIVATE)
                .getBoolean(Stats.KEY_BOOT, true);
        if (enabled) {
            context.startForegroundService(new Intent(context, SpeedService.class));
        }
    }
}
