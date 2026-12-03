package com.themusicplayer.app;

import java.util.ArrayList;
import java.util.List;

/** Minimal M3U/M3U8 writer and M3U/PLS reader for playlist interchange. */
public final class M3u {
    private M3u() {}

    public static String write(List<Song> songs) {
        StringBuilder sb = new StringBuilder("#EXTM3U\n");
        if (songs == null) return sb.toString();
        for (Song s : songs) {
            if (s == null || s.path == null || s.path.isEmpty()) continue;
            String artist = clean(s.artist);
            String title = clean(s.title);
            if (title.isEmpty()) title = clean(s.fileName);
            sb.append("#EXTINF:").append(Math.max(0, s.durationMs / 1000)).append(',');
            if (!artist.isEmpty()) sb.append(artist).append(" - ");
            sb.append(title).append('\n');
            sb.append(s.path).append('\n');
        }
        return sb.toString();
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replace('\r', ' ').replace('\n', ' ').trim();
    }

    public static List<Song> parse(String text, List<Song> library) {
        List<Song> out = new ArrayList<>();
        if (text == null || text.trim().isEmpty() || library == null) return out;
        String body = text.replace("\r\n", "\n").replace('\r', '\n');
        String lower = body.toLowerCase();
        boolean pls = lower.contains("[playlist]") || lower.matches("(?s).*file\\d+=.*");
        List<String> refs = new ArrayList<>();
        if (pls) {
            for (String line : body.split("\n")) {
                String t = line.trim();
                int eq = t.indexOf('=');
                if (eq <= 0) continue;
                if (t.substring(0, eq).trim().toLowerCase().startsWith("file"))
                    refs.add(t.substring(eq + 1).trim());
            }
        } else {
            for (String line : body.split("\n")) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                refs.add(t);
            }
        }
        for (String ref : refs) {
            String path = ref;
            if (path.startsWith("file://")) {
                try { path = java.net.URI.create(path).getPath(); } catch (Exception ignored) {}
            }
            Song match = Library.findByPathOrName(library, path);
            if (match != null && !out.contains(match)) out.add(match);
        }
        return out;
    }
}
