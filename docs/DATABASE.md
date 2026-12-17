# Database

**Status: implemented through Phase 7.** This document covers the local SQLite database: where it
lives, its schema, migration and transaction rules, repository contracts, and how failures are
handled. API credentials are **never** stored in the database.

---

## 1. Location and lifecycle

| Item | Value |
|---|---|
| Default file | `~/.newsaggregator/news-aggregator.db` (`SqliteDatabase.defaultPath()`) |
| Windows example | `C:\Users\<name>\.newsaggregator\news-aggregator.db` |
| Test databases | `jdbc:sqlite::memory:` or temporary files under JUnit `@TempDir` |
| Owner | One non-singleton `SqliteDatabase` created by `Main` and injected into repositories |
| Schema version | `PRAGMA user_version = 1` |

`SqliteDatabase.open(path)` creates missing parent directories, opens the connection, applies
PRAGMAs, and runs migrations. The file lives outside the repository, so it is not committed; the
`.gitignore` also ignores `*.db`, journals, `-wal`/`-shm` sidecars and `data/`.

If the on-disk database cannot be opened or migrated, `Main` logs a warning, opens an in-memory
database for that session, and shows "Storage unavailable — changes won't be saved this session"
in the status pill. The application still launches and all controls work in memory.

Closing order on shutdown is intentional:

1. Controllers stop their workers.
2. `PreferencesService.close()` flushes queued preference writes.
3. `SqliteDatabase.close()` closes the shared connection.

---

## 2. Connection rules and PRAGMAs

`SqliteDatabase` owns one JDBC connection per instance and keeps it open until `close()`.

Applied during initialise:

| Pragma | Value | Why |
|---|---|---|
| `foreign_keys` | `ON` | Enforces `ON DELETE CASCADE` from preference rows to their category/source rows. |
| `busy_timeout` | `5000` | Waits up to 5 s for a competing writer before failing. |
| `journal_mode` | `WAL` | Crash-safe concurrent reads/writes for file databases (skipped for `:memory:`). |

Concurrency rules:

- All database access goes through `SqliteDatabase.query(...)` or `inTransaction(...)`, which are
  `synchronized` on the database instance. Background tasks cannot interleave their SQL on the
  single connection.
- `query` runs reads or single statements with the connection's normal auto-commit behaviour.
- `inTransaction` temporarily disables auto-commit, commits on success, rolls back on any
  `SQLException` or `RuntimeException` (adding rollback failure as suppressed), restores the
  previous auto-commit state, and wraps failures in `DatabaseException`.
- Repository methods use `try-with-resources` for every `PreparedStatement` and `ResultSet`, and
  never close the shared connection. `SqliteDatabase` closes the connection itself.
- Every value that can come from user input or provider data is bound through a
  `PreparedStatement`; SQL strings contain placeholders only.

---

## 3. Schema version 1

Defined in `src/main/resources/db/migration/V1__initial_schema.sql` and executed when
`PRAGMA user_version` is below 1.

### `user_preferences`

| Column | Type | Notes |
|---|---|---|
| `id` | `INTEGER PRIMARY KEY` | `CHECK (id = 1)` — single local profile. |
| `theme` | `TEXT NOT NULL DEFAULT 'LIGHT'` | `LIGHT` or `DARK`. |
| `language` | `TEXT NOT NULL DEFAULT 'en'` | ISO language code used when building `NewsQuery`. |
| `country` | `TEXT NOT NULL DEFAULT 'us'` | ISO country code used when building `NewsQuery`. |
| `updated_at` | `TEXT NOT NULL` | ISO-8601 instant of the last save. |

### `preferred_categories`

| Column | Type | Notes |
|---|---|---|
| `user_preferences_id` | `INTEGER NOT NULL` | `FOREIGN KEY ... REFERENCES user_preferences(id) ON DELETE CASCADE`. |
| `category_id` | `TEXT NOT NULL` | Canonical category **slug** (e.g. `technology`). |
| Primary key | `(user_preferences_id, category_id)` | Prevents duplicates. |

### `preferred_sources`

| Column | Type | Notes |
|---|---|---|
| `user_preferences_id` | `INTEGER NOT NULL` | `FOREIGN KEY ... REFERENCES user_preferences(id) ON DELETE CASCADE`. |
| `source_name` | `TEXT NOT NULL` | Publisher label as shown on cards; matching is case-insensitive in `UserPreferences`. |
| Primary key | `(user_preferences_id, source_name)` | Prevents duplicates. |

### `bookmarks`

| Column | Type | Notes |
|---|---|---|
| `id` | `INTEGER PRIMARY KEY AUTOINCREMENT` | Surrogate key; ordering uses `saved_at DESC, id DESC`. |
| `article_key` | `TEXT NOT NULL UNIQUE` | `NewsArticle.canonicalKey()` (normalised URL, fallback id/title). |
| `provider_article_id` | `TEXT` | Provider's article id when present. |
| `title` | `TEXT NOT NULL` | Article title. |
| `description` | `TEXT` | Provider excerpt; nullable. |
| `image_url` | `TEXT` | Provider image URL; nullable. |
| `article_url` | `TEXT NOT NULL` | Original publisher link. |
| `source_name` | `TEXT` | Publisher; nullable. |
| `author` | `TEXT` | Byline; nullable. |
| `published_at` | `TEXT` | ISO-8601 instant; nullable. |
| `category_id` | `TEXT NOT NULL` | Canonical category slug. |
| `language` | `TEXT` | Article language when supplied. |
| `content_type` | `TEXT NOT NULL` | Enum name (`NEWS`, `OPINION`, `LIVE`, …). |
| `saved_at` | `TEXT NOT NULL` | ISO-8601 instant the bookmark was saved. |

Index: `idx_bookmarks_saved_at ON bookmarks (saved_at DESC, id DESC)` for newest-saved-first
listing.

The full normalised article is stored with the bookmark — not just a foreign key to a feed — so
saved stories remain readable offline after they leave a provider's rolling feed window. Only
provider metadata/excerpts are stored; no full article body is scraped or reproduced.

### Explicitly not stored

- API keys or any credential.
- Feed/cache contents (the in-memory `NewsDataFetcher` cache is deliberately ephemeral).
- Full article text, credentials, cookies or browsing history.

---

## 4. Migrations

- The schema version is read from `PRAGMA user_version`.
- At startup, `SqliteDatabase.migrate()` runs any migration whose version is above the stored
  version, inside a transaction, and then sets `PRAGMA user_version`.
- Version 1 executes `V1__initial_schema.sql`, then sets `user_version = 1`.
- `SqliteDatabase.CURRENT_SCHEMA_VERSION` is the expected current version (`1`) and is logged on
  open.
- To add a migration later: add
  `src/main/resources/db/migration/V2__<description>.sql`, add a `migrateToV2` step guarded by
  `version < 2` inside the same failure-safe pattern, update `CURRENT_SCHEMA_VERSION`, and add a
  test that opens a v1 database and verifies the upgrade. Never edit an already-shipped migration
  in place for released users.

---

## 5. Repository contracts

Interfaces live in `com.newsaggregator.repository`; JDBC implementations live in
`com.newsaggregator.repository.impl`.

### `UserPreferencesRepository`

| Method | Behaviour |
|---|---|
| `Optional<UserPreferences> load()` | Reads the singleton `user_preferences` row (id = 1) and its category/source rows. Returns empty when no row exists. Category slugs are resolved through `NewsCategoryFactory.resolve`; theme through `ThemeMode.fromName`. |
| `void save(UserPreferences preferences)` | One transaction: upserts the id=1 row (`ON CONFLICT(id) DO UPDATE`), deletes existing preferred categories and sources for that row, then batch-inserts the new sets. |

Because save replaces child rows in the same transaction, preferences and their category/source
selections cannot drift apart. An empty preference set is represented by zero child rows.

### `BookmarkRepository`

| Method | Behaviour |
|---|---|
| `void save(Bookmark bookmark)` | Upserts by `article_key` (`ON CONFLICT(article_key) DO UPDATE`), so saving the same canonical article updates metadata and `saved_at` instead of duplicating it. |
| `boolean removeByKey(String canonicalKey)` | Deletes by key; returns whether a row existed. Blank/null keys return `false` without SQL. |
| `boolean exists(String canonicalKey)` | Key lookup; blank/null returns `false`. |
| `Set<String> findAllKeys()` | All canonical keys ordered newest-saved first; used for fast bookmark indicator sync on the dashboard. |
| `List<Bookmark> findAll()` | Full bookmarks in `saved_at DESC, id DESC` order, reconstructed into `Bookmark(NewsArticle, savedAt)`. Unknown category slugs fall back to General; unknown content types fall back to `ContentType.UNKNOWN`. |
| `int count()` | Total saved rows. |

### Mapping conventions

- All timestamps are stored as ISO-8601 UTC strings via `Instant.toString()` and parsed with
  `Instant.parse`.
- Category values use canonical slugs; source names use the displayed publisher label.
- Nullable article fields are bound with `PreparedStatement.setNull(..., Types.VARCHAR)` so
  absent and empty values remain distinct from required fields.

---

## 6. Service and controller usage

- `PreferencesService.restoreOrSeed(fallback)` loads stored preferences (or seeds defaults on first
  launch) and loads them into `UserSettingsManager`.
  `PreferencesService.enableAutoSave(...)` subscribes to the manager's single write path and saves
  each change sequentially on the `preferences-persister` daemon executor. `close()` flushes
  queued writes. Errors are logged and reported without killing the app.
- `BookmarkService` wraps `BookmarkRepository` with an injectable `Clock`, converts articles to
  `Bookmark` objects, and notifies listeners after changes. Listener exceptions are logged and
  isolated so one bad observer cannot break bookmarking.
- Controllers never call repositories directly. They invoke services inside background `Task`s
  (dashboard bookmark worker, bookmarks loader) and update UI only on the JavaFX Application
  Thread. See [`ARCHITECTURE.md`](ARCHITECTURE.md#7-threading-model).
- `SqliteDatabase` itself is not a singleton; tests create isolated instances per test, and `Main`
  constructs the production instance once.

---

## 7. Testing

Dedicated persistence tests (all run with no real user database and no network):

- `database/SqliteDatabaseTest` — schema version, table creation, foreign keys, in-memory vs file,
  temp-directory creation, reopen persistence, transaction commit/rollback, pragmas, close
  behaviour.
- `repository/impl/SqliteUserPreferencesRepositoryTest` — empty load, save/restore round trip,
  replacement of categories/sources, default handling, transaction atomicity.
- `repository/impl/SqliteBookmarkRepositoryTest` — save/upsert, duplicate key collapse, removal,
  ordering, existence/count/key set, nullable fields round trip.
- `service/BookmarkServiceTest` — toggle/save/remove, clock injection, listener notification and
  error isolation.
- `service/PreferencesServiceTest` — restore/seed, auto-save ordering, error callback, close flush.

See [`TESTING.md`](TESTING.md) for commands and the full test inventory.

---

## 8. Manual checks and limitations

Verified at runtime during Phase 7:

- First launch creates `~/.newsaggregator/news-aggregator.db` at schema v1.
- Theme, language/country, preferred categories/sources and bookmarks survive an application
  restart.
- Reset preferences returns the database to defaults and persists across restart.
- Closing the window logs `News Aggregator stopped` and flushes queued preference writes.

Known limitations:

- One local profile (single `user_preferences` row, id = 1); there is no account system or sync.
- Feed results are cached only in memory for 10 minutes; only bookmarks and preferences persist.
- Database location is fixed to the user home directory (no CLI/config override yet).
- Only schema v1 exists; the migration runner is ready for future versions but none are pending.
- No automatic backup/export UI; users can copy the SQLite file while the app is closed.
- WAL sidecar files (`-wal`, `-shm`) may exist while the app is running; this is expected SQLite
  behaviour.
