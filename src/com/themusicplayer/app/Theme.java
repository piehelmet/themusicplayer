package com.themusicplayer.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Palettes for the UI moods, including the neon Blade Runner and Tron families. */
public final class Theme {
    public static final int OBSIDIAN = 0;
    public static final int IVORY = 1;
    public static final int AURORA = 2;
    public static final int PORCELAIN = 3;
    public static final int GLASS = 4;
    public static final int BLADE = 5;
    public static final int TRON = 6;
    public static final int TRON_CLU = 7;
    public static final int TRON_LEGACY = 8;

    private static final String[] NAMES = {
            "Obsidian", "Ivory", "Aurora", "Porcelain", "Glass", "Blade Runner",
            "Tron", "Tron: Clu", "Tron: Legacy"
    };

    private static int mode = OBSIDIAN;
    private static Typeface tronFont;

    private Theme() {}

    /** Loads the bundled Orbitron (Tron-style) face once, before the first UI build. */
    public static void loadFonts(Context context) {
        if (tronFont != null) return;
        try {
            File file = new File(context.getCacheDir(), "orbitron.ttf");
            if (!file.exists() || file.length() < 1024) {
                InputStream in = context.getResources().openRawResource(R.raw.orbitron);
                FileOutputStream out = new FileOutputStream(file);
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
                in.close();
                out.close();
            }
            if (Build.VERSION.SDK_INT >= 26) {
                tronFont = new Typeface.Builder(file).setWeight(700).build();
            } else {
                tronFont = Typeface.createFromFile(file);
            }
        } catch (Exception ignored) {}
    }

    public static void set(int value) {
        mode = value >= 0 && value < NAMES.length ? value : OBSIDIAN;
    }

    public static int mode() { return mode; }

    public static int count() { return NAMES.length; }

    public static String[] names() { return NAMES.clone(); }

    public static int next() { return (mode + 1) % NAMES.length; }

    private static boolean warmLight() { return mode == IVORY; }
    private static boolean coolLight() { return mode == PORCELAIN; }
    private static boolean glass() { return mode == GLASS; }
    private static boolean blade() { return mode == BLADE; }

    public static boolean isTron() { return mode == TRON || mode == TRON_CLU || mode == TRON_LEGACY; }
    public static boolean isClu() { return mode == TRON_CLU; }
    public static boolean isLegacy() { return mode == TRON_LEGACY; }
    private static boolean tron() { return isTron(); }
    /** Themes that use monospace, uppercase chrome and neon geometry. */
    public static boolean techno() { return blade() || tron(); }

    public static boolean isLight() { return warmLight() || coolLight(); }

    public static String name() { return NAMES[mode]; }

    /** Preview colours for the theme picker: background, accent, secondary. */
    public static int[] preview(int which) {
        switch (which) {
            case IVORY: return new int[]{0xFFF4F0E8, 0xFF9A7642, 0xFFC9A227};
            case AURORA: return new int[]{0xFF06171A, 0xFF5FE3C0, 0xFF3FA9FF};
            case PORCELAIN: return new int[]{0xFFF5F7FA, 0xFF2E7BFF, 0xFF7A5CFF};
            case GLASS: return new int[]{0xFF0A0F18, 0xFF0A84FF, 0xFF64D2FF};
            case BLADE: return new int[]{0xFF04070A, 0xFF2EE6D6, 0xFFFFB000};
            case TRON: return new int[]{0xFF01050A, 0xFF00E5FF, 0xFFFFFFFF};
            case TRON_CLU: return new int[]{0xFF080302, 0xFFFF9E00, 0xFFFF3B30};
            case TRON_LEGACY: return new int[]{0xFF01050A, 0xFF00E5FF, 0xFFFF9E00};
            default: return new int[]{0xFF08090E, 0xFF5B8CFF, 0xFFB06BFF};
        }
    }

    /** Keep cover art readable in light themes; neon themes keep a fixed signature. */
    public static int accent(int fromArt) {
        if (blade() || tron()) return baseAccent();
        if (fromArt == 0) return baseAccent();
        float[] hsv = new float[3];
        Color.colorToHSV(fromArt, hsv);
        if (glass()) {
            // Pull cover colours toward the cool iOS blue used by this theme.
            float shift = ((210f - hsv[0] + 540f) % 360f) - 180f;
            float hue = (hsv[0] + shift * 0.45f + 360f) % 360f;
            return Color.HSVToColor(0xFF, new float[]{
                    hue, Math.min(hsv[1], 0.58f), Math.max(0.74f, Math.min(hsv[2], 1f))});
        }
        if (isLight()) {
            return Color.HSVToColor(0xFF, new float[]{
                    hsv[0], Math.min(hsv[1], 0.42f), Math.min(hsv[2], 0.68f)});
        }
        if (mode == AURORA) {
            float shift = ((165f - hsv[0] + 540f) % 360f) - 180f;
            float hue = (hsv[0] + shift * 0.65f + 360f) % 360f;
            return Color.HSVToColor(0xFF, new float[]{
                    hue, Math.min(hsv[1], 0.62f), Math.max(0.58f, Math.min(hsv[2], 0.92f))});
        }
        return fromArt;
    }

    public static int baseAccent() {
        if (mode == TRON) return 0xFF00E5FF;
        if (mode == TRON_CLU) return 0xFFFF9E00;
        if (mode == TRON_LEGACY) return 0xFF00E5FF;
        if (blade()) return 0xFF2EE6D6;
        if (glass()) return 0xFF0A84FF;
        if (coolLight()) return 0xFF2E7BFF;
        if (warmLight()) return 0xFF9A7642;
        if (mode == AURORA) return 0xFF5FE3C0;
        return 0xFF5B8CFF;
    }

    public static int root() {
        if (mode == TRON) return 0xFF01050A;
        if (mode == TRON_CLU) return 0xFF080302;
        if (mode == TRON_LEGACY) return 0xFF01050A;
        if (blade()) return 0xFF04070A;
        if (glass()) return 0xFF0A0F18;
        if (coolLight()) return 0xFFF5F7FA;
        if (warmLight()) return 0xFFF4F0E8;
        if (mode == AURORA) return 0xFF06171A;
        return 0xFF08090E;
    }

    public static int gradientStart() {
        if (mode == TRON) return 0xFF010509;
        if (mode == TRON_CLU) return 0xFF070201;
        if (mode == TRON_LEGACY) return 0xFF010509;
        if (blade()) return 0xFF03060A;
        if (glass()) return 0xFF08111C;
        if (coolLight()) return 0xFFFCFDFF;
        if (warmLight()) return 0xFFF9F5EE;
        if (mode == AURORA) return 0xFF051416;
        return 0xFF08090E;
    }

    public static int gradientEnd() {
        if (mode == TRON) return 0xFF071A24;
        if (mode == TRON_CLU) return 0xFF241006;
        if (mode == TRON_LEGACY) return 0xFF1A0F06;
        if (blade()) return 0xFF0A1A1E;
        if (glass()) return 0xFF111C2B;
        if (coolLight()) return 0xFFE6ECF5;
        if (warmLight()) return 0xFFE7DDCC;
        if (mode == AURORA) return 0xFF0B2A34;
        return 0xFF121423;
    }

    public static int overlay() {
        if (tron()) return isClu() ? 0xF2080302 : 0xF2010509;
        if (blade()) return 0xF504070A;
        if (glass()) return 0xE608111C;
        if (coolLight()) return 0xEFF5F7FA;
        if (warmLight()) return 0xDFF4F0E8;
        if (mode == AURORA) return 0xDC06171A;
        return 0xC6080A12;
    }

    public static int cardFill() {
        if (tron()) {
            int a = baseAccent();
            return Color.argb(18, Color.red(a), Color.green(a), Color.blue(a));
        }
        if (blade()) return Color.argb(18, 46, 230, 214);
        if (glass()) return Color.argb(38, 226, 240, 255);
        if (coolLight()) return 0xE8FFFFFF;
        if (warmLight()) return 0xE6FFFFFF;
        if (mode == AURORA) return Color.argb(30, 190, 255, 238);
        return Color.argb(34, 255, 255, 255);
    }

    public static int cardStroke() {
        if (tron()) return Color.argb(78, Color.red(baseAccent()),
                Color.green(baseAccent()), Color.blue(baseAccent()));
        if (blade()) return Color.argb(58, 46, 230, 214);
        if (glass()) return Color.argb(96, 224, 240, 255);
        if (coolLight()) return 0x2A2E7BFF;
        if (warmLight()) return 0x332B2118;
        if (mode == AURORA) return Color.argb(52, 95, 227, 192);
        return Color.argb(46, 255, 255, 255);
    }

    /** Subtle top-lit gradient used by the Glass theme's translucent surfaces. */
    public static int glassTop() { return Color.argb(54, 244, 249, 255); }
    public static int glassBottom() { return Color.argb(20, 178, 204, 242); }
    public static int glassSheetTop() { return Color.argb(92, 190, 215, 255); }
    public static int glassSheetBottom() { return 0xF20C1521; }

    public static int accentCardFill(int accent) {
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        return Color.argb(tron() ? 34
                : (glass() ? 36 : (blade() ? 26 : (isLight() ? 30 : 24))), r, g, b);
    }

    public static int accentCardStroke(int accent) {
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        return Color.argb(tron() ? 170
                : (glass() ? 150 : (blade() ? 130 : (isLight() ? 95 : 60))), r, g, b);
    }

    /** Unmistakable tint for the currently playing row in every theme. */
    public static int activeCardFill(int accent) {
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        if (isLegacy()) return Color.argb(54, 255, 158, 0);
        if (tron()) return Color.argb(52, r, g, b);
        if (blade()) return Color.argb(46, 255, 176, 0);
        if (glass()) return Color.argb(80, r, g, b);
        if (warmLight()) return 0xFFF0E1C4;
        if (coolLight()) return 0xFFDCEAFF;
        return Color.argb(mode == AURORA ? 66 : 52, r, g, b);
    }

    public static int activeCardStroke(int accent) {
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        if (isLegacy()) return Color.argb(235, 255, 158, 0);
        if (tron()) return Color.argb(235, r, g, b);
        if (blade()) return Color.argb(215, 255, 176, 0);
        if (glass()) return Color.argb(220, r, g, b);
        if (warmLight()) return 0xFFB38643;
        if (coolLight()) return 0xFF2E7BFF;
        return Color.argb(mode == AURORA ? 190 : 130, r, g, b);
    }

    public static int activeText() {
        if (tron()) return isClu() || isLegacy() ? 0xFFFFD08A : 0xFFB9FBFF;
        if (blade()) return 0xFFFFC46B;
        if (glass()) return 0xFF8CCBFF;
        if (warmLight()) return 0xFF79521A;
        if (coolLight()) return 0xFF1452A8;
        if (mode == AURORA) return 0xFF9DFFE4;
        return 0xFFA6CBFF;
    }

    public static int chipFill(boolean selected, int accent) {
        if (selected) return accent;
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        if (tron()) return Color.argb(12, r, g, b);
        if (blade()) return Color.argb(16, 46, 230, 214);
        if (glass()) return Color.argb(34, 255, 255, 255);
        if (coolLight()) return 0xE6FFFFFF;
        if (warmLight()) return 0xD9FFFFFF;
        if (mode == AURORA) return Color.argb(30, 190, 255, 238);
        return Color.argb(26, 255, 255, 255);
    }

    public static int chipStroke(boolean selected, int accent) {
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        if (selected) {
            if (tron()) return isClu() ? 0xFFFFD9A8 : 0xFFB9FFFF;
            if (blade()) return 0xFFB9FFF8;
            return Color.argb(glass() ? 230 : 220, r, g, b);
        }
        if (tron()) return Color.argb(90, r, g, b);
        if (blade()) return Color.argb(72, 46, 230, 214);
        if (glass()) return Color.argb(95, 224, 240, 255);
        if (coolLight()) return Color.argb(70, 46, 123, 255);
        if (warmLight()) return 0x442B2118;
        if (mode == AURORA) return Color.argb(70, 95, 227, 192);
        return Color.argb(40, 255, 255, 255);
    }

    public static int chipText(boolean selected) {
        if (tron()) return selected ? onAccent() : textPrimary();
        if (blade()) return selected ? 0xFF04100F : 0xFFCBFFF9;
        if (glass()) return selected ? 0xFF06121F : 0xFFE8F2FF;
        if (coolLight()) return selected ? 0xFFFFFFFF : 0xFF2E3948;
        if (warmLight()) return selected ? 0xFFFFFFFF : 0xFF4A4136;
        if (mode == AURORA) return selected ? 0xFF06231E : 0xFFD9FFF6;
        return selected ? 0xFF0B0D16 : 0xFFE4EAFF;
    }

    public static int circleFill(boolean filled, int accent) {
        if (filled) return accent;
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        if (tron()) return Color.argb(18, r, g, b);
        if (blade()) return Color.argb(18, 46, 230, 214);
        if (glass()) return Color.argb(30, 255, 255, 255);
        if (coolLight()) return 0xE8FFFFFF;
        if (warmLight()) return 0xCFFFFFFF;
        if (mode == AURORA) return Color.argb(34, 190, 255, 238);
        return Color.argb(30, 255, 255, 255);
    }

    public static int circleStroke(boolean filled, int accent) {
        if (filled) return 0;
        int r = Color.red(accent), g = Color.green(accent), b = Color.blue(accent);
        if (tron()) return Color.argb(155, r, g, b);
        if (blade()) return Color.argb(115, 46, 230, 214);
        if (glass()) return Color.argb(120, r, g, b);
        if (coolLight()) return Color.argb(90, 46, 123, 255);
        if (warmLight()) return Color.argb(110, r, g, b);
        if (mode == AURORA) return Color.argb(90, 95, 227, 192);
        return Color.argb(70, r, g, b);
    }

    public static int onAccent() {
        if (mode == TRON) return 0xFF001014;
        if (mode == TRON_CLU) return 0xFF1A0A00;
        if (mode == TRON_LEGACY) return 0xFF001014;
        if (blade()) return 0xFF04100F;
        if (glass() || coolLight()) return 0xFFFFFFFF;
        if (warmLight() || mode == AURORA) return 0xFF06231E;
        return 0xFF0B0D16;
    }

    public static int textPrimary() {
        if (mode == TRON) return 0xFFEAFDFF;
        if (mode == TRON_CLU) return 0xFFFFF4E6;
        if (mode == TRON_LEGACY) return 0xFFEAFDFF;
        if (blade()) return 0xFFE8FFFB;
        if (glass()) return 0xFFFFFFFF;
        if (coolLight()) return 0xFF1C2026;
        if (warmLight()) return 0xFF25211C;
        if (mode == AURORA) return 0xFFEAFFF9;
        return 0xFFFFFFFF;
    }

    public static int sub() {
        if (mode == TRON) return 0xFF8FD9E8;
        if (mode == TRON_CLU) return 0xFFE0B27A;
        if (mode == TRON_LEGACY) return 0xFF9FD9E8;
        if (blade()) return 0xFF93CFC9;
        if (glass()) return 0xFFB7C6DA;
        if (coolLight()) return 0xFF5A6473;
        if (warmLight()) return 0xFF6C6155;
        if (mode == AURORA) return 0xFF9FD8CC;
        return 0xFFA9B8D8;
    }

    public static int muted() {
        if (mode == TRON) return 0xFF54808D;
        if (mode == TRON_CLU) return 0xFF8F6A44;
        if (mode == TRON_LEGACY) return 0xFF5F7F8C;
        if (blade()) return 0xFF5E8B86;
        if (glass()) return 0xFF8A9BB2;
        if (coolLight()) return 0xFF8B95A5;
        if (warmLight()) return 0xFF988C7D;
        if (mode == AURORA) return 0xFF6F9E96;
        return 0xFF7182A8;
    }

    public static int section() {
        if (mode == TRON) return 0xFF00E5FF;
        if (mode == TRON_CLU) return 0xFFFFB000;
        if (mode == TRON_LEGACY) return 0xFFFF9E00;
        if (blade()) return 0xFFFFB000;
        if (glass()) return 0xFF6BB6FF;
        if (coolLight()) return 0xFF2E7BFF;
        if (warmLight()) return 0xFF8A6E3D;
        if (mode == AURORA) return 0xFF7FE9CE;
        return 0x99C6D2FF;
    }

    public static int icon() {
        if (tron()) return baseAccent();
        if (blade()) return 0xFF2EE6D6;
        if (glass()) return 0xFF64B5FF;
        if (coolLight()) return 0xFF2E7BFF;
        if (warmLight()) return 0xFF9A7642;
        if (mode == AURORA) return 0xFF7FE9CE;
        return 0xFF9FB4FF;
    }

    public static int hint() {
        if (mode == TRON) return 0xFF5F95A3;
        if (mode == TRON_CLU) return 0xFF9A7448;
        if (mode == TRON_LEGACY) return 0xFF6F8F9C;
        if (blade()) return 0xFF6E9A95;
        if (glass()) return 0xFF7E90A8;
        if (coolLight()) return 0xFF9AA4B2;
        if (warmLight()) return 0xFF9C9183;
        if (mode == AURORA) return 0xFF6F9E96;
        return 0xFF8C9BBF;
    }

    public static int lyrics() {
        if (mode == TRON) return 0xFFD8FAFF;
        if (mode == TRON_CLU) return 0xFFFFF0DC;
        if (mode == TRON_LEGACY) return 0xFFE6FBFF;
        if (blade()) return 0xFFD8FFF9;
        if (glass()) return 0xFFE4EEFB;
        if (coolLight()) return 0xFF2C333D;
        if (warmLight()) return 0xFF4A4136;
        if (mode == AURORA) return 0xFFDFF8F1;
        return 0xFFE8ECFF;
    }

    public static int sheetFill() {
        if (mode == TRON) return 0xF5010509;
        if (mode == TRON_CLU) return 0xF5080302;
        if (mode == TRON_LEGACY) return 0xF5010509;
        if (blade()) return 0xF5070B0F;
        if (glass()) return 0xF20C1521;
        if (coolLight()) return 0xFAF7F9FC;
        if (warmLight()) return 0xFFFBF8F2;
        if (mode == AURORA) return 0xF2092327;
        return 0xF2121420;
    }

    public static int sheetStroke() {
        if (tron()) return Color.argb(110, Color.red(baseAccent()),
                Color.green(baseAccent()), Color.blue(baseAccent()));
        if (blade()) return Color.argb(90, 46, 230, 214);
        if (glass()) return Color.argb(120, 225, 240, 255);
        if (coolLight()) return 0x332E7BFF;
        if (warmLight()) return 0x332B2118;
        if (mode == AURORA) return 0x335FE3C0;
        return 0x22FFFFFF;
    }

    public static int handle() {
        if (isLegacy()) return Color.argb(205, 255, 158, 0);
        if (tron()) return Color.argb(205, Color.red(baseAccent()),
                Color.green(baseAccent()), Color.blue(baseAccent()));
        if (blade()) return Color.argb(190, 255, 176, 0);
        if (glass()) return Color.argb(170, 225, 240, 255);
        if (coolLight()) return 0x662E7BFF;
        if (warmLight()) return 0x668A6E3D;
        if (mode == AURORA) return 0x665FE3C0;
        return 0x66FFFFFF;
    }

    public static int rule() {
        if (tron()) return Color.argb(58, Color.red(baseAccent()),
                Color.green(baseAccent()), Color.blue(baseAccent()));
        if (blade()) return Color.argb(52, 46, 230, 214);
        if (glass()) return Color.argb(60, 225, 240, 255);
        if (coolLight()) return 0x222E7BFF;
        if (warmLight()) return 0x338A6E3D;
        if (mode == AURORA) return 0x225FE3C0;
        return 0x22FFFFFF;
    }

    public static int orbAlpha(int index) {
        if (tron() || blade()) return 0;
        if (glass()) return index == 0 ? 110 : 85;
        if (coolLight()) return index == 0 ? 44 : 34;
        if (warmLight()) return index == 0 ? 80 : 62;
        return index == 0 ? 150 : 120;
    }

    public static int visualizerAlpha() {
        if (tron()) return 240;
        if (blade()) return 235;
        if (glass()) return 190;
        if (coolLight()) return 150;
        if (warmLight()) return 175;
        return 210;
    }

    public static float backdropAlpha() {
        if (tron()) return 0.08f;
        if (blade()) return 0.10f;
        if (glass()) return 0.16f;
        if (coolLight()) return 0.08f;
        if (warmLight()) return 0.12f;
        if (mode == AURORA) return 0.18f;
        return 0.20f;
    }

    public static float blurAlpha() {
        if (tron()) return 0.16f;
        if (blade()) return 0.20f;
        if (glass()) return 0.32f;
        if (coolLight()) return 0.10f;
        if (warmLight()) return 0.14f;
        if (mode == AURORA) return 0.24f;
        return 0.26f;
    }

    public static Typeface display() {
        if (tron()) return tronFont != null ? tronFont
                : Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        if (blade()) return Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
        if (glass()) return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        if (coolLight()) return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        if (warmLight()) return Typeface.create(Typeface.SERIF, Typeface.BOLD);
        if (mode == AURORA) return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
        return Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
    }
}
