package org.sugee.alwayson;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.service.quicksettings.TileService;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Foreground service that owns the floating always-on-top window,
 * the keep-awake locks and the ongoing notification (Android's "system tray").
 */
public class FloatingService extends Service {

    static final String ACTION_START = "org.sugee.alwayson.START";
    static final String ACTION_APPLY = "org.sugee.alwayson.APPLY";
    static final String ACTION_STOP = "org.sugee.alwayson.STOP";
    static final String ACTION_TOGGLE_AWAKE = "org.sugee.alwayson.TOGGLE_AWAKE";
    static final String ACTION_SHOW = "org.sugee.alwayson.SHOW";
    static final String ACTION_HIDE = "org.sugee.alwayson.HIDE";
    static final String ACTION_TOGGLE_VISIBLE = "org.sugee.alwayson.TOGGLE_VISIBLE";

    static final String CHANNEL = "sugee_floating";
    static final int NOTIF_ID = 4401;

    static volatile boolean running = false;

    private Prefs p;
    private WindowManager wm;
    private OverlayView view;
    WindowManager.LayoutParams lp;
    private boolean viewAttached = false;
    private View keeper;
    private boolean keeperAttached = false;
    private PowerManager.WakeLock wakeLock;
    private float density;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        p = new Prefs(this);
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        density = getResources().getDisplayMetrics().density;
        createChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();   // must happen first on every start
        String a = intent != null && intent.getAction() != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(a) || (intent == null && !p.running())) {
            p.put(Prefs.RUNNING, false);
            shutdown();
            return START_NOT_STICKY;
        }

        switch (a) {
            case ACTION_START:
                p.put(Prefs.RUNNING, true);
                break;
            case ACTION_TOGGLE_AWAKE:
                p.put(Prefs.RUNNING, true);
                p.setAwake(!p.awake());
                break;
            case ACTION_SHOW:
                p.put(Prefs.RUNNING, true);
                p.put(Prefs.HIDDEN, false);
                break;
            case ACTION_HIDE:
                p.put(Prefs.HIDDEN, true);
                break;
            case ACTION_TOGGLE_VISIBLE:
                p.put(Prefs.HIDDEN, !p.hidden());
                break;
            default:
                break;   // ACTION_APPLY: just re-read settings
        }
        applyAll();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        removeViews();
        releaseWake();
        running = false;
        requestTileUpdate();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (viewAttached) {
            clampAndUpdate();
            p.setPos(lp.x, lp.y);
        }
    }

    // ------------------------------------------------------------------ state

    void applyAll() {
        boolean canOverlay = Brand.canOverlay(this);
        boolean showWindow = canOverlay && !p.hidden();

        if (showWindow) attachView(); else detachView();
        if (viewAttached) {
            updateSize();
            lp.alpha = p.opacity() / 100f;
            safeUpdate(view, lp);
            view.invalidate();
        }

        // keep-awake: CPU stays on (partial wake lock); screen stays on via a tiny invisible window
        if (p.awake()) acquireWake(); else releaseWake();
        if (p.awake() && p.screen() && canOverlay) attachKeeper(); else detachKeeper();

        updateNotification();
        requestTileUpdate();
    }

    void onHot(String id) {
        switch (id) {
            case "awake":   p.setAwake(!p.awake()); break;
            case "screen":  p.put(Prefs.SCREEN, !p.screen()); break;
            case "lock":    p.put(Prefs.LOCKED, !p.locked()); break;
            case "boot":    p.put(Prefs.BOOT, !p.boot()); break;
            case "compact": p.put(Prefs.COMPACT, true); break;
            case "expand":  p.put(Prefs.COMPACT, false); break;
            case "hide":
                p.put(Prefs.HIDDEN, true);
                if (!p.hintShown()) {
                    p.put(Prefs.HINT, true);
                    Toast.makeText(this, "SuGee Always-On is still running. Tap its notification to bring the window back.",
                            Toast.LENGTH_LONG).show();
                }
                break;
            case "app":
                Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(i); } catch (Exception ignored) { }
                return;
            default: return;
        }
        applyAll();
    }

    // ------------------------------------------------------------------ window

    private int dp(float v) { return Math.round(v * density); }

    private void attachView() {
        if (viewAttached) return;
        if (view == null) view = new OverlayView(this, p);
        lp = new WindowManager.LayoutParams(
                dp(OverlayView.FW), dp(OverlayView.FH),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.alpha = p.opacity() / 100f;
        lp.setTitle("SuGee Always-On");
        updateSize();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        if (p.x() == Integer.MIN_VALUE || p.y() == Integer.MIN_VALUE) {
            lp.x = dm.widthPixels - lp.width - dp(24);
            lp.y = dp(90);
        } else {
            lp.x = p.x();
            lp.y = p.y();
        }
        clamp();
        try {
            wm.addView(view, lp);
            viewAttached = true;
        } catch (Exception e) {
            viewAttached = false;
        }
    }

    private void detachView() {
        if (!viewAttached) return;
        try { wm.removeView(view); } catch (Exception ignored) { }
        viewAttached = false;
    }

    private void attachKeeper() {
        if (keeperAttached) return;
        if (keeper == null) keeper = new View(this);
        WindowManager.LayoutParams k = new WindowManager.LayoutParams(1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT);
        k.gravity = Gravity.TOP | Gravity.START;
        k.x = 0;
        k.y = 0;
        k.alpha = 0.5f;   // empty view: nothing is drawn, but the window counts as visible
        k.setTitle("SuGee Keep-Awake");
        try {
            wm.addView(keeper, k);
            keeperAttached = true;
        } catch (Exception e) {
            keeperAttached = false;
        }
    }

    private void detachKeeper() {
        if (!keeperAttached) return;
        try { wm.removeView(keeper); } catch (Exception ignored) { }
        keeperAttached = false;
    }

    private void removeViews() {
        detachView();
        detachKeeper();
    }

    private void updateSize() {
        if (lp == null) return;
        float s = p.scale();
        if (p.compact()) {
            lp.width = dp(OverlayView.CW * s);
            lp.height = dp(OverlayView.CH * s);
        } else {
            lp.width = dp(OverlayView.FW * s);
            lp.height = dp(OverlayView.FH * s);
        }
        clamp();
    }

    private void clamp() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int minVisible = dp(56);
        lp.x = Math.max(-(lp.width - minVisible), Math.min(dm.widthPixels - minVisible, lp.x));
        lp.y = Math.max(0, Math.min(dm.heightPixels - dp(48), lp.y));
    }

    private void clampAndUpdate() {
        clamp();
        safeUpdate(view, lp);
    }

    private void safeUpdate(View v, WindowManager.LayoutParams params) {
        if (v == null || params == null) return;
        try { wm.updateViewLayout(v, params); } catch (Exception ignored) { }
    }

    // called by OverlayView while the user drags / resizes / slides
    void moveTo(int x, int y) {
        if (!viewAttached) return;
        lp.x = x;
        lp.y = y;
        clampAndUpdate();
    }

    void commitPosition() {
        if (lp != null) p.setPos(lp.x, lp.y);
    }

    void setScaleLive(float s) {
        s = Math.max(0.7f, Math.min(2.0f, s));
        p.put(Prefs.SCALE, s);
        updateSize();
        safeUpdate(view, lp);
    }

    void setOpacityLive(int v) {
        v = Math.max(30, Math.min(100, v));
        if (v == p.opacity()) return;
        p.put(Prefs.OPACITY, v);
        if (lp != null) {
            lp.alpha = v / 100f;
            safeUpdate(view, lp);
        }
        if (view != null) view.invalidate();
    }

    void commitLive() {
        commitPosition();
        updateNotification();
    }

    // ------------------------------------------------------------------ keep-awake

    private void acquireWake() {
        if (wakeLock == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SuGee:AlwaysOn");
            wakeLock.setReferenceCounted(false);
        }
        if (!wakeLock.isHeld()) wakeLock.acquire();
    }

    private void releaseWake() {
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
    }

    // ------------------------------------------------------------------ notification ("tray")

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "SuGee Always-On", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Keeps the floating window and keep-awake running");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private PendingIntent servicePi(String action, int code) {
        Intent i = new Intent(this, FloatingService.class).setAction(action);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification buildNotification() {
        boolean awake = p.awake();
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Icon ic = Icon.createWithResource(this, R.drawable.ic_stat_sugee);
        Notification.Action showHide = new Notification.Action.Builder(ic,
                p.hidden() ? "Show window" : "Hide window", servicePi(ACTION_TOGGLE_VISIBLE, 2)).build();
        Notification.Action awakeAct = new Notification.Action.Builder(ic,
                awake ? "Keep-awake OFF" : "Keep-awake ON", servicePi(ACTION_TOGGLE_AWAKE, 3)).build();
        Notification.Action exit = new Notification.Action.Builder(ic, "Exit", servicePi(ACTION_STOP, 4)).build();

        String text = awake
                ? "Keep-awake ON · your tablet will not sleep"
                : "Keep-awake OFF · tap “Keep-awake ON” to stop sleep";
        if (p.hidden()) text += " · window hidden";

        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_sugee)
                .setContentTitle(awake ? "SuGee Always-On · ACTIVE" : "SuGee Always-On")
                .setContentText(text)
                .setColor(Brand.GOLD)
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(openPi)
                .addAction(showHide)
                .addAction(awakeAct)
                .addAction(exit);
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    private void goForeground() {
        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Exception e) {
            stopSelf();
        }
    }

    private void updateNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        try { nm.notify(NOTIF_ID, buildNotification()); } catch (Exception ignored) { }
    }

    private void shutdown() {
        removeViews();
        releaseWake();
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        running = false;
        requestTileUpdate();
    }

    private void requestTileUpdate() {
        try {
            TileService.requestListeningState(this, new ComponentName(this, AwakeTileService.class));
        } catch (Exception ignored) { }
    }

    static void start(Context c) {
        Brand.send(c, ACTION_START);
    }
}
