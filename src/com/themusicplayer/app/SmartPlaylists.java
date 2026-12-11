package com.themusicplayer.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** User-defined smart playlists: named sets of AND-ed library rules. */
public final class SmartPlaylists {
    public static final class Rule {
        public final String field;
        public final String op;
        public final String value;

        public Rule(String field, String op, String value) {
            this.field = field;
            this.op = op == null ? "contains" : op;
            this.value = value == null ? "" : value;
        }

        public String describe() {
            switch (field) {
                case "favorite":
                    return "Favourite";
                case "played":
                    return "isNot".equals(op) ? "Never played" : "Played";
                case "added":
                    return "Added in the last " + value + " days";
                case "duration":
                    return "Duration " + symbol(op) + " " + value + " min";
                case "year":
                    return "Year " + symbol(op) + " " + value;
                case "playCount":
                    return "Play count " + symbol(op) + " " + value;
                case "lastPlayed":
                    return ("notWithin".equals(op) ? "Not played in the last " : "Played in the last ")
                            + value + " days";
                case "format":
                    return "Format " + ("equals".equals(op) ? "is " : "contains ")
                            + value.toUpperCase(Locale.ROOT);
                case "bitrate":
                    return "Bitrate " + symbol(op) + " " + value + " kbps";
                case "sampleRate":
                    return "Sample rate " + symbol(op) + " " + value + " kHz";
                default:
                    return label(field) + ("equals".equals(op) ? " is " : " contains ")
                            + "\"" + value + "\"";
            }
        }

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("f", field);
            o.put("o", op);
            o.put("v", value);
            return o;
        }

        static Rule fromJson(JSONObject o) {
            return new Rule(o.optString("f", "title"), o.optString("o", "contains"),
                    o.optString("v", ""));
        }
    }

    private static final String PREFS = "tmp_smart";
    private static final String KEY = "lists";
    private final SharedPreferences prefs;

    public SmartPlaylists(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public List<String> names() {
        List<String> out = new ArrayList<>();
        try {
            JSONObject all = new JSONObject(prefs.getString(KEY, "{}"));
            Iterator<String> keys = all.keys();
            while (keys.hasNext()) out.add(keys.next());
        } catch (Exception ignored) {}
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public List<Rule> rules(String name) {
        List<Rule> out = new ArrayList<>();
        if (name == null) return out;
        try {
            JSONObject all = new JSONObject(prefs.getString(KEY, "{}"));
            JSONArray array = all.optJSONArray(name);
            if (array == null) return out;
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item != null) out.add(Rule.fromJson(item));
            }
        } catch (Exception ignored) {}
        return out;
    }

    public void save(String name, List<Rule> rules) {
        if (name == null || name.trim().isEmpty()) return;
        try {
            JSONObject all = new JSONObject(prefs.getString(KEY, "{}"));
            JSONArray array = new JSONArray();
            for (Rule rule : rules) array.put(rule.toJson());
            all.put(name, array);
            prefs.edit().putString(KEY, all.toString()).apply();
        } catch (Exception ignored) {}
    }

    public void delete(String name) {
        try {
            JSONObject all = new JSONObject(prefs.getString(KEY, "{}"));
            all.remove(name);
            prefs.edit().putString(KEY, all.toString()).apply();
        } catch (Exception ignored) {}
    }

    /** True when the song satisfies every rule (an empty list matches nothing). */
    public static boolean matches(Song song, List<Rule> rules, boolean favorite, int playCount) {
        return matches(song, rules, favorite, playCount, 0L);
    }

    public static boolean matches(Song song, List<Rule> rules, boolean favorite,
                                  int playCount, long lastPlayedMs) {
        if (song == null || rules == null) return false;
        for (Rule rule : rules) {
            if (!matches(song, rule, favorite, playCount, lastPlayedMs)) return false;
        }
        return !rules.isEmpty();
    }

    public static boolean matches(Song song, Rule rule, boolean favorite, int playCount) {
        return matches(song, rule, favorite, playCount, 0L);
    }

    public static boolean matches(Song song, Rule rule, boolean favorite,
                                  int playCount, long lastPlayedMs) {
        if (song == null || rule == null) return false;
        switch (rule.field) {
            case "title":
                return text(song.title, rule.op, rule.value);
            case "artist":
                return text(song.artist, rule.op, rule.value);
            case "album":
                return text(song.album, rule.op, rule.value);
            case "folder":
                return text(song.folder, rule.op, rule.value);
            case "albumArtist":
                return text(song.albumArtistLabel(), rule.op, rule.value);
            case "year":
                return number(song.year, rule.op, rule.value);
            case "duration":
                return number((int) (song.durationMs / 60000L), rule.op, rule.value);
            case "playCount":
                return number(playCount, rule.op, rule.value);
            case "bitrate":
                return number(song.bitrateKbps, rule.op, rule.value);
            case "sampleRate":
                return decimal(song.sampleRateHz / 1000f, rule.op, rule.value);
            case "format":
                return text(song.format, rule.op, rule.value);
            case "added": {
                if (song.dateAddedMs <= 0) return false;
                long days = (System.currentTimeMillis() - song.dateAddedMs) / 86400000L;
                return days <= parseInt(rule.value, -1);
            }
            case "lastPlayed": {
                if ("notWithin".equals(rule.op)) {
                    if (lastPlayedMs <= 0) return true;
                    long days = (System.currentTimeMillis() - lastPlayedMs) / 86400000L;
                    return days > parseInt(rule.value, -1);
                }
                if (lastPlayedMs <= 0) return false;
                long days = (System.currentTimeMillis() - lastPlayedMs) / 86400000L;
                return days <= parseInt(rule.value, -1);
            }
            case "favorite":
                return "isNot".equals(rule.op) ? !favorite : favorite;
            case "played":
                return "isNot".equals(rule.op) ? playCount == 0 : playCount > 0;
            default:
                return false;
        }
    }

    private static boolean text(String value, String op, String expected) {
        String v = value == null ? "" : value.toLowerCase(Locale.ROOT);
        String e = expected == null ? "" : expected.toLowerCase(Locale.ROOT);
        return "equals".equals(op) ? v.equals(e) : v.contains(e);
    }

    private static boolean number(int actual, String op, String expected) {
        int target = parseInt(expected, Integer.MIN_VALUE);
        if (target == Integer.MIN_VALUE) return false;
        if ("atLeast".equals(op)) return actual >= target;
        if ("atMost".equals(op)) return actual <= target;
        return actual == target;
    }

    private static boolean decimal(float actual, String op, String expected) {
        float target;
        try {
            target = Float.parseFloat(expected == null ? "" : expected.trim());
        } catch (NumberFormatException e) {
            return false;
        }
        if ("atLeast".equals(op)) return actual >= target - 0.01f;
        if ("atMost".equals(op)) return actual <= target + 0.01f;
        return Math.abs(actual - target) < 0.01f;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value == null ? "" : value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String label(String field) {
        switch (field) {
            case "artist": return "Artist";
            case "album": return "Album";
            case "folder": return "Folder";
            case "year": return "Year";
            case "duration": return "Duration";
            case "added": return "Added";
            case "playCount": return "Play count";
            case "lastPlayed": return "Last played";
            case "format": return "Format";
            case "bitrate": return "Bitrate";
            case "sampleRate": return "Sample rate";
            case "albumArtist": return "Album artist";
            case "favorite": return "Favourite";
            case "played": return "Played";
            default: return "Title";
        }
    }

    private static String symbol(String op) {
        if ("atLeast".equals(op)) return "≥";
        if ("atMost".equals(op)) return "≤";
        return "=";
    }
}
