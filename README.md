# News Aggregator

A professional desktop news aggregator built with **Java 21**, **JavaFX 21**, **FXML**, **CSS**,
**Maven**, **HttpClient**, **SQLite** and **Jackson**. Pure Java desktop application — no Spring
Boot, no web UI framework, no backend.

> **Status: Phases 1–8 implemented.** The app runs on bundled sample data with no credentials, or
> on live GNews and Guardian feeds when keys are configured. It includes search, category and
> curated-topic browsing (including **Middle East** via Guardian's `world/middleeast` tag),
> article details, persistent bookmarks, persisted theme/region/feed preferences, category
> following, light/dark themes, responsive full-width grids, a reliable async image loader and
> SQLite schema management. The automated suite passes **291 tests** with 0 failures. Remaining
> limitations are listed at the bottom of this file.

![Home dashboard in the light theme](docs/screenshots/home-light.png)

*Home dashboard (light theme, 1280×800). More captures: [`docs/screenshots/`](docs/screenshots/).*

---

## Requirements

| Tool | Version used | Notes |
|------|--------------|-------|
| JDK | 21 (Temurin 21.0.13) | JavaFX 21 requires JDK 21+ |
| Maven | 3.10.0 | 3.8+ works |
| OS | Windows / macOS / Linux | JavaFX native binaries resolve through Maven |
| Display | 1280×800 default, 1024×640 minimum | JavaFX UI needs a desktop session |

JavaFX runtime modules come from Maven Central — no separate SDK installation is needed.

---

## Run

```bash
# Works offline with no credentials: 18 fictional sample articles
mvn clean javafx:run
```

To use live providers, supply `GNEWS_API_KEY` and/or `GUARDIAN_API_KEY`, either as environment
variables or in the git-ignored `config.local.properties`:

```properties
gnews.api.key=your-gnews-key
guardian.api.key=your-guardian-key
```

See [`docs/API_SETUP.md`](docs/API_SETUP.md) for credential resolution, provider priority, limits
and troubleshooting. With no keys the app stays in sample-data mode and never mixes sample data
into a live feed.

While running, the app stores its local database at `~/.newsaggregator/news-aggregator.db`
(schema v1). See [`docs/DATABASE.md`](docs/DATABASE.md).

---

## Test and build

```bash
# Full clean compile + test suite (offline, no API keys needed)
mvn -B clean test

# Compile only
mvn -B -q -DskipTests compile

# Thin jar build (run with javafx:run; no bundled launcher)
mvn clean package
```

Verified commands and results:

```text
mvn -B clean test     → Tests run: 291, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS
mvn -B javafx:run     → window opens; mock and live provider modes verified
```

The runtime UI was also checked with both live providers configured: real GNews/Guardian stories
and remote images load, theme/preferences/bookmarks persist across restarts, and the Discover
Middle East topic renders live Guardian results. See [`docs/TESTING.md`](docs/TESTING.md) for the
manual verification checklist and automated coverage.

---

## Features

### Home / dashboard

- Lead story, responsive article card grid, result count, section chips and a centered
  medium-width search bar in the top bar.
- The grid reflows and stretches cards to fill the viewport (3 columns at the default size,
  4 when maximised, 2 at the minimum size) with no right-hand whitespace.
- All loading goes through `NewsService` on a background worker; the JavaFX Application Thread is
  never blocked. Search is debounced (400 ms) and stale responses are discarded.
- Category chips and search are provider-backed; explicit category, search and topic views ignore
  Home preference filters.
- In-app article detail view with byline, date, cover-cropped hero image/placeholder, excerpt,
  attribution and publisher link, centred in a 1080 px reading column. No full copyrighted text
  is reproduced.
- Remote images load asynchronously through `ImageSupport` with timeouts, retries, request
  de-duplication, an LRU cache and a designed placeholder fallback; JavaFX-unsupported AVIF/WebP
  negotiation is avoided so CDN images render reliably.
- Bookmark buttons on featured, card and detail views with state synchronised across screens.
- Refresh bypasses the 10-minute response cache and reports results in the status pill.

### Discover

- Browsable cards for every focused section (World, Politics, Business, Technology, Science,
  Health, Sports, Entertainment).
- Curated **Middle East** topic card. It calls `NewsService.newsByTopic("middle-east")`;
  `GuardianNewsProvider` maps this to the Guardian tag `world/middleeast` for precise regional
  coverage. Providers without topic support contribute nothing, so in sample-data mode the topic
  shows a friendly empty state.
- Clicking a card navigates Home and displays that category/topic feed.

### Bookmarks

- Saved to SQLite along with the full normalised article metadata so bookmarks remain readable
  offline after they leave the provider feed window.
- Dedicated Bookmark screen lists newest saved first, supports opening the detail view, and removes
  bookmarks from the card or detail view.
- Empty state links back to Home.

### Categories

- Follow/unfollow toggles for all canonical sections.
- Preferences are shared with Settings and persisted; Home shows only followed categories when at
  least one is selected (all sections when none are followed).
- Summary label explains the current effect on Home.

### Settings

- Appearance: Light / Dark, applied through `UserSettingsManager` → `ThemeService`.
- Region: language and country selectors (15 options each; validated ISO codes) sent to providers
  that support them, such as GNews.
- Preferred categories and preferred sources (add/remove publisher pills) for Home filtering.
- Reset preferences restores light theme, English (US), and clears category/source filters.
- Every change saves automatically on a background preferences writer; storage failures surface as
  a status message.

### Themes and persistence

- Tokenized CSS: `base.css` holds structure/spacing/states and contains no literal colors;
  `light.css` and `dark.css` supply all color tokens.
- SQLite schema v1 with `user_preferences`, `preferred_categories`, `preferred_sources`,
  `bookmarks`, foreign keys with cascade, prepared statements, transactions, WAL and
  `PRAGMA user_version` migration tracking.
- If the on-disk database cannot be opened, the app falls back to an in-memory database for the
  session and tells the user via the status pill.

### Live providers and sample mode

| Credentials present | Providers used |
|---|---|
| none | `MockNewsProvider` (18 fictional sample articles, no images, `example.com` links blocked) |
| `GNEWS_API_KEY` | `GNewsProvider` (primary; free-tier limits respected) |
| `GUARDIAN_API_KEY` | `GuardianNewsProvider` (sections, authors, content types, curated tags) |
| both | `GNewsProvider` + `GuardianNewsProvider` merged, de-duplicated and sorted |

- `NewsApiClient` is the only HTTP class: timeouts, retries with exponential backoff,
  `Retry-After`, one-request-per-second floor, status-to-reason mapping and redacted request logs.
- Remote article images load asynchronously via `ImageSupport`; missing/failed/non-http(s) URLs
  keep the designed placeholder.
- Credentials never appear in logs, FXML, CSS, `app.properties` or SQLite.

---

## Architecture at a glance

```
src/main/java/com/newsaggregator/
├── Main.java                  composition root: SQLite open/fallback, prefs seed, theme, wiring
├── config/                    AppConfig, ApiKeys, ThemeMode
├── controller/                AppShell, Dashboard, Discover, Bookmarks, Categories, Settings,
│                              ArticleCard, FeaturedArticle, ArticleDetail, EmptyState
├── ui/component/              CardSupport (badges, images, open behaviour)
├── ui/util/                   ArticleLinks, Browser, CategoryCatalog, ImageSupport, TimeAgo
├── service/                   NewsService, BookmarkService, PreferencesService, ThemeService
├── singleton/                 NewsDataFetcher, UserSettingsManager
├── domain/                    NewsProvider, NewsQuery, NewsProviderException
├── api/                       NewsApiClient, ApiRequest, ApiResponse
│   └── provider/              GNewsProvider, GuardianNewsProvider, MockNewsProvider
├── mapper/                    GNewsNewsMapper, GuardianNewsMapper, NewsMapper
├── factory/                   NewsCategoryFactory, NewsContentFactory, NewsProviderFactory
├── model/                     NewsArticle, NewsCategory, NewsSource, NewsContent, Bookmark,
│                              UserPreferences, ContentType
├── database/                  SqliteDatabase, DatabaseException
├── repository/                UserPreferencesRepository, BookmarkRepository
│   └── impl/                  SqliteUserPreferencesRepository, SqliteBookmarkRepository
└── util/                      IsoCodes, Json, UrlNormalizer
```

Required patterns used:

- **Singletons:** `NewsDataFetcher` (fetch/merge/dedupe/cache) and `UserSettingsManager` (single
  preference write path).
- **Factories:** `NewsCategoryFactory`, `NewsContentFactory`, `NewsProviderFactory` (static
  methods on final classes).
- **Constructor injection:** every other service, repository, database instance and controller
  receives its collaborators from `Main` or its parent.

Resources include `app-shell.fxml`, `dashboard.fxml`, `discover.fxml`, `bookmarks.fxml`,
`categories.fxml`, `settings.fxml`, reusable component FXML files, tokenized CSS,
`db/migration/V1__initial_schema.sql`, config/mock data and `logback.xml`.

See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for request flows, threading, lifecycle and
extension points.

---

## Documentation

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — layers, composition root, flows, threading,
  errors, theming contract.
- [`docs/DESIGN_PATTERNS.md`](docs/DESIGN_PATTERNS.md) — complete catalogue of all design patterns
  implemented in the project with class references and rationale.
- [`docs/DATABASE.md`](docs/DATABASE.md) — location, PRAGMAs, schema v1, migrations, repository
  contracts, tests and limitations.
- [`docs/TESTING.md`](docs/TESTING.md) — automated test strategy, commands, coverage, manual
  verification checklist.
- [`docs/API_SETUP.md`](docs/API_SETUP.md) — provider credentials, resolution order, limits,
  failure modes, troubleshooting.
- [`docs/API_RESEARCH.md`](docs/API_RESEARCH.md) — provider comparison behind the primary/secondary
  choice.
- [`docs/UI_DESIGN.md`](docs/UI_DESIGN.md) — implemented surfaces, components, token table, states
  and accessibility. Reference screenshots: [`docs/screenshots/`](docs/screenshots/).
- [`docs/PRESENTATION.md`](docs/PRESENTATION.md) — slide-by-slide presentation guide with speaker
  notes and demo walkthrough; the editable deck is
  [`presentation/NewsAggregator-Presentation.pptx`](presentation/NewsAggregator-Presentation.pptx).
- [`design-system/news-aggregator/MASTER.md`](design-system/news-aggregator/MASTER.md) and
  `design-system/news-aggregator/pages/` — persisted design-system decisions.
- [`src/main/resources/PRD.md`](src/main/resources/PRD.md) — authoritative product requirements.

---

## Design system

Generated and persisted with the `ui-ux-pro-max` skill, then adapted for JavaFX. The implemented
UI is tokenized: structure in FXML/`base.css`, colors only in `light.css`/`dark.css`. Typography
uses system serif/sans faces (no bundled font dependency). See
[`docs/UI_DESIGN.md`](docs/UI_DESIGN.md) for the full token values and component contracts.

---

## Phase plan

| Phase | Scope | Status |
|-------|-------|--------|
| 1 | Environment, Maven + JavaFX, package structure, starter window | **done** |
| 2 | Domain models, singleton + factory patterns, unit tests | **done** |
| 3 | Provider abstraction, GNews + Guardian + mock providers, mapping, error handling | **done** |
| 4 | Design system, dashboard, reusable FXML components, themes | **done** |
| 5 | Controllers → services, live data, search, filters, article details | **done** |
| 6 | SQLite, bookmarks, preferences, theme persistence, Discover/Categories/Settings | **done** |
| 7 | Polish, curated Middle East topic, full workflow verification, documentation | **done** |
| 8 | Final UI polish: responsive grids, reliable image loader, centred search bar, detail layout, presentation | **done** |

---

## Known limitations

- **No pagination/"Load more":** each feed request uses the first page (20 stories requested;
  GNews clamps to 10 per request, Guardian to 50). Refresh reloads the first page.
- **No background auto-refresh:** feeds update on launch, navigation/filter change, preference
  change or manual Refresh; cached responses last 10 minutes.
- **Curated topics are Guardian-only:** the Middle East topic uses Guardian's `world/middleeast`
  tag and returns Guardian (English) stories. GNews has no tag equivalent and contributes nothing
  to that topic; providers are not scraped. In sample-data mode the topic is empty.
- **Region preferences apply only where supported:** GNews uses language/country; Guardian is
  English-only and does not receive language/country parameters. The UI copy notes this.
- **Sample articles have no images and fictional links:** placeholders and the "connect an API key"
  status are intentional in mock mode. Live images depend on provider URLs being reachable.
- **Bookmarks are metadata-only offline:** saved cards/details store provider metadata and excerpt,
  not full article text; publishing links require a browser/network.
- **Single local profile:** one SQLite preference row (id = 1); no accounts, sync or multi-profile
  support. Database path is fixed under the user home directory.
- **Schema v1 only:** migration infrastructure is in place, but no v2 migration exists.
- **No packaged installer or fat jar:** `mvn javafx:run` is the supported launch command; the Maven
  `package` output is a thin jar and does not bundle a Java runtime/launcher.
- **System fonts only:** no bundled OFL fonts, no skeleton screens, entrance animations or image
  fade-in; the UI is intentionally motion-light.
- **Automated tests are non-UI:** FXML/controller wiring, live network calls and visual rendering
  were verified manually at runtime; there is no TestFX/Monocle suite or visual regression
  baseline in the repository.
- **GNews/Guardian free tiers are non-commercial:** check each provider's licensing/attribution
  terms before any production or commercial use.

---

## Security and licensing notes

- No API keys exist in the repository, FXML, CSS, logs or SQLite. Credentials come from environment
  variables or a git-ignored `config.local.properties`; `config.local.properties.example` contains
  empty values only.
- If a key is ever committed or shared publicly, rotate it at the provider — removing the commit is
  not enough.
- `ApiKeys.toString()` and `ApiRequest.describe()` redact credentials; HTTP logs contain provider,
  path, status and timing, not full URLs or response bodies.
- The app always attributes the publisher and links to the original article. It does not scrape,
  bypass provider restrictions, or redistribute full copyrighted articles or images.
- News article metadata comes from GNews and The Guardian Open Platform under their respective
  terms.
