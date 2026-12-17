package com.newsaggregator.repository.impl;

import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.database.SqliteDatabase;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteUserPreferencesRepositoryTest {

    private SqliteDatabase database;
    private SqliteUserPreferencesRepository repository;

    @BeforeEach
    void setUp() {
        database = SqliteDatabase.openInMemory();
        repository = new SqliteUserPreferencesRepository(database);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    @DisplayName("an untouched database has no stored preferences")
    void emptyOnFirstRun() {
        assertTrue(repository.load().isEmpty());
    }

    @Test
    @DisplayName("preferences round-trip with theme, language, country, categories and sources")
    void roundTripsPreferences() {
        UserPreferences original = new UserPreferences(
                ThemeMode.DARK,
                "fr",
                "ca",
                new LinkedHashSet<>(List.of(NewsCategory.TECHNOLOGY, NewsCategory.SPORTS)),
                new LinkedHashSet<>(List.of("Signal Review", "Atlas Briefing")));

        repository.save(original);
        Optional<UserPreferences> loaded = repository.load();

        assertTrue(loaded.isPresent());
        assertEquals(original, loaded.get());
        assertEquals(ThemeMode.DARK, loaded.get().theme());
        assertEquals("fr", loaded.get().language());
        assertEquals("ca", loaded.get().country());
        assertEquals(Set.of(NewsCategory.TECHNOLOGY, NewsCategory.SPORTS),
                loaded.get().preferredCategories());
        assertEquals(Set.of("Signal Review", "Atlas Briefing"), loaded.get().preferredSources());
    }

    @Test
    @DisplayName("saving again replaces the row and both child tables atomically")
    void overwritesExistingPreferences() {
        repository.save(new UserPreferences(ThemeMode.DARK, "de", "de",
                Set.of(NewsCategory.TECHNOLOGY, NewsCategory.SPORTS),
                Set.of("Signal Review", "Atlas Briefing")));

        UserPreferences replacement = new UserPreferences(ThemeMode.LIGHT, "ja", "jp",
                Set.of(NewsCategory.HEALTH), Set.of("Harbour Post"));
        repository.save(replacement);

        assertEquals(replacement, repository.load().orElseThrow());
        assertEquals(1, count("SELECT COUNT(*) FROM user_preferences"));
        assertEquals(1, count("SELECT COUNT(*) FROM preferred_categories"));
        assertEquals(1, count("SELECT COUNT(*) FROM preferred_sources"));
    }

    @Test
    @DisplayName("clearing categories and sources persists empty sets")
    void clearingCollectionsPersists() {
        repository.save(new UserPreferences(ThemeMode.DARK, "es", "es",
                Set.of(NewsCategory.BUSINESS), Set.of("Meridian Wire")));

        UserPreferences cleared = UserPreferences.defaults();
        repository.save(cleared);

        assertEquals(cleared, repository.load().orElseThrow());
        assertEquals(0, count("SELECT COUNT(*) FROM preferred_categories"));
        assertEquals(0, count("SELECT COUNT(*) FROM preferred_sources"));
    }

    @Test
    @DisplayName("deleting the preference row cascades to preferred categories and sources")
    void foreignKeyCascade() {
        repository.save(new UserPreferences(ThemeMode.DARK, "en", "us",
                Set.of(NewsCategory.WORLD), Set.of("Meridian Wire")));

        database.inTransaction((SqliteDatabase.SqlAction) conn -> {
            try (Statement st = conn.createStatement()) {
                st.executeUpdate("DELETE FROM user_preferences WHERE id = 1");
            }
        });

        assertEquals(0, count("SELECT COUNT(*) FROM preferred_categories"));
        assertEquals(0, count("SELECT COUNT(*) FROM preferred_sources"));
        assertTrue(repository.load().isEmpty());
    }

    @Test
    @DisplayName("stored preferences never contain credentials or unknown columns")
    void schemaHasNoCredentialStorage() {
        Set<String> columns = database.query(conn -> {
            Set<String> names = new LinkedHashSet<>();
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("PRAGMA table_info(user_preferences)")) {
                while (rs.next()) {
                    names.add(rs.getString("name"));
                }
            }
            return names;
        });
        assertEquals(Set.of("id", "theme", "language", "country", "updated_at"), columns);
    }

    private int count(String sql) {
        return database.query(conn -> {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(sql)) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        });
    }
}
