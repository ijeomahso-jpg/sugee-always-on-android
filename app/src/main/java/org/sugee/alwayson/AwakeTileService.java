package org.sugee.alwayson;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: one-tap keep-awake on/off from the notification shade. */
public class AwakeTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        refresh();
    }

    @Override
    public void onClick() {
        super.onClick();
        Prefs p = new Prefs(this);
        if (!Brand.canOverlay(this)) {
            openApp();
            return;
        }
        boolean ok;
        if (FloatingService.running) {
            ok = Brand.send(this, FloatingService.ACTION_TOGGLE_AWAKE);
        } else {
            p.setAwake(true);
            p.put(Prefs.RUNNING, true);
            ok = Brand.send(this, FloatingService.ACTION_START);
        }
        if (!ok) openApp();
        refresh();
    }

    private void refresh() {
        Tile t = getQsTile();
        if (t == null) return;
        Prefs p = new Prefs(this);
        boolean on = p.awake() && FloatingService.running;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("SuGee Awake");
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(on ? "On" : "Off");
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_stat_sugee));
        t.updateTile();
    }

    @SuppressWarnings("deprecation")
    private void openApp() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pi = PendingIntent.getActivity(this, 9, i,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                startActivityAndCollapse(pi);
            } else {
                startActivityAndCollapse(i);
            }
        } catch (Exception ignored) { }
    }
}
