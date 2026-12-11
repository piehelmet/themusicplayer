package com.themusicplayer.app;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SmartPlaylistsTest {
    private static Song song() {
        return new Song(1L, "01 - Amber", "Test Artist", "Test Album",
                "/storage/emulated/0/Music/Test Album/01 - Amber.wav", 30000L);
    }

    private static Song richSong() {
        return new Song(2L, "Lossless", "Test Artist", "Test Album", "Album Owner",
                "/storage/emulated/0/Music/Test Album/lossless.flac", 300000L,
                1, 1, 2020, 0L, -1, -1, null, "FLAC", 900, 44100);
    }

    @Test public void textContainsAndEquals() {
        assertTrue(SmartPlaylists.matches(song(),
                new SmartPlaylists.Rule("title", "contains", "amber"), false, 0));
        assertTrue(SmartPlaylists.matches(song(),
                new SmartPlaylists.Rule("artist", "equals", "test artist"), false, 0));
        assertFalse(SmartPlaylists.matches(song(),
                new SmartPlaylists.Rule("album", "equals", "Other"), false, 0));
    }

    @Test public void numericRules() {
        Song s = song();
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("duration", "atMost", "1"), false, 0));
        assertFalse(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("duration", "atLeast", "2"), false, 0));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("year", "equals", "0"), false, 0));
    }

    @Test public void favouriteAndPlayedRules() {
        Song s = song();
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("favorite", "is", "true"), true, 0));
        assertFalse(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("favorite", "is", "true"), false, 0));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("played", "is", "true"), false, 3));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("played", "isNot", "true"), false, 0));
    }

    @Test public void rulesAreAnded() {
        Song s = song();
        assertTrue(SmartPlaylists.matches(s, Arrays.asList(
                new SmartPlaylists.Rule("title", "contains", "amber"),
                new SmartPlaylists.Rule("artist", "contains", "test")), false, 0));
        assertFalse(SmartPlaylists.matches(s, Arrays.asList(
                new SmartPlaylists.Rule("title", "contains", "amber"),
                new SmartPlaylists.Rule("artist", "contains", "nope")), false, 0));
    }

    @Test public void formatBitrateAndSampleRateRules() {
        Song s = richSong();
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("format", "equals", "flac"), false, 0));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("bitrate", "atLeast", "800"), false, 0));
        assertFalse(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("bitrate", "atMost", "320"), false, 0));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("sampleRate", "atLeast", "44.1"), false, 0));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("sampleRate", "equals", "44.1"), false, 0));
        assertFalse(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("sampleRate", "atLeast", "96"), false, 0));
    }

    @Test public void playCountAndLastPlayedRules() {
        Song s = song();
        long tenDaysAgo = System.currentTimeMillis() - 10L * 86400000L;
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("playCount", "atLeast", "3"),
                false, 3, tenDaysAgo));
        assertFalse(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("playCount", "atLeast", "5"),
                false, 3, tenDaysAgo));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("lastPlayed", "within", "30"),
                false, 1, tenDaysAgo));
        assertFalse(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("lastPlayed", "notWithin", "30"),
                false, 1, tenDaysAgo));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("lastPlayed", "notWithin", "5"),
                false, 1, tenDaysAgo));
        assertTrue(SmartPlaylists.matches(s,
                new SmartPlaylists.Rule("lastPlayed", "notWithin", "30"), false, 0, 0L));
    }

    @Test public void albumArtistRule() {
        assertTrue(SmartPlaylists.matches(richSong(),
                new SmartPlaylists.Rule("albumArtist", "contains", "owner"), false, 0));
        assertFalse(SmartPlaylists.matches(richSong(),
                new SmartPlaylists.Rule("albumArtist", "equals", "someone else"), false, 0));
    }

    @Test public void emptyRuleListMatchesNothing() {
        assertFalse(SmartPlaylists.matches(song(), Collections.emptyList(), false, 0));
    }

    @Test public void descriptionsReadNaturally() {
        assertTrue(new SmartPlaylists.Rule("year", "atLeast", "1990")
                .describe().contains("1990"));
        assertTrue(new SmartPlaylists.Rule("played", "isNot", "true")
                .describe().contains("Never"));
    }
}
