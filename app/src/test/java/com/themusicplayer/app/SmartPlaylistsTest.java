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
