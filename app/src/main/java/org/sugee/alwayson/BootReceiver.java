package org.sugee.alwayson;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts SuGee Always-On automatically after the tablet restarts (or the app is updated). */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Prefs p = new Prefs(context);
        String a = intent != null ? intent.getAction() : null;
        boolean updated = Intent.ACTION_MY_PACKAGE_REPLACED.equals(a);
        if (updated && !p.running()) return;
        if (!updated && !p.boot()) return;
        if (!Brand.canOverlay(context)) return;
        p.put(Prefs.RUNNING, true);
        Brand.send(context, FloatingService.ACTION_START);
    }
}
