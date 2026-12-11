package com.themusicplayer.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

/** Home-screen widget: current artwork, track and transport controls. */
public class MusicWidget extends AppWidgetProvider {
    private static final int FALLBACK_ACCENT = 0xFF22D3EE;
    private static final java.util.concurrent.ExecutorService ART_LOADER =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private static Bitmap lastArt;

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Song song = sessionSong(context);
        String title = song == null ? "The music player" : song.title;
        String sub = song == null ? "Tap to play" : song.artist;
        // Never decode artwork in the widget broadcast; use the last cover, then refresh.
        for (int id : ids)
            update(context, manager, id, title, sub, false, cachedArt(), FALLBACK_ACCENT);
        if (song != null) loadArt(context, song, title, sub, false, FALLBACK_ACCENT);
    }

    /** Posts the text update now and the artwork once it has been decoded. */
    static void refreshAsync(Context context, Song song, String title, String sub,
                             boolean playing, int accent) {
        refresh(context, title, sub, playing, cachedArt(), accent);
        if (song != null) loadArt(context, song, title, sub, playing, accent);
    }

    private static void loadArt(Context context, Song song, String title, String sub,
                                boolean playing, int accent) {
        final Context app = context.getApplicationContext();
        ART_LOADER.execute(() -> {
            Bitmap art = artwork(app, song);
            if (art == null) return;
            Bitmap small = Bitmap.createScaledBitmap(art, 128, 128, true);
            synchronized (MusicWidget.class) { lastArt = small; }
            refresh(app, title, sub, playing, small, accent);
        });
    }

    private static Bitmap cachedArt() {
        synchronized (MusicWidget.class) { return lastArt; }
    }

    static void refresh(Context context, String title, String sub, boolean playing,
                        Bitmap art, int accent) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, MusicWidget.class));
        if (ids == null || ids.length == 0) return;
        for (int id : ids) update(context, manager, id, title, sub, playing, art, accent);
    }

    /** Avoids doing RemoteViews work on devices with no widget placed. */
    static boolean hasWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, MusicWidget.class));
        return ids != null && ids.length > 0;
    }

    private static void update(Context c, AppWidgetManager manager, int id,
                               String title, String sub, boolean playing,
                               Bitmap art, int accent) {
        RemoteViews views = new RemoteViews(c.getPackageName(), R.layout.widget);
        views.setTextViewText(R.id.widget_title, title == null || title.isEmpty()
                ? "The music player" : title);
        views.setTextViewText(R.id.widget_sub, sub == null || sub.isEmpty()
                ? "Tap to play" : sub);
        views.setTextViewText(R.id.widget_toggle, playing ? "\u275A\u275A" : "\u25B6");
        views.setTextColor(R.id.widget_toggle, accent == 0 ? FALLBACK_ACCENT : accent);
        if (art != null) {
            try {
                Bitmap scaled = Bitmap.createScaledBitmap(art, 128, 128, true);
                views.setImageViewBitmap(R.id.widget_art, scaled);
            } catch (Exception e) {
                views.setImageViewResource(R.id.widget_art, R.drawable.ic_note);
            }
        } else {
            views.setImageViewResource(R.id.widget_art, R.drawable.ic_note);
        }
        views.setContentDescription(R.id.widget_root,
                title == null ? "Music player widget" : title + " — " + sub);

        int flag = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(c, 1,
                new Intent(c, MainActivity.class), flag);
        views.setOnClickPendingIntent(R.id.widget_root, open);
        views.setOnClickPendingIntent(R.id.widget_art, open);
        views.setOnClickPendingIntent(R.id.widget_title, open);
        views.setOnClickPendingIntent(R.id.widget_sub, open);
        views.setOnClickPendingIntent(R.id.widget_prev, pi(c, MusicService.ACTION_PREV, 2));
        views.setOnClickPendingIntent(R.id.widget_toggle, pi(c, MusicService.ACTION_TOGGLE, 3));
        views.setOnClickPendingIntent(R.id.widget_next, pi(c, MusicService.ACTION_NEXT, 4));
        manager.updateAppWidget(id, views);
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
}
