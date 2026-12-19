package dev.jewzaam.agenthub;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the connection after a reboot, once the board URL is set. */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()) && Config.url(context) != null) {
            context.startForegroundService(new Intent(context, ConnectionService.class));
        }
    }
}
