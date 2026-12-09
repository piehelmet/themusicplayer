package com.themusicplayer.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Minimal CUE sheet parser for single-file albums. */
public final class Cue {
    public static final class Track {
        public int number;
        public String title;
        public String performer;
        public long startMs = -1;
        public long endMs = -1;
    }

    public static final class Sheet {
        public String file;
        public String album;
        public String performer;
        public int year;
        public final List<Track> tracks = new ArrayList<>();
    }

    private Cue() {}

    public static Sheet parse(String text) {
        Sheet sheet = new Sheet();
        Track current = null;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String upper = line.toUpperCase(Locale.ROOT);
            if (upper.startsWith("REM")) {
                if (upper.startsWith("REM DATE")) {
                    int year = yearOf(line.substring(8).trim());
                    if (year > 0) sheet.year = year;
                }
                continue;
            }
            if (upper.startsWith("FILE ")) {
                if (sheet.file == null) sheet.file = unquote(line.substring(5).trim());
            } else if (upper.startsWith("TRACK ")) {
                current = new Track();
                String[] parts = line.split("\\s+");
                if (parts.length > 1) {
                    try { current.number = Integer.parseInt(parts[1]); }
                    catch (NumberFormatException ignored) {}
                }
                sheet.tracks.add(current);
            } else if (upper.startsWith("TITLE ")) {
                String value = unquote(line.substring(6).trim());
                if (current != null) {
                    if (current.title == null) current.title = value;
                } else if (sheet.album == null) {
                    sheet.album = value;
                }
            } else if (upper.startsWith("PERFORMER ")) {
                String value = unquote(line.substring(10).trim());
                if (current != null) current.performer = value;
                else if (sheet.performer == null) sheet.performer = value;
            } else if (upper.startsWith("INDEX 01")) {
                if (current != null && current.startMs < 0) {
                    current.startMs = timeMs(line.substring(8).trim());
                }
            }
        }
        return sheet;
    }

    /** mm:ss:ff (75 frames per second) or mm:ss. */
    static long timeMs(String value) {
        String[] parts = value.split(":");
        try {
            if (parts.length >= 3) {
                long minutes = Long.parseLong(parts[0].trim());
                long seconds = Long.parseLong(parts[1].trim());
                long frames = Long.parseLong(parts[2].trim());
                return (minutes * 60 + seconds) * 1000 + frames * 1000 / 75;
            }
            if (parts.length == 2) {
                return (Long.parseLong(parts[0].trim()) * 60
                        + Long.parseLong(parts[1].trim())) * 1000;
            }
            return Long.parseLong(parts[0].trim()) * 1000;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String unquote(String value) {
        String v = value.trim();
        if (v.startsWith("\"")) {
            int end = v.indexOf('"', 1);
            if (end > 0) return v.substring(1, end);
        }
        int space = v.indexOf(' ');
        return space > 0 ? v.substring(0, space) : v;
    }

    private static int yearOf(String value) {
        for (int i = 0; i + 3 < value.length(); i++) {
            if (Character.isDigit(value.charAt(i))
                    && Character.isDigit(value.charAt(i + 1))
                    && Character.isDigit(value.charAt(i + 2))
                    && Character.isDigit(value.charAt(i + 3))) {
                int year = Integer.parseInt(value.substring(i, i + 4));
                if (year >= 1900 && year <= 2100) return year;
            }
        }
        return 0;
    }
}
