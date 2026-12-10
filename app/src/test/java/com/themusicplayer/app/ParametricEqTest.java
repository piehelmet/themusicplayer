package com.themusicplayer.app;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ParametricEqTest {
    private static final String AUTOEQ = ""
            + "Preamp: -6.8 dB\n"
            + "Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70\n"
            + "Filter 2: ON PK Fc 220 Hz Gain -2.2 dB Q 1.40\n"
            + "Filter 3: ON PK Fc 3200 Hz Gain 3.1 dB Q 2.00\n"
            + "Filter 4: ON HSC Fc 10000 Hz Gain -1.5 dB Q 0.70\n"
            + "Filter 5: OFF PK Fc 500 Hz Gain 9.0 dB Q 1.0\n";

    @Test public void parsesAutoEqProfile() {
        ParametricEq.Profile profile = ParametricEq.parseAutoEq(AUTOEQ);
        assertTrue(profile.hasPreamp);
        assertEquals(-6.8f, profile.preampDb, 0.001f);
        assertEquals(4, profile.bands.size());

        assertEquals(ParametricEq.LOW_SHELF, profile.bands.get(0).type);
        assertEquals(105f, profile.bands.get(0).freq, 0.1f);
        assertEquals(5.5f, profile.bands.get(0).gainDb, 0.01f);

        assertEquals(ParametricEq.PEAKING, profile.bands.get(1).type);
        assertEquals(-2.2f, profile.bands.get(1).gainDb, 0.01f);

        assertEquals(ParametricEq.HIGH_SHELF, profile.bands.get(3).type);
        assertEquals(10000f, profile.bands.get(3).freq, 1f);
    }

    @Test public void jsonRoundTrip() {
        ParametricEq.Profile profile = ParametricEq.parseAutoEq(AUTOEQ);
        List<ParametricEq.Band> restored = ParametricEq.fromJson(
                ParametricEq.toJson(profile.bands));
        assertEquals(profile.bands.size(), restored.size());
        assertEquals(profile.bands.get(2).freq, restored.get(2).freq, 0.1f);
        assertEquals(profile.bands.get(2).gainDb, restored.get(2).gainDb, 0.01f);
    }

    @Test public void clampsValuesAndDefaults() {
        ParametricEq.Band band = new ParametricEq.Band("PK", 5f, 90f, 0f);
        assertEquals(20f, band.freq, 0.01f);
        assertEquals(24f, band.gainDb, 0.01f);
        assertEquals(0.707f, band.q, 0.001f);
    }

    @Test public void ignoresLinesWithoutFilters() {
        ParametricEq.Profile profile = ParametricEq.parseAutoEq(
                "Preamp: -3 dB\nNo filters here.\n");
        assertTrue(profile.bands.isEmpty());
        assertEquals(-3f, profile.preampDb, 0.01f);
    }

    @Test public void descriptionsAreReadable() {
        ParametricEq.Band band = new ParametricEq.Band(
                ParametricEq.PEAKING, 1000f, 3.5f, 1f);
        assertTrue(band.describe().contains("1.0 kHz"));
        assertTrue(band.describe().contains("+3.5 dB"));
    }
}
