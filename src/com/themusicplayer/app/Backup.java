package com.themusicplayer.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Whole-app backup: settings, bookmarks, playlists, favourites, history and
 * library tag edits. Values are tagged so booleans, numbers and string sets
 * survive a round trip.
 *
 * Format 1 is the original layout. Restore accepts files without a format
 * field as format 1 and refuses anything newer than this build understands.
 */
public final class Backup {
    public static final String[] FILES = {
            "tmp_settings", "tmp_playlists", "tmp_favorites", "tmp_history", "tag_edits",
            "tmp_smart", "tmp_eq_profiles"
    };
    private static final int FORMAT = 1;
    private static final String APP = "TheMusicPlayer";

    private Backup() {}

    public static String export(Context context) throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("app", APP);
        root.put("created", System.currentTimeMillis());
        JSONObject files = new JSONObject();

        for (String file : FILES) {
            SharedPreferences prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE);
            JSONObject out = new JSONObject();
            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                Object value = entry.getValue();
                JSONObject item = new JSONObject();
                if (value instanceof Boolean) {
                    item.put("t", "b").put("v", value);
                } else if (value instanceof Integer) {
                    item.put("t", "i").put("v", value);
                } else if (value instanceof Long) {
                    item.put("t", "l").put("v", value);
                } else if (value instanceof Float) {
                    item.put("t", "f").put("v", ((Float) value).doubleValue());
                } else if (value instanceof Set) {
                    JSONArray array = new JSONArray();
                    for (Object element : (Set<?>) value) array.put(String.valueOf(element));
                    item.put("t", "ss").put("v", array);
                } else {
                    item.put("t", "s").put("v", String.valueOf(value));
                }
                out.put(entry.getKey(), item);
            }
            files.put(file, out);
        }
        root.put("prefs", files);
        return root.toString(2);
    }

    /** One-line summary for the restore confirmation dialog. */
    public static String describe(String json) throws Exception {
        JSONObject root = check(json);
        int format = formatOf(root);
        StringBuilder summary = new StringBuilder("Format ").append(format);
        long created = root.optLong("created", 0L);
        if (created > 0) {
            summary.append(" · ").append(new SimpleDateFormat(
                    "d MMM yyyy, HH:mm", Locale.getDefault()).format(new Date(created)));
        }
        JSONObject prefs = root.optJSONObject("prefs");
        List<String> parts = new ArrayList<>();
        if (prefs != null) {
            if (prefs.has("tmp_settings")) parts.add("settings");
            if (prefs.has("tmp_playlists")) parts.add("playlists");
            if (prefs.has("tmp_favorites")) parts.add("favourites");
            if (prefs.has("tmp_history")) parts.add("history");
            if (prefs.has("tag_edits")) parts.add("tag edits");
            if (prefs.has("tmp_smart")) parts.add("smart playlists");
            if (prefs.has("tmp_eq_profiles")) parts.add("EQ profiles");
        }
        if (!parts.isEmpty()) summary.append(" · ").append(String.join(", ", parts));
        return summary.toString();
    }

    public static void restore(Context context, String json) throws Exception {
        JSONObject root = check(json);
        JSONObject files = root.optJSONObject("prefs");
        if (files == null) throw new IllegalArgumentException("Backup has no preferences");

        // Parse everything before touching any preferences, so a malformed
        // file cannot leave the app half-restored.
        Map<String, Map<String, Object>> parsed = new LinkedHashMap<>();
        for (String file : FILES) {
            JSONObject values = files.optJSONObject(file);
            if (values == null) continue;
            Map<String, Object> entries = new LinkedHashMap<>();
            Iterator<String> keys = values.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject item = values.optJSONObject(key);
                if (item == null) continue;
                entries.put(key, valueOf(item));
            }
            parsed.put(file, entries);
        }
        if (parsed.isEmpty()) throw new IllegalArgumentException("Backup is empty");

        for (Map.Entry<String, Map<String, Object>> file : parsed.entrySet()) {
            SharedPreferences prefs = context.getSharedPreferences(
                    file.getKey(), Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit().clear();
            for (Map.Entry<String, Object> entry : file.getValue().entrySet()) {
                put(editor, entry.getKey(), entry.getValue());
            }
            if (!editor.commit()) {
                throw new IllegalStateException("Could not write " + file.getKey());
            }
        }
    }

    private static JSONObject check(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (!APP.equals(root.optString("app", ""))) {
            throw new IllegalArgumentException("Not a The Music Player backup");
        }
        int format = formatOf(root);
        if (format < 1) throw new IllegalArgumentException("Backup format is invalid");
        if (format > FORMAT) {
            throw new IllegalArgumentException("Backup was created by a newer app version");
        }
        return root;
    }

    private static int formatOf(JSONObject root) {
        // Early builds always wrote the field; treat a missing one as format 1.
        return root.has("format") ? root.optInt("format", 1) : 1;
    }

    private static Object valueOf(JSONObject item) {
        String type = item.optString("t", "s");
        switch (type) {
            case "b": return item.optBoolean("v");
            case "i": return item.optInt("v");
            case "l": return item.optLong("v");
            case "f": return (float) item.optDouble("v");
            case "ss": {
                JSONArray array = item.optJSONArray("v");
                Set<String> set = new HashSet<>();
                if (array != null) {
                    for (int i = 0; i < array.length(); i++) set.add(array.optString(i));
                }
                return set;
            }
            default: return item.optString("v");
        }
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
        else if (value instanceof Integer) editor.putInt(key, (Integer) value);
        else if (value instanceof Long) editor.putLong(key, (Long) value);
        else if (value instanceof Float) editor.putFloat(key, (Float) value);
        else if (value instanceof Set) editor.putStringSet(key, (Set<String>) value);
        else editor.putString(key, String.valueOf(value));
    }
}
