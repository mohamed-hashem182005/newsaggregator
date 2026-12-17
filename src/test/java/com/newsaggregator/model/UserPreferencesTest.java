package com.newsaggregator.model;

import com.newsaggregator.config.ThemeMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserPreferencesTest {

    @Test
    @DisplayName("defaults are light, English, US and unprejudiced")
    void defaults() {
        UserPreferences prefs = UserPreferences.defaults();

        assertEquals(ThemeMode.LIGHT, prefs.theme());
        assertEquals("en", prefs.language());
        assertEquals("us", prefs.country());
        assertTrue(prefs.preferredCategories().isEmpty());
        assertTrue(prefs.preferredSources().isEmpty());
        assertFalse(prefs.hasCategoryPreferences());
        assertFalse(prefs.hasSourcePreferences());
    }

    @Test
    @DisplayName("nulls degrade to defaults instead of blowing up")
    void nullsDegradeToDefaults() {
        UserPreferences prefs = new UserPreferences(null, null, null, null, null);

        assertEquals(ThemeMode.LIGHT, prefs.theme());
        assertEquals("en", prefs.language());
        assertEquals("us", prefs.country());
        assertTrue(prefs.preferredCategories().isEmpty());
        assertTrue(prefs.preferredSources().isEmpty());
    }

    @Test
    @DisplayName("invalid language or country codes are rejected")
    void rejectsBadCodes() {
        assertThrows(IllegalArgumentException.class,
                () -> UserPreferences.defaults().withLanguage("english"));
        assertThrows(IllegalArgumentException.class,
                () -> UserPreferences.defaults().withCountry("usa"));
    }

    @Test
    @DisplayName("the preference sets cannot be mutated through the accessor")
    void setsAreImmutable() {
        UserPreferences prefs = UserPreferences.defaults()
                .withCategories(Set.of(NewsCategory.SCIENCE));

        assertThrows(UnsupportedOperationException.class,
                () -> prefs.preferredCategories().add(NewsCategory.SPORTS));
    }

    @Test
    @DisplayName("mutating the collection handed in does not change the preference")
    void defensiveCopyOnConstruction() {
        List<NewsCategory> mutable = new ArrayList<>();
        mutable.add(NewsCategory.SCIENCE);

        UserPreferences prefs = UserPreferences.defaults().withCategories(mutable);
        mutable.add(NewsCategory.SPORTS);

        assertEquals(Set.of(NewsCategory.SCIENCE), prefs.preferredCategories());
    }

    @Test
    @DisplayName("toggling a category adds then removes it")
    void toggleCategory() {
        UserPreferences added = UserPreferences.defaults().toggleCategory(NewsCategory.TECHNOLOGY);
        assertTrue(added.prefers(NewsCategory.TECHNOLOGY));
        assertTrue(added.hasCategoryPreferences());

        UserPreferences removed = added.toggleCategory(NewsCategory.TECHNOLOGY);
        assertFalse(removed.prefers(NewsCategory.TECHNOLOGY));
        assertTrue(removed.preferredCategories().isEmpty());
    }

    @Test
    @DisplayName("source names de-duplicate case-insensitively but keep their spelling")
    void sourcesDeduplicate() {
        Set<String> sources = new LinkedHashSet<>(List.of("BBC News", "bbc news", "The Guardian", "  "));

        UserPreferences prefs = UserPreferences.defaults().withSources(sources);

        assertEquals(2, prefs.preferredSources().size());
        assertTrue(prefs.preferredSources().contains("BBC News"));
        assertTrue(prefs.prefersSource("bbc news"));
        assertTrue(prefs.prefersSource("  THE GUARDIAN "));
        assertFalse(prefs.prefersSource("Reuters"));
        assertFalse(prefs.prefersSource(null));
    }

    @Test
    @DisplayName("adding and removing a source is case-insensitive on removal")
    void removeSourceIgnoresCase() {
        UserPreferences prefs = UserPreferences.defaults().addSource("The Guardian");

        assertEquals(Set.of("The Guardian"), prefs.preferredSources());
        assertTrue(prefs.removeSource("the guardian").preferredSources().isEmpty());
    }

    @Test
    @DisplayName("equality ignores the iteration order of the sets")
    void equalityIgnoresSetOrder() {
        Set<NewsCategory> first = new LinkedHashSet<>(List.of(NewsCategory.SCIENCE, NewsCategory.SPORTS));
        Set<NewsCategory> second = new LinkedHashSet<>(List.of(NewsCategory.SPORTS, NewsCategory.SCIENCE));

        assertEquals(
                UserPreferences.defaults().withCategories(first),
                UserPreferences.defaults().withCategories(second));
    }

    @Test
    @DisplayName("changing the theme does not disturb anything else")
    void withThemeKeepsOtherFields() {
        UserPreferences prefs = UserPreferences.defaults()
                .withLanguage("de")
                .withCountry("de")
                .toggleCategory(NewsCategory.WORLD);

        UserPreferences dark = prefs.withTheme(ThemeMode.DARK);

        assertEquals(ThemeMode.DARK, dark.theme());
        assertEquals("de", dark.language());
        assertEquals("de", dark.country());
        assertEquals(Set.of(NewsCategory.WORLD), dark.preferredCategories());
        assertNotEquals(prefs, dark);
    }
}
