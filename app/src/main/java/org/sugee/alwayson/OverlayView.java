package org.sugee.alwayson;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The floating SuGee window. Everything is drawn on a fixed design grid
 * (300 x 440 full panel, 330 x 56 compact bar) and scaled to the window size,
 * so resizing scales the whole panel cleanly on any tablet.
 */
@SuppressLint("ViewConstructor")
final class OverlayView extends View {

    static final float FW = 300, FH = 440;   // full panel design size (dp at 100%)
    static final float CW = 330, CH = 56;    // compact bar design size

    private static final int M_NONE = 0, M_TAP = 1, M_DRAG = 2, M_RESIZE = 3, M_SLIDER = 4;

    private final FloatingService svc;
    private final Prefs p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, RectF> hots = new HashMap<>();
    private final Bitmap logo;
    private final Typeface tfLight, tfMedium, tfRegular, tfBold;
    private final float slop;

    private float u = 1f;            // pixels per design unit
    private String pressed = null;
    private int mode = M_NONE;
    private float downRawX, downRawY, startScale, startW;
    private int startX, startY;
    private boolean moved = false;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            invalidate();
            postDelayed(this, 1000 - (System.currentTimeMillis() % 1000) + 5);
        }
    };

    OverlayView(FloatingService svc, Prefs p) {
        super(svc);
        this.svc = svc;
        this.p = p;
        logo = BitmapFactory.decodeResource(svc.getResources(), R.drawable.sugee_logo);
        tfLight = Typeface.create("sans-serif-light", Typeface.NORMAL);
        tfMedium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        tfRegular = Typeface.create("sans-serif", Typeface.NORMAL);
        tfBold = Typeface.create("sans-serif", Typeface.BOLD);
        slop = ViewConfiguration.get(svc).getScaledTouchSlop();
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(ticker);
        post(ticker);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        if (w <= 0 || getHeight() <= 0) return;
        boolean compact = p.compact();
        u = w / (compact ? CW : FW);
        hots.clear();
        c.save();
        c.scale(u, u);
        if (compact) drawCompact(c); else drawFull(c);
        c.restore();
    }

    private String timeNow(boolean compact) {
        boolean h24 = android.text.format.DateFormat.is24HourFormat(getContext());
        String f = h24 ? "HH:mm:ss" : (compact ? "h:mm:ss" : "h:mm:ss a");
        return new SimpleDateFormat(f, Locale.getDefault()).format(new Date());
    }

    private void drawFull(Canvas c) {
        boolean on = p.awake();
        RectF all = new RectF(0.5f, 0.5f, FW - 0.5f, FH - 0.5f);

        // background
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, FH, Brand.NAVY, Brand.NAVY_DEEP, Shader.TileMode.CLAMP));
        c.drawRoundRect(all, 18, 18, paint);
        paint.setShader(null);

        // header
        c.save();
        Path clip = new Path();
        clip.addRoundRect(all, 18, 18, Path.Direction.CW);
        c.clipPath(clip);
        paint.setColor(Brand.NAVY_DEEP);
        c.drawRect(0, 0, FW, 52, paint);
        c.restore();
        paint.setColor(Brand.alpha(Brand.GOLD, 90));
        c.drawRect(0, 52, FW, 53, paint);

        drawLogo(c, new RectF(12, 10, 44, 42), 8);
        drawText(c, "SuGee", 54, 27, 16, Color.WHITE, tfBold, Paint.Align.LEFT);
        drawText(c, "ALWAYS-ON", 54, 43, 12, Brand.GOLD, tfMedium, Paint.Align.LEFT);

        headButton(c, "app", new RectF(186, 10, 218, 42), 'm');
        headButton(c, "compact", new RectF(222, 10, 254, 42), '^');
        headButton(c, "hide", new RectF(258, 10, 290, 42), '-');

        // clock
        drawText(c, timeNow(false), FW / 2, 104, 44, Color.WHITE, tfLight, Paint.Align.CENTER);
        String date = new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(new Date());
        drawText(c, date, FW / 2, 128, 13, Brand.MUTED, tfRegular, Paint.Align.CENTER);

        // one-tap activation
        RectF ab = new RectF(16, 144, FW - 16, 210);
        hots.put("awake", ab);
        boolean pr = "awake".equals(pressed);
        if (on) {
            paint.setShader(new LinearGradient(0, ab.top, 0, ab.bottom, Brand.GOLD_LIGHT, Brand.GOLD, Shader.TileMode.CLAMP));
            c.drawRoundRect(ab, 13, 13, paint);
            paint.setShader(null);
            if (pr) { paint.setColor(0x33FFFFFF); c.drawRoundRect(ab, 13, 13, paint); }
        } else {
            paint.setColor(pr ? Brand.alpha(Brand.GOLD, 60) : 0x14FFFFFF);
            c.drawRoundRect(ab, 13, 13, paint);
            strokeRound(c, ab, 13, Brand.GOLD, 1.6f);
        }
        drawPower(c, new RectF(32, 162, 62, 192), on ? Brand.NAVY : Brand.GOLD);
        drawText(c, on ? "KEEP-AWAKE ACTIVE" : "ACTIVATE KEEP-AWAKE", 76, 172, 15, on ? Brand.NAVY : Color.WHITE, tfBold, Paint.Align.LEFT);
        drawText(c, on ? "Tablet will not sleep · " + p.elapsed() : "Tap to stop the tablet sleeping",
                76, 195, 12, on ? Brand.NAVY_LIGHT : Brand.MUTED, tfRegular, Paint.Align.LEFT);

        // toggles
        float y = 220;
        y = toggleRow(c, "screen", "Keep screen on", p.screen(), y);
        y = toggleRow(c, "lock", "Lock position", p.locked(), y);
        y = toggleRow(c, "boot", "Start on boot", p.boot(), y);

        // transparency
        y += 6;
        drawText(c, "Transparency", 22, y + 16, 13, Color.WHITE, tfRegular, Paint.Align.LEFT);
        drawText(c, p.opacity() + "% opaque", FW - 22, y + 16, 12, Brand.GOLD, tfMedium, Paint.Align.RIGHT);
        y += 26;
        RectF sl = new RectF(16, y, FW - 16, y + 26);
        hots.put("slider", sl);
        float x0 = sl.left + 9, x1 = sl.right - 9, cy = sl.centerY();
        float kx = x0 + (x1 - x0) * ((p.opacity() - 30) / 70f);
        paint.setColor(0x46FFFFFF);
        c.drawRoundRect(new RectF(x0, cy - 2, x1, cy + 2), 2, 2, paint);
        paint.setColor(Brand.GOLD);
        c.drawRoundRect(new RectF(x0, cy - 2, kx, cy + 2), 2, 2, paint);
        float kr = mode == M_SLIDER ? 10 : 8;
        paint.setColor(Color.WHITE);
        c.drawCircle(kx, cy, kr, paint);
        strokeCircle(c, kx, cy, kr, Brand.GOLD, 2f);

        // footer
        paint.setColor(Brand.alpha(Brand.GOLD, 60));
        c.drawRect(16, FH - 36, FW - 16, FH - 35, paint);
        drawText(c, Brand.TAGLINE, FW / 2, FH - 14, 12, Brand.GOLD_SOFT, tfMedium, Paint.Align.CENTER);

        // resize grip (bottom-right)
        RectF grip = new RectF(FW - 34, FH - 34, FW, FH);
        hots.put("grip", grip);
        paint.setColor(Brand.alpha(Brand.GOLD, "grip".equals(pressed) ? 255 : 150));
        for (int i = 0; i < 3; i++)
            for (int j = 0; j <= i; j++)
                c.drawCircle(FW - 8 - j * 5, FH - 8 - (i - j) * 5, 1.4f, paint);

        strokeRound(c, all, 18, Brand.alpha(Brand.GOLD, 160), 1.2f);
    }

    private void drawCompact(Canvas c) {
        boolean on = p.awake();
        RectF all = new RectF(0.5f, 0.5f, CW - 0.5f, CH - 0.5f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Brand.NAVY_DEEP);
        c.drawRoundRect(all, 14, 14, paint);

        drawLogo(c, new RectF(10, 12, 42, 44), 8);
        drawText(c, timeNow(true), 52, 35, 18, Color.WHITE, tfBold, Paint.Align.LEFT);

        RectF pill = new RectF(140, 14, 208, 42);
        hots.put("awake", pill);
        boolean pr = "awake".equals(pressed);
        if (on) {
            paint.setColor(pr ? Brand.GOLD_LIGHT : Brand.GOLD);
            c.drawRoundRect(pill, 14, 14, paint);
        } else {
            paint.setColor(pr ? Brand.alpha(Brand.GOLD, 60) : 0x14FFFFFF);
            c.drawRoundRect(pill, 14, 14, paint);
            strokeRound(c, pill, 14, Brand.GOLD, 1.5f);
        }
        paint.setColor(on ? Brand.GREEN : Brand.MUTED);
        c.drawCircle(pill.left + 15, pill.centerY(), 4.5f, paint);
        drawText(c, on ? "ON" : "OFF", pill.left + 42, 33, 13, on ? Brand.NAVY : Color.WHITE, tfBold, Paint.Align.CENTER);

        headButton(c, "app", new RectF(216, 12, 246, 44), 'm');
        headButton(c, "expand", new RectF(252, 12, 282, 44), 'v');
        headButton(c, "hide", new RectF(290, 12, 320, 44), '-');

        strokeRound(c, all, 14, Brand.alpha(Brand.GOLD, 160), 1.2f);
    }

    private float toggleRow(Canvas c, String id, String label, boolean val, float y) {
        RectF row = new RectF(16, y, FW - 16, y + 36);
        hots.put(id, row);
        if (id.equals(pressed)) {
            paint.setColor(0x16FFFFFF);
            c.drawRoundRect(row, 9, 9, paint);
        }
        drawText(c, label, 22, y + 23, 14, Color.WHITE, tfRegular, Paint.Align.LEFT);
        RectF tr = new RectF(row.right - 48, y + 7, row.right - 6, y + 29);
        paint.setColor(val ? Brand.GOLD : 0x46FFFFFF);
        c.drawRoundRect(tr, 11, 11, paint);
        float d = 16;
        float kx = val ? tr.right - d / 2 - 3 : tr.left + d / 2 + 3;
        paint.setColor(val ? Brand.NAVY : Color.WHITE);
        c.drawCircle(kx, tr.centerY(), d / 2, paint);
        return y + 36;
    }

    private void headButton(Canvas c, String id, RectF r, char kind) {
        hots.put(id, r);
        boolean pr = id.equals(pressed);
        if (pr) {
            paint.setColor(0x30FFFFFF);
            c.drawRoundRect(r, 7, 7, paint);
        }
        int col = pr ? Color.WHITE : Brand.MUTED;
        float cx = r.centerX(), cy = r.centerY(), k = 6;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(col);
        Path path = new Path();
        switch (kind) {
            case '-':
                c.drawLine(cx - k, cy + 3, cx + k, cy + 3, paint);
                break;
            case '^':
                path.moveTo(cx - k, cy + 3); path.lineTo(cx, cy - 3); path.lineTo(cx + k, cy + 3);
                c.drawPath(path, paint);
                break;
            case 'v':
                path.moveTo(cx - k, cy - 3); path.lineTo(cx, cy + 3); path.lineTo(cx + k, cy - 3);
                c.drawPath(path, paint);
                break;
            case 'm':   // settings: three horizontal sliders
                for (int i = -1; i <= 1; i++) c.drawLine(cx - k, cy + i * 5, cx + k, cy + i * 5, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Brand.GOLD);
                c.drawCircle(cx - 2, cy - 5, 2.2f, paint);
                c.drawCircle(cx + 3, cy, 2.2f, paint);
                c.drawCircle(cx - 3, cy + 5, 2.2f, paint);
                break;
            default:
                break;
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawPower(Canvas c, RectF r, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);
        RectF a = new RectF(r.left + 3, r.top + 4, r.right - 3, r.bottom + 2);
        c.drawArc(a, -55, 290, false, paint);
        c.drawLine(r.centerX(), r.top + 1, r.centerX(), r.centerY(), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawLogo(Canvas c, RectF r, float radius) {
        c.save();
        Path clip = new Path();
        clip.addRoundRect(r, radius, radius, Path.Direction.CW);
        c.clipPath(clip);
        if (logo != null) {
            c.drawBitmap(logo, null, r, paint);
        } else {
            paint.setColor(Brand.NAVY);
            c.drawRect(r, paint);
            drawText(c, "S", r.centerX(), r.centerY() + 7, 20, Brand.GOLD, tfBold, Paint.Align.CENTER);
        }
        c.restore();
    }

    private void strokeRound(Canvas c, RectF r, float rad, int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        c.drawRoundRect(r, rad, rad, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void strokeCircle(Canvas c, float x, float y, float r, int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        c.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawText(Canvas c, String s, float x, float baseline, float size, int color, Typeface tf, Paint.Align align) {
        text.setTextSize(size);
        text.setColor(color);
        text.setTypeface(tf);
        text.setTextAlign(align);
        c.drawText(s, x, baseline, text);
    }

    // ------------------------------------------------------------------ touch

    private String hit(float x, float y) {
        for (Map.Entry<String, RectF> e : hots.entrySet())
            if (e.getValue().contains(x, y)) return e.getKey();
        return null;
    }

    private void setSlider(float x) {
        RectF sl = hots.get("slider");
        if (sl == null) return;
        float x0 = sl.left + 9, x1 = sl.right - 9;
        float frac = Math.max(0f, Math.min(1f, (x - x0) / (x1 - x0)));
        svc.setOpacityLive(Math.round(30 + frac * 70));
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX() / u, y = e.getY() / u;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downRawX = e.getRawX();
                downRawY = e.getRawY();
                moved = false;
                pressed = hit(x, y);
                if ("grip".equals(pressed)) {
                    mode = M_RESIZE;
                    startScale = p.scale();
                    startW = getWidth();
                } else if ("slider".equals(pressed)) {
                    mode = M_SLIDER;
                    setSlider(x);
                } else if (pressed != null) {
                    mode = M_TAP;
                } else {
                    mode = p.locked() ? M_NONE : M_DRAG;
                    startX = svc.lp.x;
                    startY = svc.lp.y;
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getRawX() - downRawX, dy = e.getRawY() - downRawY;
                if (Math.hypot(dx, dy) > slop) moved = true;
                switch (mode) {
                    case M_DRAG:
                        if (moved) svc.moveTo(startX + Math.round(dx), startY + Math.round(dy));
                        break;
                    case M_RESIZE:
                        float grow = Math.max(dx, dy * (FW / FH));
                        svc.setScaleLive(startScale * (startW + grow) / startW);
                        break;
                    case M_SLIDER:
                        setSlider(x);
                        break;
                    case M_TAP:
                        if (moved && !p.locked()) {   // finger slid off a button: move the window instead
                            mode = M_DRAG;
                            pressed = null;
                            startX = svc.lp.x - Math.round(dx);
                            startY = svc.lp.y - Math.round(dy);
                            invalidate();
                        }
                        break;
                    default:
                        break;
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int m = mode;
                String id = pressed;
                mode = M_NONE;
                pressed = null;
                if (m == M_TAP && !moved && id != null && id.equals(hit(x, y))) {
                    performClick();
                    svc.onHot(id);
                } else if (m == M_DRAG || m == M_RESIZE || m == M_SLIDER) {
                    svc.commitLive();
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                if (mode == M_DRAG || mode == M_RESIZE || mode == M_SLIDER) svc.commitLive();
                mode = M_NONE;
                pressed = null;
                invalidate();
                return true;
            }
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Lightweight access to android.graphics.Color without the extra import clutter. */
    private static final class Color {
        static final int WHITE = 0xFFFFFFFF;
    }
}
