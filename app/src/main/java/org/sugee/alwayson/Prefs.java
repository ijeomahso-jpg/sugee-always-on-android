package org.sugee.alwayson;

import android.content.Context;
import android.content.SharedPreferences;

/** All persistent settings for SuGee Always-On. */
final class Prefs {
    static final String FILE = "sugee_always_on";

    static final String RUNNING = "running";          // floating window service switched on
    static final String AWAKE = "awake";              // keep-awake active
    static final String SCREEN = "screen";            // keep the screen on while keep-awake is active
    static final String BOOT = "boot";                // start on boot
    static final String COMPACT = "compact";          // compact bar mode
    static final String HIDDEN = "hidden";            // window hidden to notification
    static final String LOCKED = "locked";            // window position locked
    static final String OPACITY = "opacity";          // 30..100
    static final String SCALE = "scale";              // 0.7..2.0
    static final String X = "x", Y = "y";
    static final String AWAKE_SINCE = "awake_since";
    static final String HINT = "hint_shown";
    static final String NOTIF_ASKED = "notif_asked";

    final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    boolean running()  { return sp.getBoolean(RUNNING, false); }
    boolean awake()    { return sp.getBoolean(AWAKE, false); }
    boolean screen()   { return sp.getBoolean(SCREEN, true); }
    boolean boot()     { return sp.getBoolean(BOOT, true); }
    boolean compact()  { return sp.getBoolean(COMPACT, false); }
    boolean hidden()   { return sp.getBoolean(HIDDEN, false); }
    boolean locked()   { return sp.getBoolean(LOCKED, false); }
    boolean hintShown(){ return sp.getBoolean(HINT, false); }
    boolean notifAsked(){ return sp.getBoolean(NOTIF_ASKED, false); }
    int opacity()      { return Math.max(30, Math.min(100, sp.getInt(OPACITY, 95))); }
    float scale()      { return Math.max(0.7f, Math.min(2.0f, sp.getFloat(SCALE, 1.0f))); }
    int x()            { return sp.getInt(X, Integer.MIN_VALUE); }
    int y()            { return sp.getInt(Y, Integer.MIN_VALUE); }
    long awakeSince()  { return sp.getLong(AWAKE_SINCE, System.currentTimeMillis()); }

    void put(String key, boolean v) { sp.edit().putBoolean(key, v).apply(); }
    void put(String key, int v)     { sp.edit().putInt(key, v).apply(); }
    void put(String key, float v)   { sp.edit().putFloat(key, v).apply(); }

    void setAwake(boolean on) {
        SharedPreferences.Editor e = sp.edit().putBoolean(AWAKE, on);
        if (on) e.putLong(AWAKE_SINCE, System.currentTimeMillis());
        e.apply();
    }

    void setPos(int x, int y) { sp.edit().putInt(X, x).putInt(Y, y).apply(); }
    void clearPos() { sp.edit().remove(X).remove(Y).apply(); }

    String elapsed() {
        long s = Math.max(0, (System.currentTimeMillis() - awakeSince()) / 1000);
        return String.format(java.util.Locale.US, "%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }
}
