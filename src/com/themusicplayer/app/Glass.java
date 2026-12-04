package com.themusicplayer.app;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;

/** Factory for the frosted-glass, flat and neon surfaces used by the UI themes. */
public final class Glass {
    private Glass() {}

    private static boolean glass() { return Theme.mode() == Theme.GLASS; }
    private static boolean blade() { return Theme.mode() == Theme.BLADE; }
    private static boolean tron() { return Theme.isTron(); }
    private static boolean clu() { return Theme.isClu(); }
    private static boolean legacy() { return Theme.isLegacy(); }

    /** Blade uses near-square geometry, Tron a small chamfer, other themes keep their radius. */
    private static float radius(float value) {
        if (blade()) return Math.max(2f, value * 0.12f);
        if (tron()) return Math.max(3f, value * 0.32f);
        return value;
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private static int light(int c, float t) { return mix(c, 0xFFFFFFFF, t); }
    private static int dark(int c, float t) { return mix(c, 0xFF000000, t); }

    /** Base surface: a scanner panel in Blade, a lit circuit panel in Tron, frosted glass, or flat. */
    private static GradientDrawable surface(float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radius(radius));
        if (blade()) {
            // A faint neon wash from the left edge reads like a scanner strip.
            d.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            d.setColors(new int[]{0x1F2EE6D6, 0x0A04070A});
        } else if (tron()) {
            int a = Theme.baseAccent();
            d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            d.setColors(new int[]{
                    Color.argb(34, Color.red(a), Color.green(a), Color.blue(a)),
                    Color.argb(8, Color.red(a), Color.green(a), Color.blue(a))});
        } else if (glass()) {
            d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            d.setColors(new int[]{Theme.glassTop(), Theme.glassBottom()});
        } else {
            d.setColor(Theme.cardFill());
        }
        d.setStroke(1, Theme.cardStroke());
        return d;
    }

    private static GradientDrawable tinted(int accent, float radius, int alphaTop, int alphaBottom,
                                           int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radius(radius));
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        if (glass()) {
            d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            d.setColors(new int[]{Color.argb(alphaTop, r, g, b), Color.argb(alphaBottom, r, g, b)});
        } else if (tron()) {
            d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            d.setColors(new int[]{Color.argb(alphaTop, r, g, b), Color.argb(alphaBottom, r, g, b)});
        } else if (blade()) {
            d.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            d.setColors(new int[]{
                    Color.argb(alphaTop, r, g, b), Color.argb(alphaBottom / 3, r, g, b)});
        } else {
            d.setColor(Color.argb(alphaBottom, r, g, b));
        }
        d.setStroke(1, stroke);
        return d;
    }

    public static GradientDrawable card(float radius) {
        return surface(radius);
    }

    public static GradientDrawable card(int accent, float radius) {
        if (glass()) return tinted(accent, radius, 52, 24, Theme.accentCardStroke(accent));
        if (blade()) return tinted(accent, radius, 34, 12, Theme.accentCardStroke(accent));
        if (tron()) {
            GradientDrawable d = tinted(accent, radius, 40, 14, Theme.accentCardStroke(accent));
            d.setStroke(1, Theme.accentCardStroke(accent));
            return d;
        }
        GradientDrawable d = surface(radius);
        d.setColor(Theme.accentCardFill(accent));
        d.setStroke(1, Theme.accentCardStroke(accent));
        return d;
    }

    /** Stronger card for the currently playing row. */
    public static GradientDrawable activeCard(int accent, float radius) {
        if (glass()) return tinted(accent, radius, 112, 62, Theme.activeCardStroke(accent));
        if (tron()) {
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.RECTANGLE);
            d.setCornerRadius(radius(radius));
            d.setColor(Theme.activeCardFill(accent));
            d.setStroke(2, Theme.activeCardStroke(accent));
            return d;
        }
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radius(radius));
        d.setColor(Theme.activeCardFill(accent));
        d.setStroke(blade() ? 2 : 1, Theme.activeCardStroke(accent));
        return d;
    }

    public static GradientDrawable pill(int accent) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(blade() ? 3f : (tron() ? 6f : 999f));
        if (glass()) {
            d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            d.setColors(new int[]{Theme.glassTop(), Theme.glassBottom()});
        } else {
            d.setColor(Theme.circleFill(false, accent));
        }
        d.setStroke(1, Theme.circleStroke(false, accent));
        return d;
    }

    /** Selected/unselected filter chip. */
    public static GradientDrawable chip(boolean selected, int accent) {
        if (selected) {
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.RECTANGLE);
            d.setCornerRadius(blade() ? 3f : (tron() ? 6f : 999f));
            d.setColor(accent);
            d.setStroke(1, Theme.chipStroke(true, accent));
            return d;
        }
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(blade() ? 3f : (tron() ? 6f : 999f));
        if (glass()) {
            d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            d.setColors(new int[]{Theme.glassTop(), Theme.glassBottom()});
        } else {
            d.setColor(Theme.chipFill(false, accent));
        }
        d.setStroke(1, Theme.chipStroke(false, accent));
        return d;
    }

    /** Transport button: circular Tron discs, square Blade keys, circles elsewhere. */
    public static Drawable circle(boolean filled, int accent) {
        if (tron()) {
            GradientDrawable disc = new GradientDrawable();
            disc.setShape(GradientDrawable.OVAL);
            disc.setColor(Theme.circleFill(filled, accent));
            disc.setStroke(2, Theme.circleStroke(filled, accent));
            GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            ring.setColor(Color.TRANSPARENT);
            ring.setStroke(1, filled
                    ? (legacy() ? 0xAAFF9E00 : Color.argb(120, 255, 255, 255))
                    : (legacy() ? 0x66FF9E00
                    : (clu() ? 0x66FFD9A8 : 0x6600E5FF)));
            LayerDrawable layers = new LayerDrawable(new Drawable[]{disc, ring});
            layers.setLayerInset(1, 6, 6, 6, 6);
            return layers;
        }

        GradientDrawable d = new GradientDrawable();
        d.setShape(blade() ? GradientDrawable.RECTANGLE : GradientDrawable.OVAL);
        if (blade()) d.setCornerRadius(12f);
        if (filled) {
            d.setColor(accent);
        } else if (glass()) {
            d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            d.setColors(new int[]{Theme.glassTop(), Theme.glassBottom()});
        } else {
            d.setColor(Theme.circleFill(false, accent));
        }
        d.setStroke(filled ? 0 : 1, Theme.circleStroke(filled, accent));
        return d;
    }

    /** Bottom sheet with rounded top corners (square in Blade, a small chamfer in Tron). */
    public static GradientDrawable sheet(float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        float r = blade() ? 0f : (tron() ? 8f : radius);
        d.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        if (glass()) {
            d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            d.setColors(new int[]{Theme.glassSheetTop(), Theme.glassSheetBottom()});
        } else {
            d.setColor(Theme.sheetFill());
        }
        d.setStroke(1, Theme.sheetStroke());
        return d;
    }

    /** Thin rounded handle at the top of the sheet. */
    public static GradientDrawable handle() {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(blade() ? 1f : 999f);
        d.setColor(Theme.handle());
        return d;
    }

    /** Readable, mostly opaque surface for dense controls such as the Sound panel. */
    public static GradientDrawable panel(float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radius(radius));
        d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        if (blade()) {
            d.setColors(new int[]{0xF5081013, 0xF5030507});
            d.setStroke(1, Color.argb(90, 46, 230, 214));
        } else if (tron()) {
            int a = Theme.baseAccent();
            d.setColors(new int[]{0xF5050A0E, 0xF5010305});
            d.setStroke(1, Color.argb(120, Color.red(a), Color.green(a), Color.blue(a)));
        } else if (glass()) {
            d.setColors(new int[]{0xF617263A, 0xF50A121D});
            d.setStroke(1, Color.argb(150, 190, 220, 255));
        } else {
            d.setColors(new int[]{
                    Theme.isLight() ? 0xFBFFFFFF : 0xF41C2030,
                    Theme.isLight() ? 0xF2F2F6FB : 0xF40E1018});
            d.setStroke(1, Theme.cardStroke());
        }
        return d;
    }

    /** Bevelled groove behind a slider: darker centre, lit rim. */
    public static Drawable sliderTrack(int accent, int radius) {
        GradientDrawable bevel = new GradientDrawable();
        bevel.setShape(GradientDrawable.RECTANGLE);
        bevel.setCornerRadius(blade() ? 1f : (tron() ? 3f : radius));
        bevel.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        bevel.setColors(tron()
                ? new int[]{0xFF05090C, 0xFF122027}
                : (blade()
                ? new int[]{0xFF0A1215, 0xFF1B2E31}
                : (glass()
                ? new int[]{0xFF050A11, 0xFF26374C}
                : new int[]{0xFFB7C2D1, 0xFFF8FAFD})));
        bevel.setStroke(1, tron()
                ? Color.argb(115, Color.red(accent), Color.green(accent), Color.blue(accent))
                : (blade() ? Color.argb(90, 46, 230, 214)
                : (glass() ? Color.argb(140, 190, 220, 255) : 0x33000000)));

        GradientDrawable groove = new GradientDrawable();
        groove.setShape(GradientDrawable.RECTANGLE);
        groove.setCornerRadius(blade() ? 1f : (tron() ? 3f : radius));
        groove.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        groove.setColors(tron()
                ? new int[]{0xFF010203, 0xFF060D10}
                : (blade()
                ? new int[]{0xFF020506, 0xFF0B1416}
                : (glass()
                ? new int[]{0xFF01050A, 0xFF0D1825}
                : new int[]{0xFFC6D0DD, 0xFFEDF1F7})));

        return new LayerDrawable(new Drawable[]{
                bevel, new InsetDrawable(groove, 2, 2, 2, 2)});
    }

    /** Accent fill for the SeekBar, with a neon glow in Tron. */
    public static Drawable sliderProgress(int accent, int radius) {
        if (tron()) {
            GradientDrawable glow = new GradientDrawable();
            glow.setShape(GradientDrawable.RECTANGLE);
            glow.setCornerRadius(5f);
            GradientDrawable core = new GradientDrawable();
            core.setShape(GradientDrawable.RECTANGLE);
            core.setCornerRadius(2f);

            if (legacy()) {
                // Dual neon meter: orange at the start, cyan at the finish.
                glow.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
                glow.setColors(new int[]{0x50FF9E00, 0x5000E5FF});
                core.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
                core.setColors(new int[]{light(0xFFFF9E00, 0.35f), light(0xFF00E5FF, 0.35f)});
            } else {
                int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
                glow.setColor(Color.argb(80, r, g, b));
                core.setColor(light(accent, 0.35f));
            }

            LayerDrawable layers = new LayerDrawable(new Drawable[]{
                    band(glow, 12), band(core, 4)});
            return new ClipDrawable(layers, Gravity.START, ClipDrawable.HORIZONTAL);
        }

        // Blade Runner runs a flat amber meter under cyan controls.
        int fill = blade() ? 0xFFFFB000 : accent;
        GradientDrawable body = new GradientDrawable();
        body.setShape(GradientDrawable.RECTANGLE);
        body.setCornerRadius(blade() ? 1f : radius);
        body.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        body.setColors(blade()
                ? new int[]{0xFFFFC24A, 0xFFFFB000}
                : new int[]{light(fill, 0.45f), fill, dark(fill, 0.35f)});

        if (blade()) {
            return new ClipDrawable(body, Gravity.START, ClipDrawable.HORIZONTAL);
        }

        GradientDrawable shine = new GradientDrawable();
        shine.setShape(GradientDrawable.RECTANGLE);
        shine.setCornerRadius(radius);
        shine.setColors(new int[]{Color.argb(105, 255, 255, 255), Color.argb(0, 255, 255, 255)});

        LayerDrawable layers = new LayerDrawable(new Drawable[]{body, shine});
        return new ClipDrawable(layers, Gravity.START, ClipDrawable.HORIZONTAL);
    }

    /** Raised thumb: a neon-rimmed disc in Tron, a fader in Blade, a glossy knob elsewhere. */
    public static Drawable sliderThumb(int accent, int size) {
        if (tron()) {
            int rim = legacy() ? 0xFFFF9E00 : accent;
            int hubColor = legacy() ? 0xFF00E5FF : accent;
            int r = Color.red(rim), g = Color.green(rim), b = Color.blue(rim);
            GradientDrawable halo = new GradientDrawable();
            halo.setShape(GradientDrawable.OVAL);
            halo.setColor(Color.argb(70, r, g, b));

            GradientDrawable disc = new GradientDrawable();
            disc.setShape(GradientDrawable.OVAL);
            disc.setColor(Color.argb(235, 3, 8, 12));
            disc.setStroke(2, Color.argb(235, r, g, b));

            GradientDrawable hub = new GradientDrawable();
            hub.setShape(GradientDrawable.OVAL);
            hub.setColor(hubColor);

            LayerDrawable layers = new LayerDrawable(
                    new Drawable[]{halo, disc, hub});
            layers.setLayerInset(1, 2, 2, 2, 2);
            layers.setLayerInset(2, size / 3, size / 3, size / 3, size / 3);
            return new SizedDrawable(layers, size, size);
        }

        if (blade()) {
            // A slim fader bar instead of a round knob.
            GradientDrawable glow = new GradientDrawable();
            glow.setShape(GradientDrawable.RECTANGLE);
            glow.setCornerRadius(3f);
            glow.setColor(Color.argb(60, 255, 176, 0));

            GradientDrawable body = new GradientDrawable();
            body.setShape(GradientDrawable.RECTANGLE);
            body.setCornerRadius(1.5f);
            body.setColor(0xFFFFB000);
            body.setStroke(1, 0xFF2EE6D6);

            LayerDrawable layers = new LayerDrawable(new Drawable[]{glow, body});
            layers.setLayerInset(1, 2, 4, 2, 4);
            return new SizedDrawable(layers, Math.max(8, size / 3), size);
        }

        GradientDrawable shadow = new GradientDrawable();
        shadow.setShape(GradientDrawable.OVAL);
        shadow.setColor(Color.argb(110, 0, 0, 0));

        GradientDrawable rim = new GradientDrawable();
        rim.setShape(GradientDrawable.OVAL);
        rim.setColor(dark(accent, 0.68f));

        GradientDrawable body = new GradientDrawable();
        body.setShape(GradientDrawable.OVAL);
        body.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        body.setColors(new int[]{light(accent, 0.65f), accent, dark(accent, 0.28f)});
        body.setStroke(1, Color.argb(170, 255, 255, 255));

        GradientDrawable spec = new GradientDrawable();
        spec.setShape(GradientDrawable.OVAL);
        spec.setColor(Color.argb(150, 255, 255, 255));

        LayerDrawable layers = new LayerDrawable(new Drawable[]{shadow, rim, body, spec});
        layers.setLayerInset(0, 1, 3, 1, 0);
        layers.setLayerInset(1, 1, 1, 1, 1);
        layers.setLayerInset(2, 3, 3, 3, 3);
        layers.setLayerInset(3, size / 3, size / 4, size / 3, size / 2);
        return new SizedDrawable(layers, size, size);
    }

    /** Centers a drawable vertically at a fixed thickness; used for the Blade meter. */
    public static Drawable band(Drawable inner, int thickness) {
        return new BandDrawable(inner, thickness);
    }

    private static final class BandDrawable extends Drawable {
        private final Drawable inner;
        private final int thickness;

        BandDrawable(Drawable inner, int thickness) {
            this.inner = inner;
            this.thickness = thickness;
        }

        @Override public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            int h = Math.min(thickness, b.height());
            int top = b.top + (b.height() - h) / 2;
            inner.setBounds(b.left, top, b.right, top + h);
            inner.draw(canvas);
        }

        @Override protected boolean onLevelChange(int level) {
            inner.setLevel(level);
            invalidateSelf();
            return true;
        }

        @Override public boolean setVisible(boolean visible, boolean restart) {
            return super.setVisible(visible, restart) | inner.setVisible(visible, restart);
        }

        @Override public void setAlpha(int alpha) { inner.setAlpha(alpha); }

        @Override public void setColorFilter(ColorFilter filter) { inner.setColorFilter(filter); }

        @Override public int getOpacity() { return inner.getOpacity(); }
    }

    /** Gives a layer drawable explicit intrinsic bounds so SeekBar can size its thumb. */
    private static final class SizedDrawable extends Drawable {
        private final Drawable inner;
        private final int width, height;

        SizedDrawable(Drawable inner, int width, int height) {
            this.inner = inner;
            this.width = width;
            this.height = height;
        }

        @Override public void draw(Canvas canvas) { inner.draw(canvas); }

        @Override public void setBounds(int left, int top, int right, int bottom) {
            super.setBounds(left, top, right, bottom);
            inner.setBounds(left, top, right, bottom);
        }

        @Override public void setAlpha(int alpha) { inner.setAlpha(alpha); }

        @Override public void setColorFilter(ColorFilter filter) { inner.setColorFilter(filter); }

        @Override public int getOpacity() { return inner.getOpacity(); }

        @Override public int getIntrinsicWidth() { return width; }

        @Override public int getIntrinsicHeight() { return height; }
    }
}
