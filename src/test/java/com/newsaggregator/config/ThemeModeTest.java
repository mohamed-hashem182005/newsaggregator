package com.newsaggregator.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class ThemeModeTest {

    @Test
    @DisplayName("opposite() flips between light and dark")
    void oppositeFlips() {
        assertEquals(ThemeMode.DARK, ThemeMode.LIGHT.opposite());
        assertEquals(ThemeMode.LIGHT, ThemeMode.DARK.opposite());
        assertNotSame(ThemeMode.LIGHT, ThemeMode.LIGHT.opposite());
    }

    @ParameterizedTest(name = "fromName(\"{0}\") -> {1}")
    @CsvSource({
            "LIGHT, LIGHT",
            "light, LIGHT",
            "  Dark  , DARK",
            "DARK, DARK"
    })
    @DisplayName("fromName() is case and whitespace tolerant")
    void fromNameIsTolerant(String raw, ThemeMode expected) {
        assertEquals(expected, ThemeMode.fromName(raw));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "sepia", "AUTO"})
    @DisplayName("unknown theme names fall back to light")
    void fromNameFallsBackToLight(String raw) {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromName(raw));
    }

    @ParameterizedTest
    @ValueSource(strings = {"LIGHT", "DARK"})
    @DisplayName("every theme stylesheet actually exists on the classpath")
    void stylesheetIsPackaged(String name) {
        ThemeMode mode = ThemeMode.valueOf(name);
        assertNotNull(ThemeMode.class.getResource(mode.stylesheet()),
                "Missing stylesheet " + mode.stylesheet());
    }

    @Test
    @DisplayName("display names are human readable")
    void displayNames() {
        assertEquals("Light", ThemeMode.LIGHT.displayName());
        assertEquals("Dark", ThemeMode.DARK.displayName());
    }
}
