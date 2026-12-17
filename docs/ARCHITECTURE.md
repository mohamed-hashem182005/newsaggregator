# Architecture

**Status: implemented through Phase 7.** This document describes the structure of the desktop
application, how a request travels from a JavaFX control to a provider or SQLite, and the rules that
keep the layers separate. Setup instructions live in [`../README.md`](../README.md), credentials in
[`API_SETUP.md`](API_SETUP.md), and persistence details in [`DATABASE.md`](DATABASE.md).

---

## 1. System shape

News Aggregator is a single-process, non-modular JavaFX desktop application:

| Concern | Technology |
|---|---|
| Language / runtime | Java 21 |
| UI | JavaFX 21 (FXML + CSS), non-modular classpath launch |
| Build | Maven (`javafx-maven-plugin` for `mvn javafx:run`) |
| HTTP | Java `HttpClient` behind `NewsApiClient` |
| JSON | Jackson 2.19 |
| Persistence | SQLite JDBC 3.49, single local database file |
| Concurrency | JavaFX `Task`s and named daemon executors |
| Logging | SLF4J + Logback (credential-redacting) |
| Tests | JUnit 5.12 |

There is no Spring context, embedded server, web view or JavaScript layer. Every object outside the
two required singletons is created by the composition root (`Main`) or by its parent and passed in
through constructors.

---

## 2. Source layout

```
src/main/java/com/newsaggregator/
├── Main.java                     composition root, startup/shutdown, SQLite fallback
├── config/                       AppConfig, ApiKeys, ThemeMode
├── controller/                   FXML controllers (presentation only)
├── ui/
│   ├── component/CardSupport     shared badge/image/open behaviour for cards
│   └── util/                     ArticleLinks, Browser, CategoryCatalog, ImageSupport, TimeAgo
├── service/                      NewsService, BookmarkService, PreferencesService, ThemeService
├── singleton/                    NewsDataFetcher, UserSettingsManager
├── domain/                       NewsProvider, NewsQuery, NewsProviderException
├── api/                          NewsApiClient, ApiRequest, ApiResponse
│   └── provider/                 GNewsProvider, GuardianNewsProvider, MockNewsProvider
├── mapper/                       GNewsNewsMapper, GuardianNewsMapper, NewsMapper
├── factory/                      NewsCategoryFactory, NewsContentFactory, NewsProviderFactory
├── model/                        immutable records and value types
├── database/                     SqliteDatabase, DatabaseException
├── repository/                   BookmarkRepository, UserPreferencesRepository
│   └── impl/                     SQLite JDBC implementations
└── util/                         IsoCodes, Json, UrlNormalizer
```

Resources:

```
src/main/resources/
├── fxml/app-shell.fxml           sidebar + top bar + five included surfaces
├── fxml/dashboard.fxml           lead story, chips, grid, empty state, detail include
├── fxml/discover.fxml            section and topic card grid
├── fxml/bookmarks.fxml           saved-story grid, empty state, detail include
├── fxml/categories.fxml          followed-section toggles
├── fxml/settings.fxml            appearance, region, categories, sources, reset
├── fxml/components/              article-card, featured-article, empty-state, article-detail
├── css/base.css                  structure, spacing, states — token references only
├── css/light.css, dark.css       color tokens for each theme
├── db/migration/V1__initial_schema.sql
├── config/app.properties         non-sensitive metadata and packaged defaults
├── mock/articles.json            18 fictional sample articles
└── logback.xml
```

---

## 3. Layering and dependency rules

Dependencies point inward:

```
FXML / CSS
    │
controller  ──►  service  ──►  domain / model
    │                 │
    │                 ├──► singleton (NewsDataFetcher, UserSettingsManager)
    │                 ├──► repository interfaces ──► database ──► SQLite
    │                 └──► api / provider / mapper
    └──► ui utilities (no persistence, no network)
```

Rules enforced by the code:

- **Controllers contain no SQL and no HTTP.** They call `NewsService`, `BookmarkService`,
  `UserSettingsManager`, or `ThemeService`; any call that can block is wrapped in a background
  `Task`.
- **JavaFX types do not appear below the controller layer.** Services, repositories, providers,
  mappers and models are plain Java and directly unit testable.
- **Providers do not know about each other.** `NewsProvider` is the only contract the fetcher sees;
  provider-specific response shapes are translated by `NewsMapper` implementations.
- **Models are immutable.** `NewsArticle`, `Bookmark`, `UserPreferences`, `NewsQuery` and
  `NewsCategory` are records or immutable values, safe to hand between worker threads and the
  JavaFX Application Thread.
- **Appearance is not set in code.** FXML carries structure and `styleClass`; colors come only from
  `light.css` / `dark.css` tokens.

---

## 4. Design patterns

The PRD-required patterns come first; [`DESIGN_PATTERNS.md`](DESIGN_PATTERNS.md) is the complete
catalogue of all patterns implemented in the codebase (including those below) with class references
and rationale.

| Pattern | Implementation | Role |
|---|---|---|
| Singleton | `NewsDataFetcher.getInstance()` | Single entry point for fetching, merging, de-duplicating and caching news across all screens. |
| Singleton | `UserSettingsManager.getInstance()` | Single runtime source of truth and write path for `UserPreferences`. |
| Factory | `NewsCategoryFactory` (static methods) | Maps provider vocabulary and stored slugs to the canonical `NewsCategory` catalogue. |
| Factory | `NewsContentFactory` (static methods) | Builds safe excerpts, reading time and attribution lines for the detail view. |
| Factory | `NewsProviderFactory` (static methods) | Chooses configured live providers in priority order, otherwise sample data. |
| Builder | `ApiRequest.Builder`, `NewsApiClient.Builder`, `NewsArticle.Builder` | Step-by-step construction of immutable requests, HTTP clients and articles. |
| Repository | `BookmarkRepository`, `UserPreferencesRepository` + `Sqlite*Repository` | Persistence behind interfaces; services and controllers never see SQL. |
| Adapter / Mapper | `NewsMapper`, `GNewsNewsMapper`, `GuardianNewsMapper` | Translate provider JSON into the domain `NewsArticle` model. |
| Strategy | `NewsProvider` + GNews / Guardian / Mock providers; `NewsApiClient.Transport` / `Sleeper` | Interchangeable news sources and injectable HTTP/sleep behavior. |
| Facade / Service Layer | `NewsService`, `BookmarkService`, `PreferencesService`, `ThemeService` | Simple application API over fetchers, repositories, settings and stylesheets. |
| Dependency Injection | `Main` (composition root) + constructor injection | Explicit object graph; tests inject fakes, repositories and fixed clocks. |
| Observer | Listener lists in `UserSettingsManager` and `BookmarkService`; JavaFX property/binding listeners | Keep screens and bound controls synchronized after preference, theme or bookmark changes. |
| MVC + Data Binding | FXML views + `*Controller` classes + immutable model records + JavaFX properties | Clear separation of view, event handling, domain/services and bound UI state. |
| Immutable Value Object / DTO | Records `NewsArticle`, `NewsQuery`, `Bookmark`, `ApiResponse`; immutable `UserPreferences` | Thread-safe snapshots passed between background workers and the FX thread. |
| Cache-aside + Fallback | `NewsDataFetcher` 10-min cache + `invalidate()`; `ImageSupport` LRU cache + in-flight dedup | Protect API quotas, speed repeat views, fall back gracefully on failures. |

Everything else — `SqliteDatabase`, repositories, `NewsService`, `BookmarkService`,
`PreferencesService`, `ThemeService` and every controller — is instantiated and injected
explicitly, which is why repository tests can run against isolated in-memory or temporary
databases.

---

## 5. Composition root and lifecycle

`Main` is the only place that wires the graph.

### Startup

1. Install a default uncaught-exception logger.
2. Read packaged defaults from `/config/app.properties` (`ui.theme.default`, `news.default.*`) into
   an immutable `UserPreferences` fallback.
3. Open SQLite at `SqliteDatabase.defaultPath()`. If opening/migrating fails, log a warning and
   open an isolated `:memory:` database instead, marking storage as degraded.
4. Construct `SqliteUserPreferencesRepository`, `SqliteBookmarkRepository`, `BookmarkService` and
   `PreferencesService`.
5. Call `PreferencesService.restoreOrSeed(fallback)`: load stored preferences if present, otherwise
   seed the defaults. A restore failure falls back to packaged defaults for the session and marks
   storage degraded.
6. Load `app-shell.fxml`, create the `Scene`, and call `ThemeService.attach(scene, theme)` so the
   first frame is already themed.
7. Register a `UserSettingsManager` listener that calls `ThemeService.apply(...)` on every later
   theme change.
8. Build `NewsService.createDefault()`: read credentials, choose providers, register them with
   `NewsDataFetcher`. **No network request is made at startup.**
9. Call `AppShellController.init(settings, newsService, bookmarkService)`, which injects
   dependencies into all five child controllers and starts the first background load.
10. Enable `PreferencesService.enableAutoSave(...)`. If storage is degraded, show a status message
    that changes will not be saved this session.

### Shutdown

1. `AppShellController.shutdown()` removes settings listeners and stops controller executors.
2. `Main` removes the theme listener.
3. `PreferencesService.close()` stops accepting updates and waits briefly for queued writes to
   flush.
4. `SqliteDatabase.close()` closes the shared connection (after preferences have flushed).

---

## 6. Request and data flows

### 6.1 News feed, search and categories

```
DashboardController
  └─ Task on "news-loader" executor
       └─ NewsService
            ├─ builds NewsQuery from UserSettingsManager preferences
            ├─ topHeadlines(): NewsDataFetcher + preferred category/source filters
            └─ newsByCategory() / search() / newsByTopic()
                 └─ NewsDataFetcher (singleton: cache → merge → dedupe → sort)
                      └─ each NewsProvider
                           ├─ GNewsProvider / GuardianNewsProvider
                           │    └─ NewsApiClient (HttpClient, retries, throttle)
                           │         └─ NewsMapper → List<NewsArticle>
                           └─ MockNewsProvider (bundled JSON, fixed relative dates)
```

- `NewsDataFetcher` caches per query key for 10 minutes. `NewsService.refresh()` invalidates the
  cache so the Refresh button reaches the network again.
- One failing provider is tolerated if another returns articles; the error is surfaced only when
  no provider produced anything.
- `NewsService.topHeadlines()` applies preferred categories and preferred sources. Explicit
  category browsing, search and curated topic feeds are **not** narrowed by Home preferences.
- Search and category selection are mutually exclusive dashboard modes; the search field has a
  400 ms debounce and a request id discards stale responses.
- `DiscoverController` produces cards for the eight focused catalogue sections plus curated
  topics. A topic card navigates Home and calls `DashboardController.showTopic(...)`, which loads
  `NewsService.newsByTopic(...)`. `GuardianNewsProvider` maps `middle-east` to the Guardian tag
  `world/middleeast`; providers without topic support return an empty list (the `NewsProvider`
  default), so the merged topic feed is simply what the configured sources offer.

### 6.2 Bookmarks

```
ArticleCard / FeaturedArticle / ArticleDetail bookmark button
  └─ DashboardController or BookmarksController
       └─ Task on "bookmark-worker"/"bookmarks-loader" executor
            └─ BookmarkService.toggle() / remove() / listAll()
                 └─ BookmarkRepository (interface)
                      └─ SqliteBookmarkRepository
                           └─ SqliteDatabase transaction / query
```

- `ArticleCardController`, `FeaturedArticleController` and `ArticleDetailController` show bookmark
  state and report toggles through callbacks; they never touch the repository.
- `DashboardController` loads bookmarked keys asynchronously at startup, toggles on its bookmark
  executor, updates indicators in place without rebuilding cards, and reloads keys when returning
  to Home.
- `BookmarksController` reads saved stories on its own executor, renders the same article-card
  component, and reuses the detail view with "Back to bookmarks" wording. Removing a bookmark
  refreshes the list to the empty state when the last one is removed.
- `BookmarkService` is the sync point that converts `NewsArticle` to `Bookmark` using an injectable
  `Clock`, and notifies listeners after changes (listener failures are logged and isolated).

### 6.3 Preferences and theme

```
SettingsController / CategoriesController / AppShell theme toggle
  └─ UserSettingsManager (single write path, immutable snapshot)
       ├─ listener → ThemeService.apply(theme) → swap token stylesheet
       ├─ listener → PreferencesService → "preferences-persister" executor
       │                                → SQLite repositories (single transaction)
       └─ listener → DashboardController (reload feed only when feed preferences changed)
                   → CategoriesController / SettingsController / AppShell presentation
```

- `UserSettingsManager.update(...)` detects no-op updates with record equality and skips
  notification and persistence.
- `SettingsController` and `CategoriesController` both write through the same manager and
  re-synchronise their controls from listener notifications, so they cannot disagree. They
  marshal updates onto the JavaFX Application Thread with `Platform.runLater` when necessary.
- Preferences are immutable `UserPreferences` snapshots: `theme`, `language`, `country`,
  `preferredCategories`, `preferredSources`.
- `ThemeService` only manages scene stylesheets; it never chooses a theme. `base.css` stays
  attached and only the token sheet (`light.css` or `dark.css`) is swapped.
- Reset restores `UserPreferences.defaults()` (light, `en`, `us`, no category or source filters)
  through the same manager, so it persists and re-themes automatically.

### 6.4 Navigation and surfaces

`AppShellController` owns the chrome: brand/sidebar, navigation buttons, search field, theme
toggle, Refresh button, status pill and version label. The content area is a `StackPane` hosting
five included views:

| Destination | FXML / controller | Notes |
|---|---|---|
| Home | `dashboard.fxml` / `DashboardController` | Feed, chips, search, detail view, bookmarks. |
| Discover | `discover.fxml` / `DiscoverController` | Section and curated topic cards. |
| Bookmarks | `bookmarks.fxml` / `BookmarksController` | Persisted saved stories + detail. |
| Categories | `categories.fxml` / `CategoriesController` | Follow toggles for Home filtering. |
| Settings | `settings.fxml` / `SettingsController` | Appearance, region, categories, sources, reset. |

Only one view is visible and managed at a time. The active nav button receives
`nav-button-active`; the shell calls `onShown()`/`refresh()` hooks when a surface becomes visible.
Searching while not on Home switches to Home automatically.

---

## 7. Threading model

The JavaFX Application Thread performs only UI work. Blocking operations are off-thread:

| Work | Mechanism | Notes |
|---|---|---|
| Feed load / search / category / topic | `Task` on dashboard's single-thread `news-loader` executor | Older requests are cancelled; stale results are dropped by request id. |
| Bookmark key load and toggles | `Task` on `bookmark-worker` executor | Indicator updates happen on the FX thread via `Task` handlers. |
| Bookmarks list load/remove | `Task` on `bookmarks-loader` executor | Same request-id guard. |
| Preference writes | Single-thread `preferences-persister` executor in `PreferencesService` | Writes occur in change order off the FX thread; closed with a short flush wait. |
| Remote images | JavaFX background image loader via `ImageSupport` (daemon threads, timeouts, retries, URL de-duplication, LRU cache) | Failed/non-http(s) URLs fall back to the designed placeholder; AVIF/WebP are not negotiated so JavaFX can always decode the response. |
| SQLite access | `SqliteDatabase.query` / `inTransaction` synchronized on the database instance | One shared connection; repository methods never close it. |

`NewsService`, `BookmarkService`, providers, mappers and repositories are free of JavaFX types and
can be called from any background thread.

---

## 8. Error handling and degradation

- **Providers** translate transport and payload failures into `NewsProviderException` with a
  `Reason`, retryability and a user-facing message. `NewsApiClient` retries transient failures with
  exponential backoff, honours `Retry-After` and enforces a one-request-per-second floor.
- **Fetcher** collects successful batches; if at least one provider answers, partial success is
  shown. If all fail, the first failure reaches the dashboard, which shows the retryable error
  state and status message.
- **Dashboard / Bookmarks** distinguish empty results from failures: empty states have contextual
  copy and actions ("Clear search", "Show all stories", "Try again", "Browse stories").
- **Database** wraps failures in `DatabaseException`. If the on-disk database cannot be opened or
  migrated, `Main` falls back to an in-memory database for the session and reports the degraded
  state in the status pill. Repository read/write failures in controllers become status messages
  and retryable empty states rather than crashes.
- **Preferences** save failures are logged and reported as "Could not save preferences"; the
  in-memory session state remains usable.
- **Listeners** are isolated: one throwing preference, bookmark, or save-error callback does not
  prevent other listeners from running.

---

## 9. Styling and theming contract

- Every FXML file is structure plus `styleClass` references.
- `base.css` contains layout, typography, spacing, states and token references; it contains no
  literal hex/rgb colors (only the structural keyword `transparent` is allowed).
- `light.css` and `dark.css` define the complete `-c-*` token set. Both themes are expected to
  define every token `base.css` references.
- Controllers never call `setStyle` to set colors; theme switching happens only through
  `UserSettingsManager` → `ThemeService`.

See [`UI_DESIGN.md`](UI_DESIGN.md) for the full token table, component contracts and accessibility
rules.

---

## 10. Extension points

- **New provider:** implement `NewsProvider` (and a `NewsMapper` if the payload differs), add
  credentials in `ApiKeys`, and register it in `NewsProviderFactory`.
- **New curated topic:** add the slug mapping in `GuardianNewsProvider` (or another provider's
  `newsByTopic`) and a `DiscoverController.DiscoverTopic` card; `NewsService` and the dashboard
  topic mode already handle it.
- **New category:** update `NewsCategoryFactory`; Discover, Categories, Settings and dashboard
  chips derive from the catalogue.
- **New preference:** extend `UserPreferences` with a `with*` copy, add a manager setter, and add
  schema/repository support through a new versioned migration in `SqliteDatabase`.
- **New documented surface:** add an FXML include to `app-shell.fxml`, a `Destination` entry and
  nav button in `AppShellController`, and inject its service(s) in `Main` → `init`.
