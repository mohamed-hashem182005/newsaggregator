package com.newsaggregator.repository.impl;

import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.database.SqliteDatabase;
import com.newsaggregator.factory.NewsCategoryFactory;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.repository.UserPreferencesRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * SQLite implementation of {@link UserPreferencesRepository}.
 *
 * <p>Writes run inside a single transaction so {@code user_preferences},
 * {@code preferred_categories} and {@code preferred_sources} never drift out of sync.</p>
 */
public final class SqliteUserPreferencesRepository implements UserPreferencesRepository {

    private static final int SINGLE_USER_ID = 1;

    private final SqliteDatabase database;

    public SqliteUserPreferencesRepository(SqliteDatabase database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Optional<UserPreferences> load() {
        return database.query(conn -> {
            String sql = "SELECT theme, language, country FROM user_preferences WHERE id = ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, SINGLE_USER_ID);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    ThemeMode theme = ThemeMode.fromName(rs.getString("theme"));
                    String language = rs.getString("language");
                    String country = rs.getString("country");
                    Set<NewsCategory> categories = readCategories(conn);
                    Set<String> sources = readSources(conn);
                    return Optional.of(new UserPreferences(theme, language, country, categories, sources));
                }
            }
        });
    }

    @Override
    public void save(UserPreferences preferences) {
        Objects.requireNonNull(preferences, "preferences");
        database.inTransaction(conn -> {
            upsertPreferences(conn, preferences);
            replaceCategories(conn, preferences.preferredCategories());
            replaceSources(conn, preferences.preferredSources());
        });
    }

    private static void upsertPreferences(Connection conn, UserPreferences prefs) throws SQLException {
        String sql = """
                INSERT INTO user_preferences (id, theme, language, country, updated_at)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET theme = excluded.theme,
                                                language = excluded.language,
                                                country = excluded.country,
                                                updated_at = excluded.updated_at
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, SINGLE_USER_ID);
            ps.setString(2, prefs.theme().name());
            ps.setString(3, prefs.language());
            ps.setString(4, prefs.country());
            ps.setString(5, Instant.now().toString());
            ps.executeUpdate();
        }
    }

    private static void replaceCategories(Connection conn, Set<NewsCategory> categories)
            throws SQLException {
        try (PreparedStatement delete = conn.prepareStatement(
                "DELETE FROM preferred_categories WHERE user_preferences_id = ?")) {
            delete.setInt(1, SINGLE_USER_ID);
            delete.executeUpdate();
        }
        if (categories.isEmpty()) {
            return;
        }
        String insertSql = "INSERT INTO preferred_categories (user_preferences_id, category_id) VALUES (?, ?)";
        try (PreparedStatement insert = conn.prepareStatement(insertSql)) {
            for (NewsCategory category : categories) {
                insert.setInt(1, SINGLE_USER_ID);
                insert.setString(2, category.slug());
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    private static void replaceSources(Connection conn, Set<String> sources) throws SQLException {
        try (PreparedStatement delete = conn.prepareStatement(
                "DELETE FROM preferred_sources WHERE user_preferences_id = ?")) {
            delete.setInt(1, SINGLE_USER_ID);
            delete.executeUpdate();
        }
        if (sources.isEmpty()) {
            return;
        }
        String insertSql = "INSERT INTO preferred_sources (user_preferences_id, source_name) VALUES (?, ?)";
        try (PreparedStatement insert = conn.prepareStatement(insertSql)) {
            for (String source : sources) {
                insert.setInt(1, SINGLE_USER_ID);
                insert.setString(2, source);
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    private static Set<NewsCategory> readCategories(Connection conn) throws SQLException {
        String sql = "SELECT category_id FROM preferred_categories WHERE user_preferences_id = ? ORDER BY rowid";
        Set<NewsCategory> categories = new LinkedHashSet<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, SINGLE_USER_ID);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    categories.add(NewsCategoryFactory.resolve(rs.getString("category_id")));
                }
            }
        }
        return categories;
    }

    private static Set<String> readSources(Connection conn) throws SQLException {
        String sql = "SELECT source_name FROM preferred_sources WHERE user_preferences_id = ? ORDER BY rowid";
        Set<String> sources = new LinkedHashSet<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, SINGLE_USER_ID);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    sources.add(rs.getString("source_name"));
                }
            }
        }
        return sources;
    }
}
