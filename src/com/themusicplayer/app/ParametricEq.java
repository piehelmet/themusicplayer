package com.themusicplayer.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parametric EQ bands and AutoEQ profile parsing/serialisation. */
public final class ParametricEq {
    public static final String PEAKING = "PK";
    public static final String LOW_SHELF = "LSC";
    public static final String HIGH_SHELF = "HSC";
    public static final int MAX_BANDS = 16;

    public static final class Band {
        public final String type;
        public final float freq;
        public final float gainDb;
        public final float q;

        public Band(String type, float freq, float gainDb, float q) {
            this.type = normalizeType(type);
            this.freq = clamp(freq, 20f, 20000f);
            this.gainDb = clamp(gainDb, -24f, 24f);
            this.q = clamp(q <= 0f ? 0.707f : q, 0.1f, 10f);
        }

        public String typeLabel() {
            if (LOW_SHELF.equals(type)) return "Low shelf";
            if (HIGH_SHELF.equals(type)) return "High shelf";
            return "Peaking";
        }

        public String describe() {
            return typeLabel() + " · " + formatFreq(freq) + " · "
                    + String.format(Locale.US, "%+.1f dB", gainDb)
                    + String.format(Locale.US, " · Q %.2f", q);
        }

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("t", type);
            o.put("f", freq);
            o.put("g", gainDb);
            o.put("q", q);
            return o;
        }

        static Band fromJson(JSONObject o) {
            return new Band(o.optString("t", PEAKING),
                    (float) o.optDouble("f", 1000),
                    (float) o.optDouble("g", 0),
                    (float) o.optDouble("q", 1));
        }
    }

    public static final class Profile {
        public final List<Band> bands;
        public final float preampDb;
        public final boolean hasPreamp;

        Profile(List<Band> bands, float preampDb, boolean hasPreamp) {
            this.bands = bands;
            this.preampDb = preampDb;
            this.hasPreamp = hasPreamp;
        }
    }

    private static final Pattern PREAMP =
            Pattern.compile("(?i)preamp\\s*:\\s*(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern TYPE =
            Pattern.compile("\\b(PK|LSC|HSC|LS|HS|PEQ|PEAKING)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FC =
            Pattern.compile("(?i)\\bFc\\s*:?\\s*(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern GAIN =
            Pattern.compile("(?i)\\bGain\\s*:?\\s*(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern Q =
            Pattern.compile("(?i)\\bQ\\s*:?\\s*(\\d+(?:\\.\\d+)?)");

    private ParametricEq() {}

    /** Parses AutoEQ's ParametricEQ.txt format (Preamp + Filter lines). */
    public static Profile parseAutoEq(String text) {
        List<Band> bands = new ArrayList<>();
        float preamp = 0f;
        boolean hasPreamp = false;
        if (text == null) return new Profile(bands, 0f, false);
        Matcher pre = PREAMP.matcher(text);
        if (pre.find()) {
            preamp = clamp(parseFloat(pre.group(1), 0f), -24f, 24f);
            hasPreamp = true;
        }
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || !line.toLowerCase(Locale.ROOT).contains("filter")) continue;
            if (line.toUpperCase(Locale.ROOT).contains(" OFF ")) continue;
            Matcher typeMatcher = TYPE.matcher(line);
            if (!typeMatcher.find()) continue;
            Matcher fc = FC.matcher(line);
            Matcher gain = GAIN.matcher(line);
            if (!fc.find() || !gain.find()) continue;
            Matcher q = Q.matcher(line);
            float freq = parseFloat(fc.group(1), 0f);
            float gainDb = parseFloat(gain.group(1), 0f);
            float qValue = q.find() ? parseFloat(q.group(1), 0.707f) : 0.707f;
            String type = normalizeType(typeMatcher.group(1));
            if (freq <= 0f) continue;
            bands.add(new Band(type, freq, gainDb, qValue));
            if (bands.size() >= MAX_BANDS) break;
        }
        if (bands.isEmpty()) parseGraphicEq(text, bands);
        return new Profile(bands, preamp, hasPreamp);
    }

    /**
     * AutoEQ also exports GraphicEQ.txt as "freq gain; freq gain; …". Convert
     * that curve into 10 peaking bands at the app's graphic-EQ frequencies.
     */
    private static void parseGraphicEq(String text, List<Band> out) {
        String data = null;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.toLowerCase(Locale.ROOT).startsWith("graphiceq")) {
                int colon = line.indexOf(':');
                data = colon >= 0 ? line.substring(colon + 1) : line.substring(9);
                break;
            }
        }
        if (data == null) return;
        List<float[]> points = new ArrayList<>();
        for (String token : data.split(";|\\r?\\n")) {
            String[] parts = token.trim().split("\\s+");
            if (parts.length < 2) continue;
            float f = parseFloat(parts[0], 0f);
            float g = parseFloat(parts[1], 0f);
            if (f > 0) points.add(new float[]{f, g});
        }
        if (points.size() < 2) return;
        points.sort((a, b) -> Float.compare(a[0], b[0]));
        float[] targets = {31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f};
        for (float target : targets) {
            out.add(new Band(PEAKING, target, interpolate(points, target), 1.1f));
        }
    }

    private static float interpolate(List<float[]> points, float freq) {
        float[] first = points.get(0);
        if (freq <= first[0]) return first[1];
        float[] last = points.get(points.size() - 1);
        if (freq >= last[0]) return last[1];
        for (int i = 1; i < points.size(); i++) {
            float[] right = points.get(i);
            if (freq > right[0]) continue;
            float[] left = points.get(i - 1);
            float span = right[0] - left[0];
            if (span <= 0f) return right[1];
            float t = (freq - left[0]) / span;
            return left[1] + t * (right[1] - left[1]);
        }
        return last[1];
    }

    public static String toJson(List<Band> bands) {
        JSONArray array = new JSONArray();
        if (bands != null) {
            for (Band band : bands) {
                try {
                    array.put(band.toJson());
                } catch (Exception ignored) {}
            }
        }
        return array.toString();
    }

    public static List<Band> fromJson(String json) {
        List<Band> bands = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return bands;
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length() && bands.size() < MAX_BANDS; i++) {
                JSONObject o = array.optJSONObject(i);
                if (o != null) bands.add(Band.fromJson(o));
            }
        } catch (Exception ignored) {}
        return bands;
    }

    private static String normalizeType(String type) {
        if (type == null) return PEAKING;
        String t = type.toUpperCase(Locale.ROOT);
        if (t.equals("LS") || t.equals("LSC")) return LOW_SHELF;
        if (t.equals("HS") || t.equals("HSC")) return HIGH_SHELF;
        return PEAKING;
    }

    private static float parseFloat(String value, float fallback) {
        try {
            return Float.parseFloat(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String formatFreq(float freq) {
        return freq >= 1000f
                ? String.format(Locale.US, "%.1f kHz", freq / 1000f)
                : String.format(Locale.US, "%.0f Hz", freq);
    }
}
