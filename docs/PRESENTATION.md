# Presentation Guide — News Aggregator

This guide accompanies the editable deck:

- **Deck:** [`presentation/NewsAggregator-Presentation.pptx`](../presentation/NewsAggregator-Presentation.pptx) — 19 slides, 16:9, dark editorial theme matching the application, with speaker notes on every slide.
- **Generator:** [`presentation/build_presentation.py`](../presentation/build_presentation.py) — rebuilds the deck from the reference screenshots in [`screenshots/`](screenshots/). Requires Python with `python-pptx` and `Pillow`:

  ```powershell
  python presentation/build_presentation.py
  ```

The deck uses the app's own dark-theme tokens (`#0E1116` background, `#F43F5E` accent, Georgia headlines, Segoe UI body) and pulls the same screenshots committed under `docs/screenshots/`, so slides and documentation stay in sync.

## Talk at a glance

| Item | Value |
|---|---|
| Audience | Instructor / reviewers / classmates |
| Length | ~12–15 minutes plus Q&A |
| Structure | Problem → features → architecture → UI/UX → persistence & trust → testing → demo → reflection |
| Demo | `mvn clean javafx:run` (sample mode works with no keys; live GNews + Guardian when keys are configured) |

## Suggested timing

| Slides | Section | Time |
|---|---|---|
| 1–3 | Title, agenda, motivation | 2 min |
| 4–5 | Features and pure-Java stack | 2 min |
| 6–11 | Architecture, full pattern catalogue, data flow, persistence | 5 min |
| 12–14 | UI/UX design system, article reader & image pipeline, screen tour | 3 min |
| 15–16 | Reliability/security/ethics, testing | 2 min |
| 17–19 | Run/demo, limitations & next steps, Q&A | 2 min |

---

## Slide-by-slide guide

### Slide 1 — Title: News Aggregator
**On screen:** Project title, pure-Java stack chips, maximised dark Home feed screenshot.
**Talking points:**
- "News Aggregator is a pure Java 21 / JavaFX 21 desktop news reader."
- It combines live GNews and Guardian feeds, a calm in-app reading view, and local-first personalization.
- It runs immediately with no credentials in sample mode; the deck screenshot is the live feed in the dark theme.
- Mention the agenda briefly before moving on.

### Slide 2 — Agenda
**On screen:** Six numbered section cards.
**Talking points:**
- Problem and goals → features and stack → architecture → core patterns → complete pattern catalogue (two slides) → data flow and persistence → UI/UX and image pipeline → screen tour → persistence, reliability and ethics → testing, demo and reflection.
- Signal that a short live demo comes near the end.

### Slide 3 — Motivation: News is noisy. Reading should be calm.
**On screen:** "The problem" vs "Our goals".
**Talking points:**
- Fragmented sources, cluttered publisher pages, no personal view, and fragile news APIs.
- Our goals: one reading surface (five screens in one shell), live when configured but useful offline, local-first personalization, and honest attribution.
- Emphasize the product rule: summaries and metadata only, always link to the publisher; never reproduce full copyrighted text.

### Slide 4 — Features: Everything the user can do
**On screen:** Six capability cards.
**Talking points:**
- **Home & Search:** lead story, responsive card grid, category chips, debounced search (400 ms, stale responses discarded), manual Refresh that bypasses the 10-minute cache.
- **Discover & Topics:** eight sections plus the curated **Middle East** topic backed by Guardian's `world/middleeast` tag.
- **Article Reader:** in-app detail with cover-cropped hero, byline, date, excerpt, attribution and publisher link.
- **Bookmarks:** save from card, featured story or detail; stored with metadata and excerpt so they still render offline.
- **Categories:** follow sections to shape Home; explicit category and topic views remain unfiltered.
- **Settings & Themes:** light/dark, language/country, preferred categories and sources, reset.

### Slide 5 — Technology: Pure Java desktop stack
**On screen:** Stack table plus constraints card.
**Talking points:**
- Java 21 (Temurin), JavaFX 21 with FXML and tokenized CSS, Maven with `javafx-maven-plugin`.
- `java.net.http.HttpClient` + Jackson for JSON; SQLite JDBC with WAL and schema version 1; JUnit 5 and SLF4J/Logback.
- Constraints respected: no Spring Boot, React, Angular or embedded browser; no SQL in controllers; no network/database work on the JavaFX Application Thread; keys only in environment variables or git-ignored `config.local.properties`, never in SQLite, logs, CSS or FXML.
- Sample mode works with zero credentials.

### Slide 6 — Architecture: Layered architecture, one composition root
**On screen:** Presentation → services → singletons/factories → API/providers + persistence.
**Talking points:**
- `Main` is the composition root: opens SQLite (with in-memory fallback), restores preferences, attaches `ThemeService`, builds `NewsService`, injects collaborators into the shell controller.
- Presentation layer: `app-shell.fxml`, five surface controllers, `CardSupport`, `ResponsiveGridSupport`, `ImageSupport`.
- Services: `NewsService` (single data source), `BookmarkService`, `PreferencesService`, `ThemeService`.
- Singletons: `NewsDataFetcher` (fetch/merge/dedupe/cache) and `UserSettingsManager` (single preference write path).
- Factories: `NewsCategoryFactory`, `NewsContentFactory`, `NewsProviderFactory`.
- Providers/mappers: `NewsApiClient`, GNews, Guardian, Mock, and provider-specific mappers normalizing to `NewsArticle`.
- Persistence: `SqliteDatabase` with prepared statements, transactions and migrations; user-preferences and bookmark repositories.

### Slide 7 — Design patterns: Required patterns, applied where they fit
**On screen:** Singleton / Factory / Injection columns.
**Talking points:**
- **Singleton:** one shared instance of `NewsDataFetcher` and `UserSettingsManager`; preference listeners keep UI surfaces in sync without shared mutable controllers.
- **Factory:** centralizes JSON→domain mapping and provider construction so live and sample providers never mix.
- **Constructor injection everywhere else:** tests pass fake HTTP transports, repositories and fixed clocks with no framework.
- Controllers stay thin: no SQL, no HTTP.
- This slide covers the required core; slides 8 and 9 give the complete pattern catalogue used across the codebase.

### Slide 8 — Design patterns 1/2: Pattern catalogue — core application patterns
**On screen:** Eight cards — Singleton, Factory (static), Builder, Repository, Adapter / Mapper, Strategy, Facade / Services, Dependency Injection — each with the classes that implement it.
**Talking points:**
- **Singleton:** `NewsDataFetcher.getInstance()` (fetch, cache, merge, de-duplicate) and `UserSettingsManager.getInstance()` (preference write path).
- **Factory (static):** `NewsProviderFactory` chooses live providers or sample data; `NewsCategoryFactory` maps categories/slugs; `NewsContentFactory` builds safe excerpts and attribution.
- **Builder:** `ApiRequest.Builder` encodes/redacts URLs safely; `NewsApiClient.Builder` configures retries, backoff, throttling, transport and clock; `NewsArticle.Builder` builds immutable articles in mappers.
- **Repository:** `BookmarkRepository` and `UserPreferencesRepository` interfaces with `Sqlite*Repository` implementations hide SQL from services and controllers.
- **Adapter / Mapper:** `NewsMapper` with `GNewsNewsMapper` and `GuardianNewsMapper` converts each provider's JSON into the domain `NewsArticle` model.
- **Strategy:** `NewsProvider` is the interchangeable algorithm (`GNewsProvider`, `GuardianNewsProvider`, `MockNewsProvider`); `NewsApiClient.Transport` and `Sleeper` are injectable strategies/seams for tests.
- **Facade / Service Layer:** `NewsService`, `BookmarkService`, `PreferencesService` and `ThemeService` provide simple application APIs over subsystems.
- **Dependency Injection (Composition Root):** `Main` constructs the graph explicitly; services, repositories and controllers receive collaborators via constructors.
- Mention that these patterns are not cosmetic — each one maps to a testability or separation-of-concerns decision.

### Slide 9 — Design patterns 2/2: Pattern catalogue — behavioral & architectural
**On screen:** Four cards — Observer, MVC + Data Binding, Immutable Value Object / DTO, Cache-aside + Fallback.
**Talking points:**
- **Observer:** `UserSettingsManager.addListener()` and `BookmarkService.addListener()` notify subscribed UI surfaces; `PreferencesService.enableAutoSave()` subscribes to settings changes; JavaFX property/binding listeners drive UI state (e.g. the `focus-within` search border).
- **MVC + Data Binding:** FXML files are views, `*Controller` classes handle user events and screen state, services hold behavior, immutable model records (`NewsArticle`, `UserPreferences`, `Bookmark`) carry data; JavaFX properties bind labels and controls.
- **Immutable Value Object / DTO:** `NewsArticle`, `NewsQuery`, `Bookmark` and `ApiResponse` are Java records with compact-constructor validation; immutability makes them safe to pass from background worker threads to the JavaFX Application Thread.
- **Cache-aside + Fallback:** `NewsDataFetcher` caches responses for 10 minutes with `invalidate()` for Refresh; `ImageSupport` uses an LRU cache and in-flight request de-duplication; failed images/providers fall back to placeholders/sample mode instead of breaking the UI.
- Reference [`DESIGN_PATTERNS.md`](DESIGN_PATTERNS.md) for the full table with code references and rationale.

### Slide 10 — Data flow: From a click to a rendered card
**On screen:** Six-step pipeline plus threading and failure-handling cards.
**Talking points:**
- User action (chip, search typing, Discover topic, Refresh) → controller debounces search, tracks a request id, runs a `Task` on a worker thread.
- `NewsService` builds a provider-neutral `NewsQuery` from preferences → `NewsDataFetcher` checks the 10-minute cache, calls providers, merges, de-duplicates and sorts newest-first → mappers normalize → JavaFX thread rebuilds cards.
- Stale search responses are dropped by request id; Refresh bypasses the cache.
- Failure handling: partial provider failure still returns the stories that succeeded; total failure shows an actionable empty state and status pill; an unusable disk database falls back to in-memory storage with a warning.
- `ImageSupport` runs image downloads on daemon threads with timeouts, retries and a cache, so the UI thread never waits.

### Slide 11 — Persistence: SQLite keeps preferences and bookmarks local
**On screen:** Four table cards plus database guarantees.
**Talking points:**
- Database at `~/.newsaggregator/news-aggregator.db`, schema version 1 tracked with `PRAGMA user_version`.
- `user_preferences` (single row: theme, language, country), `preferred_categories` and `preferred_sources` (foreign keys to preferences with cascade delete), `bookmarks` (article key, title, source, category, excerpt, image URL, publisher URL, saved time).
- Prepared statements everywhere; multi-row updates in transactions; PRAGMAs `foreign_keys=ON`, `busy_timeout=5000`, WAL for file databases.
- Preferences auto-save sequentially on a background writer and flush on close.
- No API credentials in SQLite; bookmarks store publisher metadata and excerpts only.
- Tests cover in-memory and `@TempDir` file databases, reopen persistence, transactions, cascades and repository round trips.

### Slide 12 — UI/UX: A calm editorial design system in two themes
**On screen:** Light Home (1280×800) and dark Home (maximised) side by side.
**Talking points:**
- Token contract: `base.css` holds structure and states with no literal colors; `light.css` and `dark.css` supply every color. Red accent, neutral surfaces, Georgia serif headlines, Segoe UI chrome.
- The top search bar is centered at a medium 440 px width with a crisp SVG magnifier and a `:focus-within` blue border; the inner text field has no Modena ring.
- Responsive grids: `ResponsiveGridSupport` binds a `FlowPane` to the scroll viewport — 2 columns at the 1024 px minimum, 3 at the 1280 px default, 4 when maximised — and stretches cells to fill the row with no right-hand whitespace. A 2 px snap safety margin handles 125% DPI pixel snapping.
- Both screenshots show the same layout and visual hierarchy in light and dark themes.

### Slide 13 — Reading experience: The article reader and the image pipeline
**On screen:** Dark maximised article detail screenshot plus two explanation cards.
**Talking points:**
- Opening a card replaces the feed in the same surface; the reading column is centered and capped at 1080 px, labels use `minWidth="0"` and wrap, and the hero image uses a width-bound 16:9 height (200–440 px).
- The detail opens at the top: an initial scroll guard holds position while the hero height binding settles, and Back or Esc returns to the originating feed or bookmarks.
- `ImageSupport` details: daemon loader threads, 4 s connect / 6 s read timeouts, up to 3 attempts with backoff, in-flight URL de-duplication, 96-entry LRU cache, cover-crop through `ImageView.viewport`.
- Intermittent missing images were traced to CDNs negotiating AVIF/WebP, which JavaFX cannot decode; the loader now advertises only JPEG/PNG/GIF/BMP and falls back to the designed placeholder on failure.

### Slide 14 — Tour: The other surfaces
**On screen:** Four dark maximised screenshots — Discover, Categories, Settings, Bookmarks.
**Talking points:**
- **Discover:** section cards plus the curated Middle East topic; clicking a section opens its feed; clicking Middle East loads Guardian's tag feed.
- **Categories:** follow sections to shape Home; selection is shared with Settings and filters Home only.
- **Settings:** appearance, region, preferred categories and sources, reset; full-width stacked cards in an 880 px column.
- **Bookmarks:** saved stories newest first, removable in place or from detail; unreachable images keep the designed placeholder.
- All four stretch to the window width with the same shell, sidebar and visual language.

### Slide 15 — Trust: Reliability, security and responsible publishing
**On screen:** Three columns.
**Talking points:**
- **Reliability:** provider errors mapped to readable reasons with retry rules; partial failures still render; sequential off-thread preference saves flushed on shutdown; in-memory SQLite fallback.
- **Security:** keys from environment variables or git-ignored `config.local.properties`; example file holds empty values; `ApiKeys.toString()` and request logs redact credentials and full URLs; no keys in FXML, CSS, properties, logs or SQLite.
- **Responsible publishing:** publisher attribution on every card and detail, summaries/metadata only, sample `example.com` links blocked with clear feedback, no scraping or bypassing provider limits.

### Slide 16 — Verification: Automated tests plus manual UI sweeps
**On screen:** Big "291" stat, coverage summary, manual verification list.
**Talking points:**
- `mvn -B clean test` → **291 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS** across 29 test classes.
- Automated coverage: HTTP client behavior (status mapping, retries, backoff, throttling, timeouts); providers and mappers with JSON fixtures; singletons, services, preference filters and bookmark state; SQLite repositories in memory and temp files; responsive grid math; utilities (URL normalization, ISO codes, excerpts, time-ago).
- Manual sweeps: live GNews + Guardian feeds and images, sample mode with no keys, default/minimum/maximised layouts, light/dark themes and persistence across restarts, bookmarks and all sidebar flows, detail opening at top with hero image.
- Reference captures are stored in `docs/screenshots/`; full details are in [`TESTING.md`](TESTING.md).

### Slide 17 — Demo: Run it in under a minute
**On screen:** Terminal commands, demo checklist, deliverables.
**Talking points:**
- `mvn clean javafx:run` starts the app; no keys means sample mode with 18 fictional stories.
- Optional live keys go in git-ignored `config.local.properties` (`gnews.api.key`, `guardian.api.key`); see [`API_SETUP.md`](API_SETUP.md).
- Demo flow: Home feed → search typing → category chip → resize to show grid reflow → open a story → "Open at publisher" → save bookmark → toggle theme → show Bookmarks/Discover/Categories/Settings → restart to show persistence.
- Deliverables: Maven source + 291 tests, README + docs guides, PPTX deck + this guide, screenshots.

### Slide 18 — Reflection: What we learned, what is next
**On screen:** Lessons / limitations / next steps.
**Talking points:**
- **Lessons:** JavaFX CSS is not web CSS, so sizing belongs in FXML/Java where needed; responsive grids need viewport-aware column math and a snap margin; image CDNs negotiate formats; focus and dynamic layout race, so detail needs an initial scroll guard.
- **Limitations:** first page only (20 requested; GNews clamps to 10), no Load more or background auto-refresh; curated topics Guardian-only and empty in sample mode; single local profile, schema v1; thin jar launched via Maven; no TestFX/visual-regression suite; system fonts only and motion-light UI.
- **Next steps:** pagination/auto-refresh, `jlink`/`jpackage` installer, more curated topics and provider filters, TestFX smoke tests, optional bundled fonts.

### Slide 19 — Thank you / Q&A
**On screen:** "Questions?", recap stats (291 tests, 5 surfaces, 2 live providers + mock, 100% pure Java desktop), project pack links.
**Talking points:**
- Summarize: pure Java 21 / JavaFX 21 desktop client, five surfaces, live GNews + Guardian plus sample mode, SQLite-backed preferences and bookmarks, polished responsive editorial UI, 291 passing tests.
- Point to README and docs for deeper detail; invite questions or a live walkthrough.

---

## Demo script (live, ~3 minutes)

1. **Start:** run `mvn clean javafx:run` from the repository root. If live keys are configured, the status pill shows GNews/Guardian sources; if not, sample mode is clearly labelled.
2. **Home:** point out the centered search bar, featured story (full source/byline/Read story), category chips and card grid. Resize or maximize the window to show 2 → 3 → 4 columns with stretched cards and no right-hand gap.
3. **Search + filter:** type a query (e.g. "technology"), pause for the 400 ms debounce, then click a category chip; note the status pill and Clear search affordance.
4. **Reader:** click a card. Confirm it opens at the top, centered at 1080 px, with working hero image/placeholder and wrapped headline. Press Esc or Back to return.
5. **Bookmark + theme:** click the bookmark icon on a card or in the detail; toggle the theme; open Bookmarks to show the saved story.
6. **Other surfaces:** Discover → Middle East (live mode) or a section; Categories → follow/unfollow and note the summary; Settings → region/language/preferences.
7. **Persistence:** restart the app (or just mention it) to show the chosen theme, preferences and bookmarks are restored from `~/.newsaggregator/news-aggregator.db`.
8. **Fallback (optional):** mention that with no keys the same flow works on sample stories, and sample links are blocked from opening.

## Anticipated Q&A

| Question | Short answer |
|---|---|
| Why not use a web UI framework? | The brief required a pure Java desktop stack; JavaFX 21 + FXML + CSS keeps it a single process with no browser or JS runtime. |
| Where are the required patterns? | `singleton/NewsDataFetcher`, `singleton/UserSettingsManager`; `factory/NewsCategoryFactory`, `NewsContentFactory`, `NewsProviderFactory`; everything else constructor-injected from `Main`. See `docs/DESIGN_PATTERNS.md` and deck slides 7–9 for all patterns used. |
| How is the UI thread kept responsive? | All feed loads run in JavaFX `Task`s; bookmarks/preferences and images load on background executors/daemon threads; UI updates return to the FX thread. |
| What happens if a provider is down? | Partial results still render; total failure shows a readable empty state and status pill with retry; Refresh bypasses the cache. |
| Are API keys stored? | No — only environment variables or git-ignored `config.local.properties`; logs/`toString()` redact them and the database schema has no credential columns. |
| Why do some images show a placeholder? | Missing, dead or non-http(s) URLs fall back by design; the loader also avoids AVIF/WebP negotiation JavaFX cannot decode. |
| How is responsive layout tested? | `ResponsiveGridSupportTest` covers column math at 1024/1280/maximised widths, snap margin, narrow/zero viewport; plus manual sweep at those sizes. |
| What is not implemented? | Pagination/Load more, auto-refresh, non-Guardian curated topics, installer packaging, headless UI tests, bundled fonts. |

## Regenerating the deck

```powershell
python presentation/build_presentation.py
```

The script reads screenshots from `docs/screenshots/` and overwrites `presentation/NewsAggregator-Presentation.pptx`. To update a screenshot, replace the file in `docs/screenshots/` and rerun the script.
