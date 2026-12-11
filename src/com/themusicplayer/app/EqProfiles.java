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

/** Named parametric EQ / AutoEQ profiles. */
public final class EqProfiles {
    public static final class Profile {
        public final List<ParametricEq.Band> bands;
        public final float preampDb;

        Profile(List<ParametricEq.Band> bands, float preampDb) {
            this.bands = bands;
            this.preampDb = preampDb;
        }

        public String summary() {
            return bands.size() + (bands.size() == 1 ? " band" : " bands")
                    + String.format(Locale.US, " · %+.1f dB preamp", preampDb);
        }
    }

    private static final String PREFS = "tmp_eq_profiles";
    private static final String KEY = "profiles";
    private final SharedPreferences prefs;

    public EqProfiles(Context context) {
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

    public Profile load(String name) {
        if (name == null) return null;
        try {
            JSONObject all = new JSONObject(prefs.getString(KEY, "{}"));
            JSONObject item = all.optJSONObject(name);
            if (item == null) return null;
            List<ParametricEq.Band> bands =
                    ParametricEq.fromJson(item.optString("bands", "[]"));
            return new Profile(bands, (float) item.optDouble("preamp", 0));
        } catch (Exception e) {
            return null;
        }
    }

    public void save(String name, List<ParametricEq.Band> bands, float preampDb) {
        if (name == null || name.trim().isEmpty()) return;
        try {
            JSONObject all = new JSONObject(prefs.getString(KEY, "{}"));
            JSONObject item = new JSONObject();
            item.put("preamp", preampDb);
            item.put("bands", new JSONArray(ParametricEq.toJson(bands)));
            all.put(name, item);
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
}
