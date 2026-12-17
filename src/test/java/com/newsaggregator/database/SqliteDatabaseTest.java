package com.newsaggregator.database;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteDatabaseTest {

    @Test
    @DisplayName("a file database is created with schema version 1 and all required tables")
    void opensFileAndCreatesSchema(@TempDir Path tempDir) {
        Path file = tempDir.resolve("nested/data/news.db");

        try (SqliteDatabase db = SqliteDatabase.open(file)) {
            assertEquals(SqliteDatabase.CURRENT_SCHEMA_VERSION, db.schemaVersion());
            Set<String> tables = db.query(conn -> {
                Set<String> names = new LinkedHashSet<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        names.add(rs.getString(1));
                    }
                }
                return names;
            });
            assertTrue(tables.containsAll(Set.of(
                    "user_preferences", "preferred_categories", "preferred_sources", "bookmarks")));
        }
        assertTrue(java.nio.file.Files.exists(file));
    }

    @Test
    @DisplayName("reopening an existing file database is idempotent")
    void reopeningKeepsSchemaVersion(@TempDir Path tempDir) {
        Path file = tempDir.resolve("reopen.db");
        try (SqliteDatabase db = SqliteDatabase.open(file)) {
            insertPreferenceRow(db, "DARK", "fr", "ca");
        }
        try (SqliteDatabase reopened = SqliteDatabase.open(file)) {
            assertEquals(1, reopened.schemaVersion());
            String theme = reopened.query(conn -> {
                try (Statement st = conn.createStatement();
                     ResultSet rs = st.executeQuery("SELECT theme FROM user_preferences WHERE id = 1")) {
                    return rs.next() ? rs.getString(1) : null;
                }
            });
            assertEquals("DARK", theme);
        }
    }

    @Test
    @DisplayName("in-memory databases are isolated from each other")
    void inMemoryDatabasesAreIsolated() {
        try (SqliteDatabase first = SqliteDatabase.openInMemory();
             SqliteDatabase second = SqliteDatabase.openInMemory()) {
            insertPreferenceRow(first, "DARK", "en", "us");

            assertEquals(1, countPreferences(first));
            assertEquals(0, countPreferences(second));
        }
    }

    @Test
    @DisplayName("foreign keys are enabled on every connection")
    void enforcesForeignKeys() {
        try (SqliteDatabase db = SqliteDatabase.openInMemory()) {
            DatabaseException error = assertThrows(DatabaseException.class, () ->
                    db.inTransaction((SqliteDatabase.SqlAction) conn -> {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO preferred_categories (user_preferences_id, category_id) VALUES (?, ?)")) {
                            ps.setInt(1, 999);
                            ps.setString(2, "technology");
                            ps.executeUpdate();
                        }
                    }));
            assertNotNull(error.getCause());
            int children = db.query(conn -> {
                try (Statement st = conn.createStatement();
                     ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM preferred_categories")) {
                    return rs.next() ? rs.getInt(1) : -1;
                }
            });
            assertEquals(0, children);
        }
    }

    @Test
    @DisplayName("a transaction rolls back when the work throws a runtime exception")
    void rollsBackOnRuntimeFailure() {
        try (SqliteDatabase db = SqliteDatabase.openInMemory()) {
            assertThrows(DatabaseException.class, () -> db.inTransaction(
                    (SqliteDatabase.SqlAction) conn -> {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO user_preferences (id, theme, language, country, updated_at) VALUES (1, 'DARK', 'en', 'us', 'now')")) {
                            ps.executeUpdate();
                        }
                        throw new IllegalStateException("boom");
                    }));

            assertEquals(0, countPreferences(db));
        }
    }

    @Test
    @DisplayName("a transaction rolls back all earlier statements when a later SQL statement fails")
    void rollsBackOnSqlFailure() {
        try (SqliteDatabase db = SqliteDatabase.openInMemory()) {
            assertThrows(DatabaseException.class, () -> db.inTransaction(
                    (SqliteDatabase.SqlAction) conn -> {
                        try (Statement st = conn.createStatement()) {
                            st.executeUpdate("INSERT INTO user_preferences (id, theme, language, country, updated_at) "
                                    + "VALUES (1, 'DARK', 'en', 'us', 'now')");
                            st.executeUpdate("INSERT INTO preferred_categories (user_preferences_id, category_id) "
                                    + "VALUES (1, 'technology')");
                            st.executeUpdate("INSERT INTO preferred_categories (user_preferences_id, category_id) "
                                    + "VALUES (1, 'technology')");
                        }
                    }));

            assertEquals(0, countPreferences(db));
            int children = db.query(conn -> {
                try (Statement st = conn.createStatement();
                     ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM preferred_categories")) {
                    return rs.next() ? rs.getInt(1) : -1;
                }
            });
            assertEquals(0, children);
        }
    }

    @Test
    @DisplayName("SQL errors from query work are wrapped in DatabaseException")
    void queryWrapsSqlException() {
        try (SqliteDatabase db = SqliteDatabase.openInMemory()) {
            DatabaseException error = assertThrows(DatabaseException.class, () ->
                    db.query(conn -> {
                        throw new SQLException("synthetic failure");
                    }));
            assertTrue(error.getCause() instanceof SQLException);
        }
    }

    @Test
    @DisplayName("a closed database refuses further work")
    void closedDatabaseRejectsOperations() {
        SqliteDatabase db = SqliteDatabase.openInMemory();
        db.close();
        db.close();

        assertThrows(IllegalStateException.class, db::schemaVersion);
        assertThrows(IllegalStateException.class, () -> db.query(conn -> 1));
        assertThrows(IllegalStateException.class, () -> db.inTransaction(
                (SqliteDatabase.SqlAction) conn -> {
                }));
    }

    @Test
    @DisplayName("the default database path lives under the user's home directory")
    void defaultPathIsInUserHome() {
        Path path = SqliteDatabase.defaultPath();
        assertTrue(path.isAbsolute());
        assertEquals(".newsaggregator", path.getParent().getFileName().toString());
        assertEquals("news-aggregator.db", path.getFileName().toString());
        assertFalse(path.getParent().toString().isBlank());
    }

    private static void insertPreferenceRow(SqliteDatabase db, String theme, String language, String country) {
        db.inTransaction((SqliteDatabase.SqlAction) conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO user_preferences (id, theme, language, country, updated_at) "
                            + "VALUES (1, ?, ?, ?, 'now') "
                            + "ON CONFLICT(id) DO UPDATE SET theme = excluded.theme, "
                            + "language = excluded.language, country = excluded.country")) {
                ps.setString(1, theme);
                ps.setString(2, language);
                ps.setString(3, country);
                ps.executeUpdate();
            }
        });
    }

    private static int countPreferences(SqliteDatabase db) {
        return db.query(conn -> {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM user_preferences")) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        });
    }
}
