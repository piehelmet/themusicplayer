package com.themusicplayer.app;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.MediaStore;

import org.json.JSONObject;

import java.util.List;

/**
 * App-level tag overrides. Modern MediaProvider silently ignores third-party
 * mutations of audio metadata columns ("Ignoring mutation of artist..."), so
 * edits are stored in the app's own library and applied on every scan.
 */
public final class TagEdits {
    private static final String PREFS = "tag_edits";
    private static final String KEY = "edits";
    private static final String[] FIELDS = {
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ARTIST,
            MediaStore.Audio.Media.GENRE,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DISC_NUMBER
    };

    private TagEdits() {}

    static JSONObject all(Context context) {
        try {
            return new JSONObject(prefs(context).getString(KEY, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** Stores only the fields present in values, leaving everything else untouched. */
    public static void save(Context context, List<String> paths, ContentValues values) {
        JSONObject all = all(context);
        try {
            for (String path : paths) {
                JSONObject edit = all.optJSONObject(path);
                if (edit == null) edit = new JSONObject();
                for (String field : FIELDS) {
                    if (!values.containsKey(field)) continue;
                    Object value = values.get(field);
                    if (value != null) edit.put(field, value);
                }
                all.put(path, edit);
            }
            prefs(context).edit().putString(KEY, all.toString()).apply();
        } catch (Exception ignored) {}
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
