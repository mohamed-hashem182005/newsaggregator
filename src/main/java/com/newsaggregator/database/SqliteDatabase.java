package com.newsaggregator.database;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

/**
 * Owns the SQLite connection, pragmas, schema migrations and transaction boundaries.
 *
 * <p>Not a singleton: {@code Main} constructs one instance for the user's data directory and
 * injects it into the repositories, while tests construct isolated instances backed by
 * {@code :memory:} or temporary files.</p>
 *
 * <p>All database work runs through {@link #query} or {@link #inTransaction}, which synchronise on
 * this instance and keep the underlying connection open until {@link #close()}. That prevents
 * concurrent background tasks from interleaving transactions on SQLite's single writer and keeps
 * {@code :memory:} databases alive across calls.</p>
 */
public final class SqliteDatabase implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(SqliteDatabase.class);
    public static final int CURRENT_SCHEMA_VERSION = 1;
    private static final String V1_MIGRATION = "/db/migration/V1__initial_schema.sql";

    @FunctionalInterface
    public interface SqlWork<T> {
        T apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlAction {
        void run(Connection connection) throws SQLException;
    }

    private final String jdbcUrl;
    private final boolean inMemory;
    private Connection connection;

    private SqliteDatabase(String jdbcUrl, boolean inMemory) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        this.inMemory = inMemory;
    }

    /** Opens or creates a file-backed SQLite database at {@code path}. */
    public static SqliteDatabase open(Path path) {
        Objects.requireNonNull(path, "path");
        Path absolute = path.toAbsolutePath();
        try {
            Path parent = absolute.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException ex) {
            throw new DatabaseException("Could not create database directory for " + absolute, ex);
        }
        SqliteDatabase db = new SqliteDatabase("jdbc:sqlite:" + absolute, false);
        db.initialise();
        return db;
    }

    /** Opens an isolated in-memory SQLite database for unit tests. */
    public static SqliteDatabase openInMemory() {
        SqliteDatabase db = new SqliteDatabase("jdbc:sqlite::memory:", true);
        db.initialise();
        return db;
    }

    /** Default per-user database location outside the source tree. */
    public static Path defaultPath() {
        return Path.of(System.getProperty("user.home"), ".newsaggregator", "news-aggregator.db");
    }

    /** Runs read or single-statement work against the managed connection. */
    public synchronized <T> T query(SqlWork<T> work) {
        Objects.requireNonNull(work, "work");
        ensureOpen();
        try {
            return work.apply(connection);
        } catch (SQLException ex) {
            throw new DatabaseException("Database operation failed", ex);
        }
    }

    /** Runs {@code action} inside an explicit transaction, rolling back on any failure. */
    public synchronized void inTransaction(SqlAction action) {
        Objects.requireNonNull(action, "action");
        inTransaction(conn -> {
            action.run(conn);
            return null;
        });
    }

    /** Runs {@code work} inside an explicit transaction, rolling back on any failure. */
    public synchronized <T> T inTransaction(SqlWork<T> work) {
        Objects.requireNonNull(work, "work");
        ensureOpen();
        boolean previousAutoCommit = true;
        try {
            previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            T result = work.apply(connection);
            connection.commit();
            return result;
        } catch (SQLException | RuntimeException ex) {
            try {
                connection.rollback();
            } catch (SQLException rollbackEx) {
                ex.addSuppressed(rollbackEx);
            }
            if (ex instanceof DatabaseException dbEx) {
                throw dbEx;
            }
            throw new DatabaseException("Database transaction failed", ex);
        } finally {
            try {
                connection.setAutoCommit(previousAutoCommit);
            } catch (SQLException ex) {
                LOG.warn("Could not restore auto-commit state", ex);
            }
        }
    }

    public synchronized int schemaVersion() {
        return query(conn -> {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("PRAGMA user_version")) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        });
    }

    @Override
    public synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ex) {
                LOG.warn("Error closing SQLite connection", ex);
            } finally {
                connection = null;
            }
        }
    }

    private synchronized void initialise() {
        try {
            connection = DriverManager.getConnection(jdbcUrl);
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
                st.execute("PRAGMA busy_timeout = 5000");
                if (!inMemory) {
                    st.execute("PRAGMA journal_mode = WAL");
                }
            }
            migrate();
            LOG.info("SQLite database ready ({}, schema v{})",
                    inMemory ? "in-memory" : jdbcUrl, CURRENT_SCHEMA_VERSION);
        } catch (SQLException ex) {
            close();
            throw new DatabaseException("Could not initialise SQLite database", ex);
        }
    }

    private void migrate() {
        int version = schemaVersion();
        if (version < 1) {
            String sql = loadResource(V1_MIGRATION);
            inTransaction(conn -> {
                executeScript(conn, sql);
                try (Statement st = conn.createStatement()) {
                    st.execute("PRAGMA user_version = 1");
                }
            });
        }
    }

    private static void executeScript(Connection conn, String sql) throws SQLException {
        StringBuilder current = new StringBuilder();
        for (String line : sql.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                continue;
            }
            current.append(line).append('\n');
            if (trimmed.endsWith(";")) {
                String statement = current.toString().trim();
                statement = statement.substring(0, statement.length() - 1).trim();
                if (!statement.isEmpty()) {
                    try (Statement st = conn.createStatement()) {
                        st.execute(statement);
                    }
                }
                current.setLength(0);
            }
        }
        String trailing = current.toString().trim();
        if (!trailing.isEmpty()) {
            try (Statement st = conn.createStatement()) {
                st.execute(trailing);
            }
        }
    }

    private static String loadResource(String path) {
        try (InputStream in = SqliteDatabase.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new DatabaseException("Missing migration script: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new DatabaseException("Could not read migration script: " + path, ex);
        }
    }

    private void ensureOpen() {
        if (connection == null) {
            throw new IllegalStateException("SqliteDatabase is closed");
        }
    }
}
