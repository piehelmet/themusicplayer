package com.themusicplayer.app;

import java.io.File;
import java.util.Locale;

/** A single audio item from the device library. */
public class Song {
    public final long id;
    public final String title;
    public final String artist;
    public final String album;
    public final String albumArtist;
    public final String path;
    public final long durationMs;
    public final int track;
    public final int disc;
    public final int year;
    public final long dateAddedMs;
    public final String folder;
    public final String fileName;
    public final String searchKey;
    public final String albumKey;
    public final String artistKey;

    /** Compact constructor used by history/session restore and file intents. */
    public Song(long id, String title, String artist, String album, String path, long durationMs) {
        this(id, title, artist, album, null, path, durationMs, 0, 0, 0, 0L);
    }

    public Song(long id, String title, String artist, String album, String albumArtist,
                String path, long durationMs, int track, int disc, int year, long dateAddedMs) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.albumArtist = albumArtist;
        this.path = path;
        this.durationMs = durationMs;
        this.track = track;
        this.disc = disc;
        this.year = year;
        this.dateAddedMs = dateAddedMs;
        File f = new File(path == null ? "" : path);
        this.fileName = f.getName();
        this.folder = f.getParent() == null ? "/" : f.getParent();
        this.searchKey = (value(title) + " " + value(artist) + " " + value(album)
                + " " + value(albumArtist) + " " + fileName + " " + folder)
                .toLowerCase(Locale.ROOT);
        this.artistKey = norm(artist);
        // Album artist keeps compilations together and stops a guest artist from
        // splitting the album into several one-track albums.
        String albumOwner = value(albumArtist).trim().isEmpty() ? artist : albumArtist;
        this.albumKey = norm(album) + "|" + norm(albumOwner);
    }

    private static String value(String s) { return s == null ? "" : s; }

    private static String norm(String s) {
        String v = value(s).trim();
        return v.isEmpty() ? "<unknown>" : v.toLowerCase(Locale.ROOT);
    }

    /** Album artist when tagged, otherwise the track artist. */
    public String albumArtistLabel() {
        String a = value(albumArtist).trim();
        return a.isEmpty() ? value(artist).trim() : a;
    }

    /** "disc-track" for tagged multi-disc albums, otherwise just the track number. */
    public String trackLabel() {
        if (disc > 0 && track > 0) return disc + "-" + track;
        if (track > 0) return String.valueOf(track);
        return "";
    }

    public String label() {
        String t = (title == null || title.trim().isEmpty()) ? fileName : title;
        String a = (artist == null || artist.trim().isEmpty()) ? "<unknown artist>" : artist;
        return t + "  -  " + a;
    }

    @Override
    public String toString() {
        return label();
    }
}
