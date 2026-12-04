package com.themusicplayer.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** A light CRT finish for Tron: Legacy - scanlines, a rolling refresh band and a vignette. */
public class CrtOverlay extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader scanShader;
    private float phase;
    private final ValueAnimator refresh;

    public CrtOverlay(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        refresh = ValueAnimator.ofFloat(0f, 1f);
        refresh.setDuration(7000);
        refresh.setRepeatCount(ValueAnimator.INFINITE);
        refresh.setInterpolator(new LinearInterpolator());
        refresh.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        refresh.start();
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (scanShader == null) scanShader = buildScanShader();

        paint.setShader(scanShader);
        c.drawRect(0, 0, w, h, paint);

        // Slow cathode refresh sweeping down the panel.
        float band = h * 0.16f;
        float y = -band + phase * (h + band * 2f);
        paint.setShader(new LinearGradient(0, y, 0, y + band,
                new int[]{0x00000000, 0x0AFFFFFF, 0x00000000},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, y, w, y + band, paint);

        // Soft tube vignette.
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.5f, Math.max(w, h) * 0.72f,
                new int[]{0x00000000, 0x00000000, 0x3D000000},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private Shader buildScanShader() {
        Bitmap bmp = Bitmap.createBitmap(1, 4, Bitmap.Config.ARGB_8888);
        bmp.setPixel(0, 0, 0x10000000);
        bmp.setPixel(0, 1, 0x00000000);
        bmp.setPixel(0, 2, 0x08000000);
        bmp.setPixel(0, 3, 0x00000000);
        return new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    @Override protected void onDetachedFromWindow() {
        refresh.cancel();
        super.onDetachedFromWindow();
    }
}
