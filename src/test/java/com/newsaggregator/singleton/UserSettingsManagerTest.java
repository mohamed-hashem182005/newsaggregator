package com.newsaggregator.singleton;

import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserSettingsManagerTest {

    private UserSettingsManager settings;

    @BeforeEach
    void setUp() {
        UserSettingsManager.resetForTests();
        settings = UserSettingsManager.getInstance();
    }

    @Test
    @DisplayName("getInstance always returns the same manager")
    void singletonIdentity() {
        assertSame(settings, UserSettingsManager.getInstance());
        assertSame(UserSettingsManager.getInstance(), UserSettingsManager.getInstance());
    }

    @Test
    @DisplayName("a freshly started manager holds the defaults")
    void startsFromDefaults() {
        assertEquals(UserPreferences.defaults(), settings.preferences());
        assertEquals(ThemeMode.LIGHT, settings.preferences().theme());
    }

    @Test
    @DisplayName("changing the theme updates state and notifies once")
    void themeChangeNotifies() {
        List<UserPreferences> seen = new ArrayList<>();
        settings.addListener(seen::add);

        settings.setTheme(ThemeMode.DARK);

        assertEquals(ThemeMode.DARK, settings.preferences().theme());
        assertEquals(1, seen.size());
        assertEquals(ThemeMode.DARK, seen.get(0).theme());
    }

    @Test
    @DisplayName("setting the value it already has does not notify")
    void noChangeNoNotification() {
        List<UserPreferences> seen = new ArrayList<>();
        settings.addListener(seen::add);

        settings.setTheme(ThemeMode.LIGHT);

        assertTrue(seen.isEmpty());
    }

    @Test
    @DisplayName("toggleTheme flips and returns")
    void toggleTheme() {
        settings.toggleTheme();
        assertEquals(ThemeMode.DARK, settings.preferences().theme());

        settings.toggleTheme();
        assertEquals(ThemeMode.LIGHT, settings.preferences().theme());
    }

    @Test
    @DisplayName("category preferences accumulate and toggle off again")
    void toggleCategory() {
        settings.toggleCategory(NewsCategory.SCIENCE);
        settings.toggleCategory(NewsCategory.SPORTS);

        assertEquals(2, settings.preferences().preferredCategories().size());
        assertTrue(settings.preferences().prefers(NewsCategory.SCIENCE));

        settings.toggleCategory(NewsCategory.SCIENCE);
        assertEquals(1, settings.preferences().preferredCategories().size());
        assertFalse(settings.preferences().prefers(NewsCategory.SCIENCE));
    }

    @Test
    @DisplayName("sources can be added and removed")
    void addAndRemoveSource() {
        settings.addSource("BBC News");
        assertTrue(settings.preferences().prefersSource("bbc news"));

        settings.removeSource("BBC NEWS");
        assertTrue(settings.preferences().preferredSources().isEmpty());
    }

    @Test
    @DisplayName("invalid values are rejected and leave the state untouched")
    void invalidValueKeepsState() {
        UserPreferences before = settings.preferences();

        assertThrows(IllegalArgumentException.class, () -> settings.setLanguage("english"));
        assertThrows(IllegalArgumentException.class, () -> settings.setCountry("usa"));
        assertThrows(NullPointerException.class, () -> settings.toggleCategory(null));

        assertEquals(before, settings.preferences());
    }

    @Test
    @DisplayName("a broken listener cannot block the others or corrupt the state")
    void listenerFailureIsContained() {
        List<UserPreferences> seen = new ArrayList<>();
        settings.addListener(prefs -> {
            throw new IllegalStateException("boom");
        });
        settings.addListener(seen::add);

        settings.setTheme(ThemeMode.DARK);

        assertEquals(ThemeMode.DARK, settings.preferences().theme());
        assertEquals(1, seen.size());
    }

    @Test
    @DisplayName("removed listeners stop receiving changes")
    void removeListener() {
        List<UserPreferences> seen = new ArrayList<>();
        java.util.function.Consumer<UserPreferences> listener = seen::add;
        settings.addListener(listener);
        settings.removeListener(listener);

        settings.setTheme(ThemeMode.DARK);

        assertTrue(seen.isEmpty());
    }

    @Test
    @DisplayName("restoring persisted preferences notifies observers once")
    void loadNotifies() {
        List<UserPreferences> seen = new ArrayList<>();
        settings.addListener(seen::add);
        UserPreferences restored = UserPreferences.defaults()
                .withTheme(ThemeMode.DARK)
                .withLanguage("de")
                .withCountry("de");

        settings.load(restored);

        assertEquals(restored, settings.preferences());
        assertEquals(1, seen.size());
    }

    @Test
    @DisplayName("loading identical preferences is silent")
    void loadIdenticalIsSilent() {
        List<UserPreferences> seen = new ArrayList<>();
        settings.addListener(seen::add);

        settings.load(UserPreferences.defaults());

        assertTrue(seen.isEmpty());
    }

    @Test
    @DisplayName("resetToDefaults restores a clean state")
    void resetToDefaults() {
        settings.setTheme(ThemeMode.DARK);
        settings.toggleCategory(NewsCategory.HEALTH);

        settings.resetToDefaults();

        assertEquals(UserPreferences.defaults(), settings.preferences());
        assertTrue(settings.preferences().preferredCategories().isEmpty());
    }

    @Test
    @DisplayName("update rejects a null transition")
    void updateRejectsNull() {
        assertThrows(NullPointerException.class, () -> settings.update(null));
        assertThrows(NullPointerException.class, () -> settings.update(current -> null));
    }
}
