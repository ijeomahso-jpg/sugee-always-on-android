package org.sugee.alwayson;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

/** Tablet control centre for SuGee Always-On. */
public class MainActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {

    private Prefs p;
    private float density;
    private boolean binding = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Button launchBtn, showBtn, awakeBtn;
    private TextView statusTv, awakeSub, opacityVal, sizeVal;
    private Switch swScreen, swBoot, swLock, swCompact;
    private SeekBar sbOpacity, sbSize;
    private TextView permOverlayTv, permNotifTv, permBatteryTv;
    private Button permOverlayBtn, permNotifBtn, permBatteryBtn;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (p != null && p.awake() && awakeSub != null) awakeSub.setText("Tablet will not sleep · on for " + p.elapsed());
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = new Prefs(this);
        density = getResources().getDisplayMetrics().density;
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        p.sp.registerOnSharedPreferenceChangeListener(this);
        refresh();
        handler.post(ticker);
        if (Build.VERSION.SDK_INT >= 33 && !p.notifAsked()
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            p.put(Prefs.NOTIF_ASKED, true);
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
    }

    @Override
    protected void onPause() {
        p.sp.unregisterOnSharedPreferenceChangeListener(this);
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
        handler.post(this::refresh);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refresh();
    }

    // ------------------------------------------------------------------ actions

    private void launchOrStop() {
        if (FloatingService.running && p.running()) {
            p.put(Prefs.RUNNING, false);
            Brand.send(this, FloatingService.ACTION_STOP);
        } else {
            if (!Brand.canOverlay(this)) {
                askOverlay();
                return;
            }
            p.put(Prefs.RUNNING, true);
            p.put(Prefs.HIDDEN, false);
            Brand.send(this, FloatingService.ACTION_START);
        }
        handler.postDelayed(this::refresh, 300);
    }

    private void toggleAwake() {
        if (!Brand.canOverlay(this)) {
            askOverlay();
            return;
        }
        if (FloatingService.running) {
            Brand.send(this, FloatingService.ACTION_TOGGLE_AWAKE);
        } else {
            p.setAwake(true);
            p.put(Prefs.RUNNING, true);
            Brand.send(this, FloatingService.ACTION_START);
        }
        handler.postDelayed(this::refresh, 300);
    }

    private void showHide() {
        if (!Brand.canOverlay(this)) {
            askOverlay();
            return;
        }
        if (!FloatingService.running) {
            p.put(Prefs.HIDDEN, false);
            p.put(Prefs.RUNNING, true);
            Brand.send(this, FloatingService.ACTION_START);
        } else {
            Brand.send(this, p.hidden() ? FloatingService.ACTION_SHOW : FloatingService.ACTION_HIDE);
        }
        handler.postDelayed(this::refresh, 300);
    }

    private void apply() {
        if (FloatingService.running) Brand.send(this, FloatingService.ACTION_APPLY);
    }

    private void askOverlay() {
        Toast.makeText(this, "Allow “SuGee Always-On” to display over other apps, then come back.", Toast.LENGTH_LONG).show();
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        }
    }

    private void askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
            return;
        }
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        try { startActivity(i); } catch (Exception ignored) { }
    }

    private void askBattery() {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); } catch (Exception ignored) { }
        }
    }

    private boolean notifGranted() {
        if (Build.VERSION.SDK_INT < 33) return true;
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean batteryUnrestricted() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    // ------------------------------------------------------------------ refresh

    private void refresh() {
        if (launchBtn == null) return;
        binding = true;
        boolean active = FloatingService.running && p.running();
        boolean awake = p.awake() && active;

        launchBtn.setText(active ? "STOP FLOATING WINDOW" : "LAUNCH FLOATING WINDOW");
        styleButton(launchBtn, !active);
        showBtn.setText(p.hidden() || !active ? "SHOW WINDOW" : "HIDE WINDOW");
        statusTv.setText(active
                ? (p.hidden() ? "Running in the background · window hidden in notifications" : "Running · floating on top of your apps")
                : "Not running · tap Launch to open the floating window");
        statusTv.setTextColor(active ? Brand.GREEN : Brand.MUTED);

        awakeBtn.setText(awake ? "KEEP-AWAKE ACTIVE  ·  TAP TO TURN OFF" : "ACTIVATE KEEP-AWAKE");
        styleButton(awakeBtn, awake);
        awakeSub.setText(awake ? "Tablet will not sleep · on for " + p.elapsed() : "One tap stops your tablet from sleeping");

        swScreen.setChecked(p.screen());
        swBoot.setChecked(p.boot());
        swLock.setChecked(p.locked());
        swCompact.setChecked(p.compact());
        sbOpacity.setProgress(p.opacity() - 30);
        opacityVal.setText(p.opacity() + "% opaque");
        int sizePct = Math.round(p.scale() * 100);
        sbSize.setProgress(sizePct - 70);
        sizeVal.setText(sizePct + "%");

        setPerm(permOverlayTv, permOverlayBtn, Brand.canOverlay(this));
        setPerm(permNotifTv, permNotifBtn, notifGranted());
        setPerm(permBatteryTv, permBatteryBtn, batteryUnrestricted());
        binding = false;
    }

    private void setPerm(TextView tv, Button b, boolean ok) {
        tv.setText(ok ? "✓  Allowed" : "Needed");
        tv.setTextColor(ok ? Brand.GREEN : Brand.GOLD);
        b.setVisibility(ok ? View.GONE : View.VISIBLE);
    }

    // ------------------------------------------------------------------ UI building

    private int dp(float v) { return Math.round(v * density); }

    private View buildUi() {
        boolean wide = getResources().getConfiguration().screenWidthDp >= 720;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Brand.NAVY);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int side = wide ? dp(40) : dp(20);
        root.setPadding(side, dp(28), side, dp(28));
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.sugee_logo);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(16));
            }
        });
        logo.setClipToOutline(true);
        header.addView(logo, new LinearLayout.LayoutParams(dp(wide ? 76 : 60), dp(wide ? 76 : 60)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(18), 0, 0, 0);
        titles.addView(label("SuGee Always-On", wide ? 30 : 24, Color.WHITE, true));
        titles.addView(label(Brand.TAGLINE, 13, Brand.GOLD, true));
        header.addView(titles);
        root.addView(header);

        // columns
        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colsLp.topMargin = dp(24);
        root.addView(cols, colsLp);

        LinearLayout left = column();
        LinearLayout right = column();
        LinearLayout.LayoutParams leftLp = wide
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        LinearLayout.LayoutParams rightLp = wide
                ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (wide) leftLp.rightMargin = dp(24);
        cols.addView(left, leftLp);
        cols.addView(right, rightLp);

        // --- hero card: clock + launch
        LinearLayout hero = card();
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm:ss");
        clock.setFormat12Hour("h:mm:ss a");
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, wide ? 64 : 52);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setGravity(Gravity.CENTER);
        hero.addView(clock, matchWrap());
        TextClock date = new TextClock(this);
        date.setFormat24Hour("EEEE, d MMMM yyyy");
        date.setFormat12Hour("EEEE, d MMMM yyyy");
        date.setTextColor(Brand.MUTED);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        date.setGravity(Gravity.CENTER);
        hero.addView(date, matchWrap());

        launchBtn = bigButton("LAUNCH FLOATING WINDOW");
        launchBtn.setOnClickListener(v -> launchOrStop());
        hero.addView(launchBtn, buttonLp(24));
        showBtn = bigButton("SHOW WINDOW");
        styleButton(showBtn, false);
        showBtn.setOnClickListener(v -> showHide());
        hero.addView(showBtn, buttonLp(12));
        statusTv = label("", 13, Brand.MUTED, false);
        statusTv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = matchWrap();
        stLp.topMargin = dp(14);
        hero.addView(statusTv, stLp);
        left.addView(hero, cardLp());

        // --- keep-awake card
        LinearLayout awakeCard = card();
        awakeCard.addView(sectionTitle("KEEP-AWAKE"));
        awakeBtn = bigButton("ACTIVATE KEEP-AWAKE");
        awakeBtn.setOnClickListener(v -> toggleAwake());
        awakeCard.addView(awakeBtn, buttonLp(12));
        awakeSub = label("", 13, Brand.MUTED, false);
        awakeSub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams asLp = matchWrap();
        asLp.topMargin = dp(10);
        awakeCard.addView(awakeSub, asLp);
        swScreen = switchRow(awakeCard, "Keep screen on", "Screen stays lit while keep-awake is on");
        swScreen.setOnCheckedChangeListener((b, on) -> { if (!binding) { p.put(Prefs.SCREEN, on); apply(); } });
        left.addView(awakeCard, cardLp());

        // --- window settings card
        LinearLayout win = card();
        win.addView(sectionTitle("FLOATING WINDOW"));
        swCompact = switchRow(win, "Compact bar", "Slim bar with clock and ON/OFF only");
        swCompact.setOnCheckedChangeListener((b, on) -> { if (!binding) { p.put(Prefs.COMPACT, on); apply(); } });
        swLock = switchRow(win, "Lock position", "Stops the window moving by accident");
        swLock.setOnCheckedChangeListener((b, on) -> { if (!binding) { p.put(Prefs.LOCKED, on); apply(); } });
        swBoot = switchRow(win, "Start when the tablet turns on", "Opens automatically after a restart");
        swBoot.setOnCheckedChangeListener((b, on) -> { if (!binding) p.put(Prefs.BOOT, on); });

        opacityVal = label("", 14, Brand.GOLD, true);
        sbOpacity = sliderRow(win, "Transparency", opacityVal, 70);
        sbOpacity.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (binding || !user) return;
                p.put(Prefs.OPACITY, v + 30);
                opacityVal.setText((v + 30) + "% opaque");
                apply();
            }
        });
        sizeVal = label("", 14, Brand.GOLD, true);
        sbSize = sliderRow(win, "Window size", sizeVal, 130);
        sbSize.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (binding || !user) return;
                p.put(Prefs.SCALE, (v + 70) / 100f);
                sizeVal.setText((v + 70) + "%");
                apply();
            }
        });
        Button reset = bigButton("RESET WINDOW POSITION");
        styleButton(reset, false);
        reset.setOnClickListener(v -> {
            p.clearPos();
            if (FloatingService.running) {
                Brand.send(this, FloatingService.ACTION_HIDE);
                handler.postDelayed(() -> Brand.send(this, FloatingService.ACTION_SHOW), 250);
            }
        });
        win.addView(reset, buttonLp(18));
        right.addView(win, cardLp());

        // --- permissions card
        LinearLayout perms = card();
        perms.addView(sectionTitle("PERMISSIONS"));
        permOverlayBtn = smallButton("ALLOW");
        permOverlayTv = permRow(perms, "Display over other apps", "Required for the floating window", permOverlayBtn);
        permOverlayBtn.setOnClickListener(v -> askOverlay());
        permNotifBtn = smallButton("ALLOW");
        permNotifTv = permRow(perms, "Notifications", "Shows the Show / Keep-awake / Exit controls", permNotifBtn);
        permNotifBtn.setOnClickListener(v -> askNotifications());
        permBatteryBtn = smallButton("ALLOW");
        permBatteryTv = permRow(perms, "Unrestricted battery", "Stops Android from closing the app", permBatteryBtn);
        permBatteryBtn.setOnClickListener(v -> askBattery());
        right.addView(perms, cardLp());

        // --- tips card
        LinearLayout tips = card();
        tips.addView(sectionTitle("QUICK TIPS"));
        tips.addView(tip("Drag the window anywhere. Drag the gold dots in its bottom-right corner to resize it."));
        tips.addView(tip("The – button hides it into your notifications. Tap the notification to bring it back."));
        tips.addView(tip("Add the “SuGee Awake” tile: swipe down twice, tap the pencil (Edit), drag the tile in. It turns keep-awake on or off with one tap."));
        tips.addView(tip("On Tecno, Infinix, itel, Xiaomi, Oppo or Vivo tablets, also allow “Auto-start” for SuGee Always-On in the phone manager / security app."));
        right.addView(tips, cardLp());

        TextView foot = label("SuGee Always-On  ·  v1.0", 12, Brand.GOLD_SOFT, false);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footLp = matchWrap();
        footLp.topMargin = dp(18);
        root.addView(foot, footLp);
        return scroll;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Brand.NAVY_LIGHT, Brand.NAVY_DEEP});
        g.setCornerRadius(dp(20));
        g.setStroke(dp(1), Brand.alpha(Brand.GOLD, 110));
        l.setBackground(g);
        l.setPadding(dp(22), dp(22), dp(22), dp(22));
        return l;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(20);
        return lp;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams buttonLp(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60));
        lp.topMargin = dp(topDp);
        return lp;
    }

    private TextView label(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }

    private TextView sectionTitle(String s) {
        TextView t = label(s, 13, Brand.GOLD, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(0, 0, 0, dp(4));
        return t;
    }

    private TextView tip(String s) {
        TextView t = label("•  " + s, 14, Brand.MUTED, false);
        t.setPadding(0, dp(8), 0, 0);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private Button bigButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setLetterSpacing(0.04f);
        b.setStateListAnimator(null);
        styleButton(b, true);
        return b;
    }

    private Button smallButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setStateListAnimator(null);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setPadding(dp(16), dp(6), dp(16), dp(6));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Brand.GOLD);
        g.setCornerRadius(dp(10));
        b.setBackground(g);
        b.setTextColor(Brand.NAVY);
        return b;
    }

    /** filled = gold button with navy text; otherwise gold outline with white text. */
    private void styleButton(Button b, boolean filled) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        if (filled) {
            g.setColors(new int[]{Brand.GOLD_LIGHT, Brand.GOLD});
            g.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            b.setTextColor(Brand.NAVY);
        } else {
            g.setColor(0x14FFFFFF);
            g.setStroke(dp(2), Brand.GOLD);
            b.setTextColor(Color.WHITE);
        }
        b.setBackground(g);
    }

    private Switch switchRow(LinearLayout parent, String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, 0);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(label(title, 16, Color.WHITE, false));
        texts.addView(label(sub, 12, Brand.MUTED, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{Brand.GOLD, 0xFFDDE3EE}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{Brand.alpha(Brand.GOLD, 130), 0x66FFFFFF}));
        sw.setScaleX(1.2f);
        sw.setScaleY(1.2f);
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());
        parent.addView(row, matchWrap());
        return sw;
    }

    private SeekBar sliderRow(LinearLayout parent, String title, TextView value, int max) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setPadding(0, dp(18), 0, 0);
        head.addView(label(title, 16, Color.WHITE, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(value);
        parent.addView(head, matchWrap());
        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgressTintList(ColorStateList.valueOf(Brand.GOLD));
        sb.setThumbTintList(ColorStateList.valueOf(Brand.GOLD));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(0x66FFFFFF));
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(6);
        parent.addView(sb, lp);
        return sb;
    }

    private TextView permRow(LinearLayout parent, String title, String sub, Button btn) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(14), 0, 0);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(label(title, 16, Color.WHITE, false));
        texts.addView(label(sub, 12, Brand.MUTED, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView status = label("", 13, Brand.GOLD, true);
        status.setPadding(dp(10), 0, dp(10), 0);
        row.addView(status);
        row.addView(btn);
        parent.addView(row, matchWrap());
        return status;
    }

    private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar seekBar) { }
        @Override public void onStopTrackingTouch(SeekBar seekBar) { }
    }
}
