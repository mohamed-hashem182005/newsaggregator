# Testing

**Status: implemented through Phase 7.** This document explains the automated test strategy, how to
run the suite, what the tests cover, and the manual runtime checks used to verify the JavaFX UI and
live integrations.

---

## 1. Test strategy

The suite is built around three rules:

1. **No unit test touches the network or a real user database.**
   - HTTP is replaced by `TestTransport` and checked-in JSON fixtures under
     `src/test/resources/fixtures/`.
   - Providers are given a `NewsApiClient` built on that transport; retries and throttling use
     `RecordingSleeper` instead of real waits.
   - SQLite tests use `:memory:` databases or temporary files under `@TempDir`.
   - Time-dependent tests use fixed `Clock` instances.
2. **Prefer plain-Java tests.** Controllers, FXML and CSS are thin; providers, mappers, factories,
   services, repositories and utilities are testable without starting JavaFX.
3. **Persistence and service tests use real SQLite.** Repository tests exercise actual JDBC
   prepared statements, transactions, constraints and round trips against isolated databases.

---

## 2. Running tests

From the project root:

```bash
# Clean compile + full suite (the final verification command)
mvn -B clean test

# Incremental run
mvn -B test

# Compile only
mvn -B -q -DskipTests compile

# Launch the desktop app
mvn clean javafx:run
```

Surefire writes reports under `target/surefire-reports/`.

### Required environment

- JDK 21
- Maven 3.8+
- No API keys are needed for the test suite.
- No display is needed for unit/repository tests. Launching the JavaFX UI (`javafx:run`) requires
  a desktop session.

### Verified result

At the end of Phase 8 (final UI polish), `mvn -B clean test` passed:

```text
Tests run: 291, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

The suite spans 29 test classes. A few tests intentionally trigger logged warnings/stack traces
(provider failure, listener failure, preference save failure); those are assertions of error
isolation, not test failures.

---

## 3. What the tests cover

### 3.1 API, providers and mapping

| Test class | Focus |
|---|---|
| `api/ApiRequestTest` | Query encoding, builder validation, credential redaction in `describe()`. |
| `api/NewsApiClientTest` | Status mapping, retries/backoff, `Retry-After`, one-request-per-second throttle, malformed/empty bodies, timeouts, 401/403/429/5xx behaviour. |
| `api/provider/GNewsProviderTest` | Request construction, page-size clamping, language/country query forwarding, mapping via fixture, unconfigured/blank search cases. |
| `api/provider/GuardianNewsProviderTest` | Section mapping, tag-based curated topics (`middle-east` → `world/middleeast`), newest-first search, page clamp, keyword forwarding, unknown topic no-op, credential redaction. |
| `api/provider/MockNewsProviderTest` | Offline sample catalogue, 18 unique keys, ordering, category/search filtering, pagination, explicit article injection. |

### 3.2 Domain, configuration, factories and utilities

| Test class | Focus |
|---|---|
| `config/ApiKeysTest` | Resolution order (env → local file → home file), blank handling, redacted `toString()`. |
| `config/AppConfigTest` | Packaged properties and safe fallback parsing. |
| `config/ThemeModeTest` | Theme names, stylesheet mapping, invalid values. |
| `domain/NewsQueryTest` | ISO validation, paging bounds, `with*` copies. |
| `domain/NewsProviderExceptionTest` | Reason classification, retryability, user messages. |
| `factory/NewsCategoryFactoryTest` | Provider aliases, slug normalisation, unknown fallback, catalogue stability. |
| `factory/NewsContentFactoryTest` | HTML stripping, word-boundary excerpts, reading time, attribution. |
| `factory/NewsProviderFactoryTest` | Provider selection priority, mock fallback, no mixing of mock with live. |
| `model/NewsArticleTest` | Validation, null normalisation, canonical key/dedupe fallback, display source. |
| `model/UserPreferencesTest` | Immutable `with*` copies, case-insensitive source preference, category matching, defaults/normalisation. |
| `ui/util/ArticleLinksTest` | Detection/blocking of fictional `example.com` links. |
| `ui/util/BrowserTest` | URL browser-safety rules. |
| `ui/util/TimeAgoTest` | Relative time formatting boundaries. |
| `ui/component/ResponsiveGridSupportTest` | Column count at 1024/1280/maximised widths, snap safety margin, narrow/zero viewport handling. |
| `util/IsoCodesTest` | Language/country normalisation and rejection. |
| `util/UrlNormalizerTest` | Tracking parameter removal, scheme/`www`/slash normalisation, comparison keys. |

### 3.3 Singletons and services

| Test class | Focus |
|---|---|
| `singleton/NewsDataFetcherTest` | Singleton identity, merging, newest-first sorting, dedupe, per-query cache, TTL/invalidate, blank search/topic guards, topic cache normalisation, partial failure tolerance, all-fail propagation, unconfigured skip. |
| `singleton/UserSettingsManagerTest` | Single update path, no-op detection, listener notification/removal, listener failure isolation, setters/toggles/reset. |
| `service/NewsServiceTest` | Mock detection and labels, delegation to fetcher, blank search guard, preference-driven query, cache refresh, provider summary, preferred category/source filtering for Home only, curated topic bypass of Home filters. |
| `service/BookmarkServiceTest` | Toggle save/remove, clock injection, listener notifications and error isolation. |
| `service/PreferencesServiceTest` | Restore vs seed, synchronous save, async auto-save sequential behaviour, error callback, close flush. |

### 3.4 Database and repositories

| Test class | Focus |
|---|---|
| `database/SqliteDatabaseTest` | Schema creation/version, pragmas, temp directories, file reopen persistence, transaction commit/rollback, close behaviour. |
| `repository/impl/SqliteUserPreferencesRepositoryTest` | Empty load, save/load round trip, category/source replacement, transaction consistency. |
| `repository/impl/SqliteBookmarkRepositoryTest` | Upsert/duplicate collapse, remove/exists/keys/count, ordering, nullable fields, round-trip mapping. |

### 3.5 Test utilities

`src/test/java/com/newsaggregator/testutil/` contains `TestTransport`, `RecordingSleeper` and
`Fixtures`. They are helpers, not test classes.

---

## 4. What is not covered by automated tests

The automated suite deliberately concentrates on logic and persistence. The following are covered
by manual runtime verification (section 5) rather than headless unit tests:

- JavaFX controller wiring, FXML loading, layout and CSS/token resolution.
- Theme switching visuals and persistence across restarts.
- Live GNews/Guardian network integration, real images, and opening publisher links in the system
  browser.
- Keyboard/mouse interaction details (card activation, bookmark button event consumption, focus
  rings).
- Visual regression / pixel comparison, animation timing, and cross-platform OS rendering.
- Load, performance and long-running soak behaviour.

There is no requirement for headless UI testing in the PRD, and no GUI test framework (TestFX,
Monocle) is included in `pom.xml`.

---

## 5. Manual runtime verification

The application was launched with `mvn -q javafx:run` under a temporary automation harness outside
the repository. Screenshots and logs were kept outside the repo; the repository itself is unchanged
by runtime artifacts.

### 5.1 Startup and offline/sample mode

- With no `config.local.properties` and no key environment variables, the log shows
  `News source: Sample data (no API key configured)` and 18 fictional stories load.
- Sample cards show the designed image placeholder because mock articles intentionally have no
  `imageUrl`; sample links are blocked with "Sample story: connect an API key to open real
  articles".
- The application creates `~/.newsaggregator/news-aggregator.db` at schema v1 with no console
  errors.
- Closing the window logs `News Aggregator stopped`; stderr is empty.

### 5.2 Live providers

- With both `gnews.api.key` and `guardian.api.key` in the git-ignored
  `config.local.properties`, the log shows `News source: GNews, The Guardian`, live articles load
  on Home, and remote images render on featured/card/detail views.
- `Discover → World` loads Guardian world stories.
- `Discover → Middle East` navigates Home, logs `Loading topic middle-east from GNews, The
  Guardian`, and displays 20 Guardian articles from the curated `world/middleeast` tag with images
  and working "Read story" links.
- Live API verification is manual because the automated suite must stay offline; the underlying
  request mapping is covered by provider tests with fixtures.

### 5.3 Themes and settings persistence

- Theme toggle switches light/dark immediately; the Settings appearance toggle and shell theme
  button stay in sync; the chosen theme survives restart.
- Preferred source "Signal Review" added on Settings filters Home to 3 matching mock stories;
  preferred category selection filters Home accordingly; explicit category/search/topic views stay
  unfiltered.
- Language `es` and country `ca` selections persist across restart and are applied to the
  `NewsQuery` for providers that support them.
- "Reset preferences" (after scrolling to the bottom) restores light theme, English (US), no
  preferred categories/sources, and Home shows all 18 mock stories; the reset survives restart.

### 5.4 Bookmarks

- Bookmark button on featured card, article cards and detail view toggles Saved/Unsaved.
- Bookmarks screen lists saved stories newest first; saved state survives restart and loads from
  SQLite offline.
- Opening a saved story shows "Back to bookmarks" and its detail; removing bookmarks updates the
  list and shows "No bookmarks yet" when empty.
- Returning Home refreshes bookmark indicators without losing feed content.

### 5.5 Screens and navigation

- Sidebar switches between Home, Discover, Bookmarks, Categories and Settings; the active nav pill
  spans the sidebar width and updates correctly.
- Discover tile click opens the matching category feed; Categories toggle updates the summary and
  Home filtering; Settings scrolls cleanly and controls stay reachable at the minimum window size.

### 5.6 Final UI polish checks

- Home at the 1280×800 default window shows a centred, medium-width search bar with a crisp
  magnifier icon and a single focus border; the feed opens at the top with three stretched card
  columns and cover-cropped images.
- Maximising the window reflows Home to four stretched columns with no right-hand whitespace; the
  featured image, card images and detail hero image load reliably.
- Article detail opens scrolled to the top, with the title/meta wrapping inside a centred 1080 px
  column and a 16:9 hero image; light and dark themes both render correctly.
- Featured story footer shows the full source, byline and "Read story →" action without ellipsis
  at normal width.
- Discover, Categories, Bookmarks and Settings fill the available width in both themes; bookmarks
  that have unreachable images fall back to the designed placeholder.
- Reference captures are stored in `docs/screenshots/` (home light, detail light, maximised dark
  Home, detail, Discover, Categories, Settings and Bookmarks).

---

## 6. Adding tests

- Provider mapping/request changes: extend the provider fixture test or add a new fixture under
  `src/test/resources/fixtures/`; use `TestTransport` so no network is touched.
- Persistence changes: add a repository test using `SqliteDatabase.openInMemory()` (or `@TempDir`
  when testing file reopen), and wrap multi-statement operations in transaction tests.
- Service behavior: inject a fake provider/repository and a fixed `Clock`; assert state and
  listener effects rather than UI.
- Keep tests deterministic: no `Thread.sleep` for production timings, no live HTTP, no reliance on
  the developer's real `~/.newsaggregator` database.
