package com.themusicplayer.app;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds .cue sheets in the user-selected SAF music folder and turns each
 * single-file album into virtual tracks with clip ranges.
 */
public final class CueLibrary {
    private static final int MAX_CUES = 100;
    private static final int MAX_DEPTH = 8;
    private static final int MAX_DIRS = 800;
    private static final long MAX_CUE_BYTES = 1024 * 1024;

    private CueLibrary() {}

    public static List<Song> expand(Context context, Uri tree, List<Song> songs) {
        if (tree == null || songs == null || songs.isEmpty()) return songs;
        List<String> cues = new ArrayList<>();
        try {
            walk(context, tree, DocumentsContract.getTreeDocumentId(tree), 0, cues, new int[]{0});
        } catch (Exception ignored) {}
        if (cues.isEmpty()) return songs;

        Map<String, Song> byFolderFile = new HashMap<>();
        for (Song song : songs) {
            byFolderFile.put(folderKey(song.folder, song.fileName), song);
        }

        List<Song> virtualTracks = new ArrayList<>();
        Set<String> covered = new HashSet<>();
        for (String docId : cues) {
            try {
                Cue.Sheet sheet = Cue.parse(read(context, tree, docId));
                String cuePath = docPath(docId);
                if (cuePath == null) continue;
                File cueFile = new File(cuePath);
                String folder = cueFile.getParent();
                Song audio = findAudio(songs, byFolderFile, folder, sheet.file, cueFile);
                if (audio == null || audio.durationMs <= 1000) continue;
                if (covered.contains(audio.path)) continue;
                List<Song> tracks = buildTracks(sheet, audio, cueFile, folder);
                if (tracks.isEmpty()) continue;
                virtualTracks.addAll(tracks);
                covered.add(audio.path);
            } catch (Exception ignored) {}
        }
        if (virtualTracks.isEmpty()) return songs;

        List<Song> out = new ArrayList<>(songs.size() + virtualTracks.size());
        for (Song song : songs) {
            if (!covered.contains(song.path)) out.add(song);
        }
        out.addAll(virtualTracks);
        return out;
    }

    private static List<Song> buildTracks(Cue.Sheet sheet, Song audio, File cueFile, String folder) {
        List<Song> out = new ArrayList<>();
        List<Cue.Track> source = sheet.tracks;
        String album = firstNonEmpty(sheet.album, audio.album, stripCue(cueFile.getName()));
        String albumArtist = firstNonEmpty(sheet.performer, audio.albumArtistLabel(), audio.artist);
        int year = sheet.year > 0 ? sheet.year : audio.year;
        for (int i = 0; i < source.size(); i++) {
            Cue.Track track = source.get(i);
            if (track.startMs < 0) continue;
            long start = track.startMs;
            if (start >= audio.durationMs - 1000) continue;
            long end = audio.durationMs;
            for (int j = i + 1; j < source.size(); j++) {
                if (source.get(j).startMs > start) { end = source.get(j).startMs; break; }
            }
            end = Math.min(end, audio.durationMs);
            if (end - start < 1000) continue;
            String title = firstNonEmpty(track.title, "Track " + (track.number > 0 ? track.number : i + 1));
            String artist = firstNonEmpty(track.performer, sheet.performer, audio.artist);
            int number = track.number > 0 ? track.number : i + 1;
            String key = "cue:" + audio.path + "#" + start + "-" + end;
            out.add(new Song(
                    cueId(audio.path, start),
                    title, artist, album, albumArtist, audio.path,
                    end - start, number, 1, year, audio.dateAddedMs,
                    start, end, key,
                    audio.format, audio.bitrateKbps, audio.sampleRateHz));
        }
        return out;
    }

    private static Song findAudio(List<Song> songs, Map<String, Song> byFolderFile,
                                  String folder, String file, File cueFile) {
        if (file != null && !file.trim().isEmpty()) {
            String base = new File(file.trim()).getName();
            Song hit = byFolderFile.get(folderKey(folder, base));
            if (hit != null) return hit;
            for (Song song : songs) {
                if (song.fileName != null && song.fileName.equalsIgnoreCase(base)) return song;
            }
        }
        String stem = stripCue(cueFile.getName());
        for (String extension : new String[]{".flac", ".wav", ".mp3", ".ape", ".m4a", ".ogg", ".opus"}) {
            Song hit = byFolderFile.get(folderKey(folder, stem + extension));
            if (hit != null) return hit;
        }
        return null;
    }

    private static void walk(Context context, Uri tree, String parentId, int depth,
                             List<String> out, int[] dirs) {
        if (depth > MAX_DEPTH || out.size() >= MAX_CUES || dirs[0] >= MAX_DIRS) return;
        dirs[0]++;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        String[] projection = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
        };
        try (Cursor cursor = context.getContentResolver()
                .query(children, projection, null, null, null)) {
            if (cursor == null) return;
            while (cursor.moveToNext()) {
                String id = cursor.getString(0);
                String name = cursor.getString(1);
                String mime = cursor.getString(2);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    walk(context, tree, id, depth + 1, out, dirs);
                } else if (name != null
                        && name.toLowerCase(Locale.ROOT).endsWith(".cue")) {
                    out.add(id);
                }
                if (out.size() >= MAX_CUES) return;
            }
        } catch (Exception ignored) {}
    }

    private static String read(Context context, Uri tree, String docId) throws Exception {
        Uri uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId);
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) return "";
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) > 0) {
                total += read;
                if (total > MAX_CUE_BYTES) break;
                out.write(buffer, 0, read);
            }
            byte[] bytes = out.toByteArray();
            String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            if (text.indexOf('\uFFFD') >= 0) {
                text = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
            }
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            return text;
        }
    }

    private static String docPath(String docId) {
        try {
            String[] parts = docId.split(":", 2);
            String volume = parts[0];
            String relative = parts.length > 1 ? parts[1] : "";
            String root = "primary".equals(volume)
                    ? Environment.getExternalStorageDirectory().getAbsolutePath()
                    : "/storage/" + volume;
            return root + (relative.isEmpty() ? "" : "/" + relative);
        } catch (Exception e) {
            return null;
        }
    }

    private static String folderKey(String folder, String file) {
        String f = folder == null ? "" : folder.replace('\\', '/');
        String n = file == null ? "" : file;
        return f.toLowerCase(Locale.ROOT) + "/" + n.toLowerCase(Locale.ROOT);
    }

    private static String stripCue(String name) {
        return name == null ? "" : name.replaceAll("(?i)\\.cue$", "");
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) return value;
        }
        return "";
    }

    /** Stable negative id: multiple virtual tracks share the MediaStore audio id. */
    private static long cueId(String path, long start) {
        long hash = 1125899906842597L;
        String key = path + "#" + start;
        for (int i = 0; i < key.length(); i++) hash = 31 * hash + key.charAt(i);
        long magnitude = hash == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(hash);
        return -(magnitude == 0 ? 1 : magnitude);
    }
}
