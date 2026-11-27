package org.sugee.alwayson;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.provider.Settings;

/** SuGee brand colours and small helpers shared by the app. */
final class Brand {
    static final int NAVY = 0xFF0A1F44;
    static final int NAVY_DEEP = 0xFF071631;
    static final int NAVY_LIGHT = 0xFF14305C;
    static final int GOLD = 0xFFC9A84C;
    static final int GOLD_LIGHT = 0xFFE3C777;
    static final int GOLD_SOFT = 0xFF9C864A;
    static final int MUTED = 0xFFA9B4C8;
    static final int GREEN = 0xFF3DD68C;
    static final int WHITE = Color.WHITE;

    static final String TAGLINE = "DIRECTION → STRUCTURE → PRECISION";

    private Brand() { }

    static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    static boolean canOverlay(Context c) {
        return Settings.canDrawOverlays(c);
    }

    /** Sends a command to the floating service (starting it if needed). */
    static boolean send(Context c, String action) {
        Intent i = new Intent(c, FloatingService.class).setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
