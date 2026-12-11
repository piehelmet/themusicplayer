package com.themusicplayer.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Optional decorative spectrum bars, driven by playback state. */
public class VisualizerView extends View {
    private static final int BARS = 28;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ValueAnimator anim;
    private float phase;
    private boolean playing;
    private int accent = 0xFF5B8CFF;
    private Shader fade;

    public VisualizerView(Context c) { this(c, null); }

    public VisualizerView(Context c, AttributeSet attrs) {
        super(c, attrs);
        anim = ValueAnimator.ofFloat(0f, (float) (2 * Math.PI));
        anim.setDuration(1600);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
    }

    public void setPlaying(boolean on) {
        playing = on;
        if (on && !anim.isRunning()) anim.start();
        else if (!on && anim.isRunning()) { anim.cancel(); phase = 0f; }
        invalidate();
    }

    public void setAccent(int color) {
        accent = Theme.accent(color);
        fade = null;
        buildFade();
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fade = null;
        buildFade();
    }

    /** Vertical fade so bars are solid at the base and soften towards the top. */
    private void buildFade() {
        int h = getHeight();
        if (h <= 0) return;
        int alpha = Theme.visualizerAlpha();
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        fade = new LinearGradient(0, h, 0, 0,
                Color.argb(alpha, r, g, b),
                Color.argb(Math.max(0, alpha / 3), r, g, b),
                Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;

        float gap = w / (float) BARS;
        float barW = gap * 0.54f;
        float radius = barW * 0.5f;
        if (fade != null) paint.setShader(fade);
        else paint.setColor(Color.argb(Theme.visualizerAlpha(),
                Color.red(accent), Color.green(accent), Color.blue(accent)));

        for (int i = 0; i < BARS; i++) {
            float level;
            if (playing) {
                // Frequencies are whole multiples of the animation period, so
                // the loop is seamless. Edges stay lower than the centre.
                float a = (float) Math.sin(phase + i * 0.55f);
                float b = (float) Math.sin(2 * phase + i * 0.27f);
                float e = (float) Math.sin(3 * phase - i * 0.13f);
                float wave = Math.abs(0.55f * a + 0.30f * b + 0.15f * e);
                float centre = 1f - Math.abs(i / (float) (BARS - 1) - 0.5f) * 0.75f;
                level = 0.10f + 0.86f * wave * centre;
            } else {
                level = 0.10f + 0.05f * (float) Math.sin(i * 0.7f);
            }
            float bh = Math.max(barW, level * h);
            float left = i * gap + (gap - barW) * 0.5f;
            c.drawRoundRect(left, h - bh, left + barW, h, radius, radius, paint);
        }
    }

    @Override protected void onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow(); }
}
