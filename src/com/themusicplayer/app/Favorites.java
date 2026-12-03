package com.themusicplayer.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Persistent set of favourite tracks, stored by path so it survives rescans. */
public final class Favorites {
    private static final String PREFS = "tmp_favorites";
    private static final String KEY = "paths";

    private final SharedPreferences prefs;
    private final Set<String> paths = new LinkedHashSet<>();
    private long version;

    public Favorites(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        read();
    }

    private void read() {
        paths.clear();
        String raw = prefs.getString(KEY, "");
        if (raw == null) return;
        for (String line : raw.split("\n")) {
            String path = line.trim();
            if (!path.isEmpty()) paths.add(path);
        }
    }

    private void write() {
        StringBuilder sb = new StringBuilder();
        for (String path : paths) sb.append(path).append('\n');
        prefs.edit().putString(KEY, sb.toString()).apply();
        version++;
    }

    public boolean contains(String path) {
        return path != null && paths.contains(path);
    }

    public void add(String path) {
        if (path == null || path.isEmpty()) return;
        if (paths.add(path)) write();
    }

    public void remove(String path) {
        if (path != null && paths.remove(path)) write();
    }

    public void toggle(String path) {
        if (contains(path)) remove(path);
        else add(path);
    }

    public void addAll(Collection<String> values) {
        if (values == null) return;
        boolean changed = false;
        for (String value : values) {
            if (value != null && !value.isEmpty() && paths.add(value)) changed = true;
        }
        if (changed) write();
    }

    public List<String> paths() {
        return new ArrayList<>(paths);
    }

    public long version() {
        return version;
    }
}
