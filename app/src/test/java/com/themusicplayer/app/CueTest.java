package com.themusicplayer.app;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class CueTest {
    private static final String SHEET = ""
            + "PERFORMER \"Album Artist\"\n"
            + "TITLE \"The Album\"\n"
            + "REM DATE 1999\n"
            + "FILE \"album.flac\" WAVE\n"
            + "  TRACK 01 AUDIO\n"
            + "    TITLE \"Opening Track\"\n"
            + "    PERFORMER \"Guest One\"\n"
            + "    INDEX 01 00:00:00\n"
            + "  TRACK 02 AUDIO\n"
            + "    TITLE \"Second Track\"\n"
            + "    INDEX 01 00:10:37\n"
            + "  TRACK 03 AUDIO\n"
            + "    TITLE \"Finale\"\n"
            + "    INDEX 01 01:02:05\n";

    @Test public void parsesDiscAndTracks() {
        Cue.Sheet sheet = Cue.parse(SHEET);
        assertEquals("album.flac", sheet.file);
        assertEquals("The Album", sheet.album);
        assertEquals("Album Artist", sheet.performer);
        assertEquals(1999, sheet.year);
        assertEquals(3, sheet.tracks.size());

        assertEquals(1, sheet.tracks.get(0).number);
        assertEquals("Opening Track", sheet.tracks.get(0).title);
        assertEquals("Guest One", sheet.tracks.get(0).performer);
        assertEquals(0, sheet.tracks.get(0).startMs);

        assertEquals("Second Track", sheet.tracks.get(1).title);
        assertEquals(10000 + 37 * 1000 / 75, sheet.tracks.get(1).startMs);

        assertEquals("Finale", sheet.tracks.get(2).title);
        assertEquals(62000 + 5 * 1000 / 75, sheet.tracks.get(2).startMs);
    }

    @Test public void missingIndexStaysUnset() {
        Cue.Sheet sheet = Cue.parse("TRACK 01 AUDIO\n  TITLE \"No index\"\n");
        assertEquals(1, sheet.tracks.size());
        assertEquals(-1, sheet.tracks.get(0).startMs);
    }

    @Test public void acceptsMmSsAndBareSeconds() {
        assertEquals(90000, Cue.timeMs("1:30"));
        assertEquals(45000, Cue.timeMs("45"));
        assertEquals(-1, Cue.timeMs("nonsense"));
    }

    @Test public void titleWithoutTrackIsDiscTitle() {
        Cue.Sheet sheet = Cue.parse("TITLE \"Disc Only\"\nTRACK 01 AUDIO\nINDEX 01 00:00:00\n");
        assertEquals("Disc Only", sheet.album);
        assertNull(sheet.tracks.get(0).title);
    }
}
