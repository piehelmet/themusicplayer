package com.themusicplayer.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Whole-app backup: settings, bookmarks, playlists, favourites and history.
 * Values are tagged so booleans, numbers and string sets survive a round trip.
 */
public final class Backup {
    public static final String[] FILES = {
            "tmp_settings", "tmp_playlists", "tmp_favorites", "tmp_history", "tag_edits"
    };
    private static final int FORMAT = 1;

    private Backup() {}

    public static String export(Context context) throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("app", "TheMusicPlayer");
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

    public static void restore(Context context, String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (root.optInt("format", 0) != FORMAT) {
            throw new IllegalArgumentException("Unsupported backup format");
        }
        JSONObject files = root.getJSONObject("prefs");
        for (String file : FILES) {
            JSONObject values = files.optJSONObject(file);
            if (values == null) continue;
            SharedPreferences prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit().clear();
            Iterator<String> keys = values.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject item = values.optJSONObject(key);
                if (item == null) continue;
                String type = item.optString("t", "s");
                switch (type) {
                    case "b": editor.putBoolean(key, item.optBoolean("v")); break;
                    case "i": editor.putInt(key, item.optInt("v")); break;
                    case "l": editor.putLong(key, item.optLong("v")); break;
                    case "f": editor.putFloat(key, (float) item.optDouble("v")); break;
                    case "ss": {
                        JSONArray array = item.optJSONArray("v");
                        Set<String> set = new HashSet<>();
                        if (array != null) {
                            for (int i = 0; i < array.length(); i++) set.add(array.optString(i));
                        }
                        editor.putStringSet(key, set);
                        break;
                    }
                    default: editor.putString(key, item.optString("v")); break;
                }
            }
            editor.apply();
        }
    }
}
