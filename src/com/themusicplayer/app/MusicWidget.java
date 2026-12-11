package com.themusicplayer.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** Home-screen widget: themed card with artwork, progress and transport controls. */
public class MusicWidget extends AppWidgetProvider {
    private static final int FALLBACK_ACCENT = 0xFF22D3EE;
    private static final java.util.concurrent.ExecutorService ART_LOADER =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private static Bitmap lastArt;

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Song song = sessionSong(context);
        String title = song == null ? "The music player" : song.title;
        String sub = song == null ? "Tap to play" : song.artist;
        int position = prefs(context).getInt("session_position", 0);
        int duration = song == null ? 0 : (int) Math.min(Integer.MAX_VALUE, song.durationMs);
        for (int id : ids)
            update(context, manager, id, title, sub, false, cachedArt(),
                    FALLBACK_ACCENT, position, duration);
        if (song != null)
            loadArt(context, song, title, sub, false, FALLBACK_ACCENT, position, duration);
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
                                                    int id, Bundle options) {
        Song song = sessionSong(context);
        String title = song == null ? "The music player" : song.title;
        String sub = song == null ? "Tap to play" : song.artist;
        int position = prefs(context).getInt("session_position", 0);
        int duration = song == null ? 0 : (int) Math.min(Integer.MAX_VALUE, song.durationMs);
        update(context, manager, id, title, sub, false, cachedArt(),
                FALLBACK_ACCENT, position, duration);
        if (song != null)
            loadArt(context, song, title, sub, false, FALLBACK_ACCENT, position, duration);
    }

    /** Posts the text update now and the artwork once it has been decoded. */
    static void refreshAsync(Context context, Song song, String title, String sub,
                             boolean playing, int accent, int position, int duration) {
        refresh(context, title, sub, playing, cachedArt(), accent, position, duration);
        if (song != null) loadArt(context, song, title, sub, playing, accent, position, duration);
    }

    private static void loadArt(Context context, Song song, String title, String sub,
                                boolean playing, int accent, int position, int duration) {
        final Context app = context.getApplicationContext();
        ART_LOADER.execute(() -> {
            Bitmap art = artwork(app, song);
            if (art == null) return;
            // 400px is large enough for a full-bleed card while staying well
            // under the RemoteViews binder limit.
            Bitmap small = Bitmap.createScaledBitmap(art, 400, 400, true);
            synchronized (MusicWidget.class) { lastArt = small; }
            refresh(app, title, sub, playing, small, accent, position, duration);
        });
    }

    static void refresh(Context context, String title, String sub, boolean playing,
                        Bitmap art, int accent, int position, int duration) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, MusicWidget.class));
        if (ids == null || ids.length == 0) return;
        for (int id : ids)
            update(context, manager, id, title, sub, playing, art, accent, position, duration);
    }

    /** Cheap partial update used by the playback tick while music is playing. */
    static void updateProgress(Context context, int position, int duration) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, MusicWidget.class));
        if (ids == null || ids.length == 0) return;
        for (int id : ids) {
            int layout = layoutFor(context, manager, id);
            if (layout == R.layout.widget_compact) continue;
            RemoteViews views = new RemoteViews(context.getPackageName(), layout);
            views.setProgressBar(R.id.widget_progress, 1000, progress(position, duration), false);
            if (layout == R.layout.widget) {
                views.setTextViewText(R.id.widget_elapsed, time(position));
                views.setTextViewText(R.id.widget_duration, time(duration));
            }
            try {
                manager.partiallyUpdateAppWidget(id, views);
            } catch (Exception ignored) {}
        }
    }

    /** Avoids doing RemoteViews work on devices with no widget placed. */
    static boolean hasWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, MusicWidget.class));
        return ids != null && ids.length > 0;
    }

    private static void update(Context c, AppWidgetManager manager, int id,
                               String title, String sub, boolean playing,
                               Bitmap art, int accent, int position, int duration) {
        int layout = layoutFor(c, manager, id);
        RemoteViews views = new RemoteViews(c.getPackageName(), layout);

        int mode = prefs(c).getInt("theme", Theme.OBSIDIAN);
        try { Theme.set(mode); } catch (Exception ignored) {}
        boolean light = Theme.isLight();
        int ink = Theme.textPrimary();
        int subColor = Theme.sub();
        int tint = accent == 0 ? Theme.baseAccent() : accent;

        views.setInt(R.id.widget_root, "setBackgroundResource",
                light ? R.drawable.widget_bg_light : R.drawable.widget_bg);

        // Full-bleed cover: white text over a scrim. Without art the card
        // falls back to the theme colours and a plain panel.
        boolean hasArt = art != null;
        if (hasArt) {
            try {
                views.setImageViewBitmap(R.id.widget_back, art);
            } catch (Exception e) {
                hasArt = false;
            }
        }
        views.setViewVisibility(R.id.widget_back, hasArt ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_scrim, hasArt ? View.VISIBLE : View.GONE);

        int titleColor = hasArt ? 0xFFFFFFFF : ink;
        int bodyColor = hasArt ? 0xE6FFFFFF : subColor;
        views.setTextViewText(R.id.widget_title,
                title == null || title.isEmpty() ? "The music player" : title);
        views.setTextColor(R.id.widget_title, titleColor);
        views.setTextViewText(R.id.widget_sub,
                sub == null || sub.isEmpty() ? "Tap to play" : sub);
        views.setTextColor(R.id.widget_sub, bodyColor);

        views.setImageViewResource(R.id.widget_toggle,
                playing ? R.drawable.ic_widget_pause : R.drawable.ic_widget_play);
        views.setInt(R.id.widget_prev, "setColorFilter", hasArt ? 0xFFFFFFFF : ink);
        views.setInt(R.id.widget_next, "setColorFilter", hasArt ? 0xFFFFFFFF : ink);
        // Match the player: filled accent disc with an on-accent glyph.
        // Background tinting became remotable in Android 12; older hosts get
        // the solid white disc, which stays legible over any cover.
        if (Build.VERSION.SDK_INT >= 31) {
            views.setColorStateList(R.id.widget_toggle, "setBackgroundTintList",
                    ColorStateList.valueOf(tint));
            views.setInt(R.id.widget_toggle, "setColorFilter", Theme.onAccent());
        } else {
            views.setInt(R.id.widget_toggle, "setBackgroundResource",
                    R.drawable.widget_control_solid);
            views.setInt(R.id.widget_toggle, "setColorFilter", 0xE6000000);
        }

        if (layout != R.layout.widget_compact) {
            views.setProgressBar(R.id.widget_progress, 1000, progress(position, duration), false);
        }
        if (layout == R.layout.widget) {
            views.setTextViewText(R.id.widget_elapsed, time(position));
            views.setTextViewText(R.id.widget_duration, time(duration));
            views.setTextColor(R.id.widget_elapsed, bodyColor);
            views.setTextColor(R.id.widget_duration, bodyColor);
        }

        int flag = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(c, 1,
                new Intent(c, MainActivity.class), flag);
        views.setOnClickPendingIntent(R.id.widget_root, open);
        views.setOnClickPendingIntent(R.id.widget_back, open);
        views.setOnClickPendingIntent(R.id.widget_title, open);
        views.setOnClickPendingIntent(R.id.widget_sub, open);
        views.setOnClickPendingIntent(R.id.widget_prev, pi(c, MusicService.ACTION_PREV, 2));
        views.setOnClickPendingIntent(R.id.widget_toggle, pi(c, MusicService.ACTION_TOGGLE, 3));
        views.setOnClickPendingIntent(R.id.widget_next, pi(c, MusicService.ACTION_NEXT, 4));
        manager.updateAppWidget(id, views);
    }

    private static int layoutFor(Context c, AppWidgetManager manager, int id) {
        try {
            Bundle options = manager.getAppWidgetOptions(id);
            int height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
            int width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            if (height > 0 && height < 100) return R.layout.widget_compact;
            if (width > 0 && width < 200) return R.layout.widget_square;
            return R.layout.widget;
        } catch (Exception e) {
            return R.layout.widget;
        }
    }

    private static int progress(int position, int duration) {
        if (duration <= 0) return 0;
        long value = Math.round(1000.0 * position / duration);
        return (int) Math.max(0, Math.min(1000, value));
    }

    private static String time(int ms) {
        int seconds = Math.max(0, ms / 1000);
        int hours = seconds / 3600;
        int minutes = (seconds % 3600) / 60;
        int secs = seconds % 60;
        return hours > 0
                ? String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
                : String.format(Locale.US, "%d:%02d", minutes, secs);
    }

    private static PendingIntent pi(Context c, String action, int requestCode) {
        return PendingIntent.getService(c, requestCode,
                new Intent(c, MusicService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("tmp_settings", Context.MODE_PRIVATE);
    }

    /** Last queue/current item, so a newly placed widget is not blank. */
    private static Song sessionSong(Context c) {
        try {
            JSONArray queue = new JSONArray(prefs(c).getString("session_queue", ""));
            int index = prefs(c).getInt("session_index", 0);
            if (index < 0 || index >= queue.length()) return null;
            JSONObject o = queue.getJSONObject(index);
            String path = o.optString("path", "");
            if (path.isEmpty()) return null;
            return new Song(o.optLong("id", -1L), o.optString("title", ""),
                    o.optString("artist", ""), o.optString("album", ""), path,
                    o.optLong("duration", 0L));
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap artwork(Context c, Song song) {
        try {
            String tree = prefs(c).getString("art_tree_uri", "");
            if (tree != null && !tree.isEmpty()) Art.setTreeUri(Uri.parse(tree));
            return Art.get(c, song);
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap cachedArt() {
        synchronized (MusicWidget.class) { return lastArt; }
    }
}
