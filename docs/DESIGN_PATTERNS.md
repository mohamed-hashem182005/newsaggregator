# Design Patterns Used in News Aggregator

This document is the complete catalogue of design patterns that are actually implemented in the
project, with the classes that implement them. Deck slides 7–9 present the same catalogue visually
(see [`PRESENTATION.md`](PRESENTATION.md)).

The PRD explicitly required **Singleton** and **Factory** patterns; every service, repository and
controller beyond those is constructor-injected. The remaining patterns emerged naturally from
keeping the JavaFX UI, the HTTP providers and the SQLite layer decoupled and testable.

## Quick reference

| # | Pattern | Category | Implemented by | Purpose in this project |
|---|---|---|---|---|
| 1 | **Singleton** | Creational (GoF) | `singleton/NewsDataFetcher`, `singleton/UserSettingsManager` | One shared news fetch/cache/merge point and one preference write path. |
| 2 | **Factory** (static factory methods) | Creational (GoF) | `factory/NewsProviderFactory`, `factory/NewsCategoryFactory`, `factory/NewsContentFactory`; `NewsService.createDefault()`, `Bookmark.of(...)` | Centralize choice/creation of providers, categories and safe content. |
| 3 | **Builder** | Creational (GoF) | `api/ApiRequest.Builder`, `api/NewsApiClient.Builder`, `model/NewsArticle.Builder` | Construct immutable requests, HTTP client and articles step by step; safe URL encoding/redaction and test configuration. |
| 4 | **Repository** | Structural / persistence (PoEAA) | `repository/BookmarkRepository`, `repository/UserPreferencesRepository`, `repository/impl/SqliteBookmarkRepository`, `repository/impl/SqliteUserPreferencesRepository` | Persistence behind interfaces so services and controllers never see SQL/JDBC. |
| 5 | **Adapter / Mapper** | Structural (GoF) | `mapper/NewsMapper`, `mapper/GNewsNewsMapper`, `mapper/GuardianNewsMapper` | Convert each provider's JSON payload into the domain `NewsArticle` model. |
| 6 | **Strategy** | Behavioral (GoF) | `domain/NewsProvider` with `GNewsProvider`, `GuardianNewsProvider`, `MockNewsProvider`; `api/NewsApiClient.Transport` and `Sleeper` | Interchangeable news sources selected at runtime; injectable HTTP transport and sleep behavior for tests. |
| 7 | **Facade / Service Layer** | Structural (GoF) / architectural | `service/NewsService`, `service/BookmarkService`, `service/PreferencesService`, `service/ThemeService` | Small application API hiding fetchers, repositories, settings persistence and stylesheet switching. |
| 8 | **Dependency Injection / Composition Root** | Architectural | `Main`; constructor injection in services, repositories, `NewsApiClient` and controllers | Build the object graph explicitly; swap fakes, repositories and fixed clocks in tests without a framework. |
| 9 | **Observer** | Behavioral (GoF) | `UserSettingsManager.addListener/removeListener`, `BookmarkService.addListener/removeListener`, `PreferencesService.enableAutoSave`; JavaFX property/binding listeners | Notify screens when preferences, theme or bookmarks change; keep JavaFX controls in sync. |
| 10 | **MVC + Data Binding** | Architectural | `fxml/*.fxml` + `controller/*Controller` + immutable model records; JavaFX observable properties | Separate view structure, event handling, domain/services and bound UI state. |
| 11 | **Immutable Value Object / DTO** | Behavioral / data | Java records `NewsArticle`, `NewsQuery`, `Bookmark`, `ApiResponse`; immutable `UserPreferences` | Validated, thread-safe snapshots passed between background workers and the JavaFX Application Thread. |
| 12 | **Cache-aside + Fallback** | Architectural / reliability | `NewsDataFetcher` (10-minute cache, `invalidate()`), `ImageSupport` (LRU cache, in-flight URL de-duplication), `MockNewsProvider` fallback | Protect API quotas, speed repeat views, and degrade gracefully when providers or images fail. |

## How each pattern is applied

### 1. Singleton
- **`NewsDataFetcher.getInstance()`** — single entry point for fetching from all configured providers,
  merging partial results, de-duplicating by canonical article key, sorting newest-first and caching
  responses for 10 minutes (`invalidate()` backs the Refresh button). It has no JavaFX dependency, so
  controllers call it through background `Task`s.
- **`UserSettingsManager.getInstance()`** — single runtime source of truth and write path for
  `UserPreferences` (theme, language, country, preferred categories and sources). It notifies
  listeners whenever preferences change.
- Both use an eager `private static final INSTANCE` and a private constructor.

### 2. Factory (static factory methods)
- **`NewsProviderFactory.create(ApiKeys[, NewsApiClient])`** — returns configured live providers in
  priority order (GNews, then Guardian). If no key is configured it returns `MockNewsProvider` only;
  sample stories are never mixed into a live feed. `mock()` creates the offline provider.
- **`NewsCategoryFactory`** — maps provider vocabulary, stored slugs and names to the canonical
  `NewsCategory` catalogue.
- **`NewsContentFactory`** — builds safe excerpts, reading time and attribution lines for cards and
  the detail view.
- Supporting static factories: `NewsService.createDefault()` wires production dependencies;
  `Bookmark.of(...)` creates timestamped bookmark snapshots; `ApiRequest.builder(...)`,
  `NewsApiClient.builder(...)` and `NewsArticle.builder()` are factory entry points to builders.

### 3. Builder
- **`ApiRequest.Builder`** — builds an immutable HTTP request with encoded query parameters, headers
  and a log-safe `describe()` that redacts credential parameters (`apikey`, `key`, `token`, ...).
- **`NewsApiClient.Builder`** — configures the client's `Transport`, `Sleeper`, `Clock`, object
  mapper, max attempts, base backoff and minimum request interval. Tests inject a fake transport,
  no-op sleeper and fixed clock to test retries/throttling without real waits.
- **`NewsArticle.Builder`** — used by `GNewsNewsMapper` and `GuardianNewsMapper` to assemble optional
  provider fields before the compact record constructor normalises them.

### 4. Repository
- Interfaces in `repository/` define storage operations in domain terms:
  - `BookmarkRepository`: `save`, `removeByKey`, `exists`, `findAllKeys`, `findAll`, `count`.
  - `UserPreferencesRepository`: `load`, `save`.
- `SqliteBookmarkRepository` and `SqliteUserPreferencesRepository` implement them using prepared
  statements and transactions on the injected `SqliteDatabase`.
- Services depend only on the interfaces, so tests use in-memory/temporary SQLite databases and the
  JavaFX layer contains no SQL.

### 5. Adapter / Mapper
- `NewsMapper.map(JsonNode payload, NewsCategory fallbackCategory, String language)` is the adapter
  contract from a provider's wire format to the application's domain model.
- `GNewsNewsMapper` and `GuardianNewsMapper` handle each provider's field names, image formats, date
  parsing, category defaults and invalid-item skipping.
- `NewsArticle` is the single normalised model the rest of the application consumes, independent of
  provider.

### 6. Strategy
- **`NewsProvider`** is the interchangeable news-source algorithm: `topHeadlines`, `searchNews`,
  `newsByCategory`, and an optional `newsByTopic` hook (default returns an empty list so providers
  without topic support simply contribute nothing).
- Implementations: `GNewsProvider` (primary live), `GuardianNewsProvider` (secondary live, supports
  curated topics such as Middle East) and `MockNewsProvider` (deterministic sample data).
- **`NewsApiClient.Transport`** and **`Sleeper`** are functional-interface strategies that let tests
  replace real HTTP and `Thread.sleep` with deterministic fakes.

### 7. Facade / Service Layer
- **`NewsService`** hides provider selection, query construction from preferences, preferred
  category/source filtering and the `NewsDataFetcher` singleton behind simple calls: `topHeadlines()`,
  `newsByCategory(...)`, `search(...)`, `newsByTopic(...)`, `refresh()`.
- **`BookmarkService`** hides `BookmarkRepository` persistence and notifies listeners on toggles.
- **`PreferencesService`** coordinates `UserPreferencesRepository` and `UserSettingsManager`, seeds
  defaults on first launch and auto-saves changes on a background writer.
- **`ThemeService`** hides JavaFX stylesheet swapping; it installs `base.css` plus the selected
  `light.css` or `dark.css` token sheet.
- Controllers depend on these services, not on providers, SQLite or CSS details.

### 8. Dependency Injection / Composition Root
- `Main` is the only composition root. It opens SQLite (falling back to an in-memory database on
  failure), creates repositories and services, loads `app-shell.fxml`, attaches `ThemeService`, then
  calls `AppShellController.init(settings, newsService, bookmarkService)`, which injects dependencies
  into the child controllers.
- Constructor injection is used across `NewsService`, `BookmarkService`, `PreferencesService`,
  `ThemeService`, `Sqlite*Repository`, `NewsApiClient`, providers and controllers. There is no
  service-locator lookup except the two intentional singletons.

### 9. Observer
- **`UserSettingsManager`** maintains a listener list; `ThemeService` (via a listener registered in
  `Main`), `PreferencesService` (auto-save), and `DashboardController` (feed reload) subscribe.
- **`BookmarkService`** maintains `Runnable` listeners so screens can refresh bookmark indicators.
- **JavaFX property/binding listeners** are the UI-level observer: the `focus-within` pseudo-class is
  toggled from `searchField.focusedProperty()`, theme icons/tooltips update with the theme, and
  responsive grids bind to `ScrollPane.viewportBoundsProperty()`.
- Listener notification isolates subscriber failures (a failing listener is logged and does not
  break other listeners or the write).

### 10. MVC + Data Binding
- **View:** FXML files under `src/main/resources/fxml/` define the shell and five surfaces plus
  reusable article card, featured story, detail and empty-state components.
- **Controller:** `*Controller` classes handle user events, debounce search, select which surface is
  visible, manage background tasks and update bound controls.
- **Model/domain:** immutable records (`NewsArticle`, `UserPreferences`, `Bookmark`, `NewsQuery`) and
  services own data and behavior; controllers never contain SQL or HTTP.
- **Data binding:** JavaFX properties and bindings connect model/control state to UI (progress
  indicator, button disable states, `ImageView.fitWidth/fitHeight`, hero media height).

### 11. Immutable Value Object / DTO
- `NewsArticle` — normalised article with compact-constructor validation/normalisation; exposes
  `canonicalKey()` for de-duplication and safe `builder()` construction.
- `NewsQuery` — validated query parameters (language, country, page, pageSize).
- `Bookmark` — saved article + timestamp snapshot, so bookmarks render offline.
- `ApiResponse` — immutable HTTP status/body/headers record.
- `UserPreferences` — immutable preference snapshot; listeners receive copies, which keeps
  background persistence and JavaFX readers thread-safe.

### 12. Cache-aside + Fallback
- **`NewsDataFetcher`** checks its `ConcurrentHashMap` cache before contacting providers, stores
  results with a 10-minute TTL, and supports explicit invalidation for Refresh. A failing provider
  does not erase results from other providers; if all fail, the error is reported for an actionable
  empty state.
- **`ImageSupport`** caches decoded images in an LRU cache and de-duplicates concurrent requests for
  the same URL; failed/unsupported images fall back to the designed placeholder on daemon loader
  threads.
- **Sample-mode fallback:** when no API keys are configured, `NewsProviderFactory` uses
  `MockNewsProvider`; if the SQLite file cannot be opened, `Main` falls back to an in-memory database
  and reports degraded storage.

## Where the patterns live by package

```text
singleton/        Singleton                  NewsDataFetcher, UserSettingsManager
factory/          Factory                    NewsProviderFactory, NewsCategoryFactory, NewsContentFactory
model/, api/      Builder, Value Object      ApiRequest.Builder, NewsApiClient.Builder, NewsArticle.Builder
repository/       Repository                 BookmarkRepository, UserPreferencesRepository + Sqlite impls
mapper/           Adapter / Mapper           NewsMapper, GNewsNewsMapper, GuardianNewsMapper
domain/, api/     Strategy                   NewsProvider implementations; Transport, Sleeper
service/          Facade / Service Layer     NewsService, BookmarkService, PreferencesService, ThemeService
Main.java         DI / Composition Root      constructs and injects the graph
singleton/, service/, ui/  Observer          listener lists + JavaFX property bindings
controller/ + fxml/        MVC + Data Binding
model/, api/      Immutable Value Object     NewsArticle, NewsQuery, Bookmark, ApiResponse, UserPreferences
singleton/, ui/util/       Cache-aside / Fallback  NewsDataFetcher cache, ImageSupport LRU/dedup
```

## Related documentation

- [`ARCHITECTURE.md`](ARCHITECTURE.md) — layers, composition root, request flow and threading.
- [`DATABASE.md`](DATABASE.md) — SQLite schema, repositories and migrations.
- [`PRESENTATION.md`](PRESENTATION.md) — slide-by-slide guide, including slides 7–9 on patterns.
