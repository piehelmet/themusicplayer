package com.themusicplayer.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Animated ambient backdrop: drifting gradients, or a neon rain-soaked skyline in Blade. */
public class AmbientBackground extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint skyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int accent = 0xFF5B8CFF;
    private int accent2 = 0xFFB06BFF;
    private float phase;
    private Bitmap skyline;
    private int skylineTop;
    private Shader scanShader;
    private final ValueAnimator drift;

    public AmbientBackground(Context c) { this(c, null); }

    public AmbientBackground(Context c, AttributeSet attrs) {
        super(c, attrs);
        drift = ValueAnimator.ofFloat(0f, (float) (2 * Math.PI));
        drift.setDuration(18000);
        drift.setRepeatCount(ValueAnimator.INFINITE);
        drift.setInterpolator(new LinearInterpolator());
        drift.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        drift.start();
    }

    public void setAccent(int color) {
        if (Theme.mode() == Theme.BLADE) {
            accent = 0xFF2EE6D6;
            accent2 = 0xFFFFB000;
            invalidate();
            return;
        }
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (Theme.isLight()) {
            accent = Color.HSVToColor(0xFF,
                    new float[]{hsv[0], Math.min(hsv[1], 0.30f), 0.88f});
            accent2 = Color.HSVToColor(0xFF,
                    new float[]{(hsv[0] + 28) % 360, 0.20f, 0.82f});
        } else if (Theme.mode() == Theme.AURORA) {
            // Aurora keeps its own northern-light signature instead of inheriting cover hue.
            accent = Color.HSVToColor(0xFF, new float[]{168f, 0.72f, 0.38f});
            accent2 = Color.HSVToColor(0xFF, new float[]{196f, 0.62f, 0.32f});
        } else if (Theme.mode() == Theme.GLASS) {
            // iOS-like cool blue/indigo gel behind the frosted panels.
            accent = Color.HSVToColor(0xFF, new float[]{211f, 0.86f, 0.52f});
            accent2 = Color.HSVToColor(0xFF, new float[]{246f, 0.70f, 0.46f});
        } else {
            accent = Color.HSVToColor(0xFF,
                    new float[]{(hsv[0] + 355) % 360, 0.55f, 0.34f});
            accent2 = Color.HSVToColor(0xFF,
                    new float[]{(hsv[0] + 45) % 360, 0.65f, 0.24f});
        }
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        skyline = buildSkyline(w, h);
        skylineTop = h - (skyline == null ? 0 : skyline.getHeight());
        scanShader = buildScanShader();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (Theme.mode() == Theme.BLADE) {
            drawBlade(c, w, h);
            return;
        }
        paint.setShader(new LinearGradient(0, 0, w, h, Theme.gradientStart(),
                Theme.gradientEnd(), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);

        float ax = w * (0.25f + 0.18f * (float) Math.sin(phase));
        float ay = h * (0.18f + 0.12f * (float) Math.cos(phase * 0.8f));
        drawOrb(c, ax, ay, Math.max(w, h) * 0.62f, Color.argb(Theme.orbAlpha(0),
                Color.red(accent), Color.green(accent), Color.blue(accent)));

        float bx = w * (0.78f + 0.15f * (float) Math.cos(phase * 0.7f));
        float by = h * (0.72f + 0.14f * (float) Math.sin(phase * 1.1f));
        drawOrb(c, bx, by, Math.max(w, h) * 0.55f, Color.argb(Theme.orbAlpha(1),
                Color.red(accent2), Color.green(accent2), Color.blue(accent2)));

        paint.setShader(null);
        paint.setColor(Theme.isLight() ? 0x05FFFFFF : 0x08000000);
        c.drawRect(0, 0, w, h, paint);
    }

    // ------------------------------------------------------------- Blade Runner

    private void drawBlade(Canvas c, int w, int h) {
        paint.setShader(new LinearGradient(0, 0, 0, h, Theme.gradientStart(),
                Theme.gradientEnd(), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);

        // Amber/magenta horizon burning behind the city.
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.96f, Math.max(w, h) * 0.85f,
                new int[]{0x66FF9E3D, 0x30FF3D7F, 0x00000000},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);

        if (skyline != null) {
            paint.setShader(null);
            c.drawBitmap(skyline, 0, skylineTop, paint);
        }

        drawRain(c, w, h);

        // Cinematic vignette.
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.45f, Math.max(w, h) * 0.78f,
                new int[]{0x00000000, 0x00000000, 0xA6000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);

        if (scanShader != null) {
            paint.setShader(scanShader);
            c.drawRect(0, 0, w, h, paint);
        }
        paint.setShader(null);
    }

    private void drawRain(Canvas c, int w, int h) {
        paint.setShader(null);
        paint.setStrokeWidth(1.2f);
        int drops = 74;
        float travel = h + 120f;
        for (int i = 0; i < drops; i++) {
            float seed = pseudo(i * 17 + 3);
            float speed = 0.55f + seed * 0.75f;
            float x = (seed * w * 1.15f - w * 0.05f
                    + (float) Math.sin(phase * 0.6f + i) * 12f) % w;
            if (x < 0) x += w;
            float y = (i * 71f + phase * 42f * speed) % travel - 40f;
            float len = 16f + seed * 26f;
            paint.setColor(Color.argb(22 + (i % 4) * 9, 180, 235, 255));
            c.drawLine(x, y, x - len * 0.22f, y + len, paint);
        }
    }

    private Bitmap buildSkyline(int w, int h) {
        if (w <= 0 || h <= 0) return null;
        int bh = Math.max(1, Math.round(h * 0.26f));
        Bitmap bmp = Bitmap.createBitmap(w, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float baseY = bh;
        int buildings = 20;
        float bw = w / (float) buildings;
        for (int i = 0; i < buildings; i++) {
            float seed = pseudo(i * 3 + 1);
            float top = bh * (0.18f + seed * 0.46f);
            skyPaint.setShader(null);
            skyPaint.setColor(0xF0030608);
            c.drawRect(i * bw, top, (i + 1) * bw - 1, baseY, skyPaint);

            for (int r = 0; r < 4; r++) {
                for (int col = 0; col < 3; col++) {
                    float on = pseudo(i * 97 + r * 13 + col * 7);
                    if (on < 0.46f) continue;
                    float wx = i * bw + bw * (0.16f + col * 0.28f);
                    float wy = top + (baseY - top) * (0.16f + r * 0.19f);
                    skyPaint.setColor(on > 0.82f ? 0x66FFB000 : 0x4A2EE6D6);
                    c.drawRect(wx, wy, wx + Math.max(2f, bw * 0.10f),
                            wy + Math.max(2f, bh * 0.018f), skyPaint);
                }
            }
        }
        // Warm haze along the rooftops.
        skyPaint.setShader(new LinearGradient(0, baseY - bh * 0.18f, 0, baseY,
                0x00000000, 0x3DFF9E3D, Shader.TileMode.CLAMP));
        c.drawRect(0, baseY - bh * 0.18f, w, baseY, skyPaint);
        skyPaint.setShader(null);
        return bmp;
    }

    private Shader buildScanShader() {
        Bitmap bmp = Bitmap.createBitmap(1, 4, Bitmap.Config.ARGB_8888);
        bmp.setPixel(0, 0, 0x12000000);
        bmp.setPixel(0, 1, 0x00000000);
        bmp.setPixel(0, 2, 0x08000000);
        bmp.setPixel(0, 3, 0x00000000);
        return new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    private static float pseudo(int n) {
        double x = Math.sin(n * 12.9898) * 43758.5453;
        return (float) (x - Math.floor(x));
    }

    private void drawOrb(Canvas c, float x, float y, float r, int color) {
        paint.setShader(new RadialGradient(x, y, r, color, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, paint);
    }

    @Override protected void onDetachedFromWindow() {
        drift.cancel();
        super.onDetachedFromWindow();
    }
}
