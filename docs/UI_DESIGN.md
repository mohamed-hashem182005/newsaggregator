# UI design

**Status: implemented and UI-polished (Phases 1–8).** This document is the contract between the
visual design and the code. It covers all five surfaces, the layout, the token set, reusable
components, states and accessibility rules. The measured palette decisions and their rationale live
in [`../design-system/news-aggregator/MASTER.md`](../design-system/news-aggregator/MASTER.md) and its
page overrides. Reference screenshots live in [`screenshots/`](screenshots/).

---

## 1. Principles

1. **Reading first.** Article titles are the largest editorial type; chrome never competes with
   them. Categories, timestamps and sources are metadata and look like metadata.
2. **One accent.** Red is reserved for the brand, primary actions, active navigation and live
   coverage. Everything else is neutral so the accent keeps its meaning.
3. **Structure in FXML, appearance in CSS.** No FXML file contains a color, and no controller sets
   a color. Themes swap one token stylesheet while `base.css` stays in place.
4. **Honest states.** No image means a designed placeholder, not a broken frame. No credentials
   means "Sample data", not a fake live feed. Empty, loading, error and degraded-storage states are
   explicit and actionable.
5. **Keyboard parity.** Anything clickable is focusable, shows a focus ring and responds to
   <kbd>Enter</kbd> / <kbd>Space</kbd>.

---

## 2. Layout

```
┌──────────────┬──────────────────────────────────────────────────────┐
│  Sidebar     │  Top bar: search · status · refresh · theme          │
│  248 px      ├──────────────────────────────────────────────────────┤
│  brand       │  Active surface (one visible at a time)              │
│              │                                                      │
│  Home        │  Home:      page head · chips · featured · grid      │
│  Discover    │  Discover:  page head · section/topic card grid      │
│  Bookmarks   │  Bookmarks: page head · saved card grid / empty      │
│  Categories  │  Categories: page head · summary · follow tiles      │
│  Settings    │  Settings:  appearance · region · prefs · reset      │
│              │                                                      │
│  Settings    │                                                      │
│  version     │                                                      │
└──────────────┴──────────────────────────────────────────────────────┘
```

- Window: 1280×800 default, 1024×640 minimum.
- Sidebar is fixed at 248 px and does not scroll horizontally. Nav buttons fill the sidebar width
  so the active pill spans the full row.
- The top bar spans the full window. Its search field is centered horizontally at a medium width
  (440 px), with the status pill, Refresh button and theme toggle grouped at the right.
- Each surface scrolls inside its own `ScrollPane`; sidebar, top bar and status pill stay put.
  Content scroll panes are not focus-traversable, so keyboard focus moves straight to controls and
  cards instead of dead scroll containers.
- Home/dashboard content is 26 px top/bottom and 32 px left/right padding. Card surfaces use a
  `FlowPane` bound to the scroll viewport by `ResponsiveGridSupport`: the column count is derived
  from the available width and stretched cells fill the row with no right-hand whitespace
  (3 columns at 1280 px, 4 columns when maximised around 1550 px, 2 columns at the 1024 px
  minimum). Chips live in a `FlowPane` so they wrap on narrow windows.
- Discover and Categories use the same responsive `FlowPane` helper, so tiles stretch to fill the
  viewport at every width instead of leaving a fixed-width gap. Settings uses full-width stacked
  cards inside a centered column capped at 880 px.
- Detail views replace the feed/list inside the surface (not a separate window or modal); the
  detail reading column is centered and capped at 1080 px, and long titles/meta wrap instead of
  widening the page.
- When opened, the detail view is held at the top for the first layout pulses while the 16:9 hero
  height settles; the first real scroll, click or key press releases that guard.

### Spacing scale

`4 · 8 · 10 · 14 · 18 · 22 · 26 · 32` px. Component padding uses the lower half; layout separation
uses the upper half.

---

## 3. Typography

| Role | Face | Size | Weight |
|---|---|---|---|
| Page title | Georgia / Cambria, serif | 27 px | regular |
| Detail title | Georgia / Cambria, serif | 30 px | regular |
| Featured title | Georgia / Cambria, serif | 25 px | regular |
| Section heading | Georgia / Cambria, serif | 19 px | regular |
| Empty-state title | Georgia / Cambria, serif | 19 px | regular |
| Discover / Settings card title | Georgia / Cambria, serif | 18 px | regular |
| Card title | Georgia / Cambria, serif | 17 px | regular |
| Body / excerpt | Segoe UI / system sans | 12.5–14 px | regular |
| Metadata | Segoe UI | 10–12 px | regular / bold |
| Category label | Segoe UI | 10 px | bold, uppercase |

Serif carries headlines and editorial copy; sans-serif carries controls and metadata. System faces
keep the build dependency-free; bundling OFL fonts remains a future polish item.

---

## 4. Color tokens

Every token exists in both themes. `base.css` may reference tokens only and contains no literal
hex/rgb colors (only the structural keyword `transparent`). Values below match `light.css` and
`dark.css`.

| Token | Light | Dark | Use |
|---|---|---|---|
| `-c-bg` | `#f6f7f9` | `#0e1116` | App background |
| `-c-sidebar` | `#ffffff` | `#12151b` | Sidebar |
| `-c-topbar` | `#ffffff` | `#12151b` | Top bar |
| `-c-surface` | `#ffffff` | `#161a21` | Cards and panels |
| `-c-input` | `#f2f3f5` | `#1b2028` | Search field / text input |
| `-c-border` | `#e4e7ec` | `#262c36` | Dividers and outlines |
| `-c-hover` | `#f0f1f3` | `#1e242d` | Hover fill |
| `-c-chip` | `#ffffff` | `#161a21` | Chip/tile rest state |
| `-c-fg` | `#15181d` | `#e9ecf1` | Primary text |
| `-c-fg-muted` | `#5b6472` | `#a3adbb` | Body text |
| `-c-fg-subtle` | `#6b7280` | `#8b95a5` | Metadata |
| `-c-primary` | `#c8102e` | `#f43f5e` | Brand, primary action |
| `-c-primary-strong` | `#9c0b23` | `#ffc2cb` | Labels, links, active nav |
| `-c-primary-soft` | `#fde8ec` | `#2b1620` | Active nav, icon disc, selected tile fill |
| `-c-on-primary` | `#ffffff` | `#17070b` | Text on primary |
| `-c-focus` | `#1e40af` | `#7aa2f7` | Focus ring |
| `-c-shadow` | `rgba(15, 23, 42, 0.10)` | `rgba(0, 0, 0, 0.55)` | Card lift on hover |
| `-c-media` | `#eef1f5` | `#1c2129` | Image placeholder field |
| `-c-media-ink` | `#9aa5b4` | `#4d5766` | Placeholder glyph |

Body text meets WCAG AA on every surface it is used on; metadata is at least 4.5:1 in both themes.
The placeholder ink is intentionally low-contrast because the category it names is repeated in the
card's accessible metadata.

---

## 5. Components

### 5.1 Shell chrome — `app-shell.fxml` / `AppShellController`

- **Sidebar:** brand mark/title/subtitle, "MENU" label, then five nav destinations — Home, Discover,
  Bookmarks, Categories — and Settings anchored at the bottom above the version label. Each has an
  icon + label; the active button gets `nav-button-active` (soft accent fill, accent text/icon).
- **Top bar:** centered medium-width search field (`Search news, topics or sources`) with a crisp
  18 px magnifier SVG, focus border driven by a JavaFX `:focus-within` pseudo-class on the search
  container, transient status pill, Refresh button, and theme toggle (moon/sun icon that describes
  the action it will perform).
- **Status pill:** transient non-modal feedback for loads, bookmark changes, preference changes,
  external-link results, errors and degraded storage; auto-hides after 3.5 s.
- Search typing from any surface switches to Home. Choosing a Discover card clears the search and
  opens the category/topic feed.

### 5.2 Dashboard — `dashboard.fxml` / `DashboardController`

- **Page head:** title (`Top stories`, category name, topic name or `Search`) with date or
  contextual subtitle on the left, optional loading spinner and result count on the right
  (requests are clamped to the page size, e.g. "18 stories").
- **Category chips:** `ToggleGroup` of `ToggleButton`s — `All`, World, Politics, Business,
  Technology, Science, Health, Sports, Entertainment. One is always selected; clicking the active
  chip re-selects it. Chips say "Filter by …" to assistive technology.
- **Featured story:** newest article in a wide slot above the grid.
- **Latest header + grid:** section heading, source caption (e.g. "GNews, The Guardian" or
  "Sample data"), and a responsive `FlowPane` of article cards (see `ResponsiveGridSupport`).
- **Search mode:** debounced 400 ms provider search, heading "Search / Results for …".
- **Category/topic modes:** explicit category chip or Discover navigation loads that feed; topic
  mode shows "Curated topic · <date>".
- **Empty state:** contextual title/body/action for no search results, empty category/topic,
  empty feed, or retryable load failure.
- **Detail:** replaced feed view inside the same surface; Esc/back returns to the feed.

### 5.3 Article card — `fxml/components/article-card.fxml`

Responsive tile: ~290–370 px wide depending on the viewport (set by `ResponsiveGridSupport`),
with a 386 px minimum height so rows align. Media is 168 px tall and cover-cropped.

```
┌──────────────────────────────┐
│  media 168 px         [🔖]   │  placeholder glyph + category name,
│  [ LIVE ]                    │  or a loaded remote image
├──────────────────────────────┤
│ TECHNOLOGY            2h ago │  category (accent) · relative time
│ Open-source database project │  serif 17 px, max 3 lines
│ reaches version five         │
│ The release adds incremental │  excerpt, up to 150 characters
│ backups and a rewritten …    │
│ Signal Review         Read → │  source · action affordance
└──────────────────────────────┘
```

- The whole card is the link. Hover raises the border and adds a soft shadow; focus draws a focus
  outline. `CardSupport.makeOpenable` activates with click/Enter/Space and ignores activation when
  the event originated on a child control such as the bookmark button.
- Bookmark button overlays the media corner; it reports save/remove through a callback and uses an
  active style + accessible action label when saved. Clicking it does not open the article.
- Images are loaded by `ui/util/ImageSupport` on daemon loader threads (4 s connect / 6 s read
  timeouts, up to 3 attempts, in-flight URL de-duplication, 96-entry LRU cache). The request only
  advertises JPEG/PNG/GIF/BMP so CDNs do not negotiate AVIF/WebP that JavaFX cannot decode. While
  loading, the placeholder stays visible; on success the image is cover-cropped through
  `ImageView.viewport` and fills the rounded media frame. A dead, missing or non-http(s) URL keeps
  the placeholder, so the JavaFX thread never waits on the network and a card never shows a broken
  frame.
- Content-type badge appears only for meaningful types (`Opinion`, `Analysis`, `Video`,
  `Interactive`, `Live`). `Article` and unknown types are not labelled. `Live` uses the accent.
- The excerpt is produced by `NewsContentFactory.excerpt`: markup is stripped and words are never
  cut in half.
- Cards are created by `ArticleCardController.create(...)`; screens never assemble card labels.

### 5.4 Featured story — `fxml/components/featured-article.fxml`

The newest article gets the wide slot above the grid: a 400 px preference (300–440 px range)
media column with cover-cropped image, and a text column with a 26 px serif headline, longer
excerpt (260 characters), stacked source and byline, and a bookmark button. The source/byline sit
in a two-line block beside a non-shrinking "Read story →" link, so long bylines never truncate the
call to action at normal window widths. Same placeholder, badge, image and open behaviour as the
card. Hidden when there are no results.

### 5.5 Article detail — `fxml/components/article-detail.fxml`

- Centered reading column capped at 1080 px inside an `Infinity`-wide top-aligned wrapper; labels
  use `minWidth="0"` and `wrapText="true"` so headlines and metadata wrap instead of clipping or
  pushing the page wider than the window.
- Back link with contextual label ("Back to feed", "Back to bookmarks") focused on open so Esc
  returns immediately.
- Hero media spans the reading column width with a rounded clip and a 16:9 height bound
  (`max(200, min(440, width × 9/16))`), using the same cover-cropped image loader and placeholder
  fallback as cards.
- Category eyebrow, large serif headline, metadata (source, author, date/language as available),
  excerpt and a short note that the app shows a summary and links to the publisher.
- "Open at publisher" action button for non-sample links; sample links are blocked with the
  status message "Sample story: connect an API key to open real articles".
- Bookmark save/remove button with saved style and accessible action label. On large windows the
  page remains centered with balanced margins instead of stretching edge to edge.

### 5.6 Discover — `discover.fxml` / `DiscoverController`

- Page head: "Discover — Browse every section by topic".
- Card grid generated from the canonical catalogue: eight focused sections (World, Politics,
  Business, Technology, Science, Health, Sports, Entertainment) plus the curated **Middle East**
  topic card. Cards stretch responsively across the viewport with title, short editorial
  description and the affordance "Browse section" or "Browse topic".
- Clicking a section calls `showCategory`; clicking Middle East calls
  `showTopic("middle-east", "Middle East")` and loads the Guardian tag feed.
- Accessible text "Browse <name>".

### 5.7 Bookmarks — `bookmarks.fxml` / `BookmarksController`

- Page head "Bookmarks — Saved stories, kept on this device" with count ("N saved stories") and
  loading spinner.
- Saved stories reuse the article card component in a responsive grid, newest saved first.
- Bookmark buttons are shown in the saved state; removing from a card removes the row on refresh.
- Empty state: "No bookmarks yet" with action "Browse stories" returning Home.
- Error state: "Couldn't load bookmarks" with "Try again" action.
- The detail view is reused with "Back to bookmarks" wording.

### 5.8 Categories — `categories.fxml` / `CategoriesController`

- Page head "Categories — Follow sections to shape your Home feed" and a summary label ("Following
  N sections on Home." or "No sections followed — Home shows every section.").
- Responsive toggle tiles generated from `NewsCategoryFactory.all()` (including General) with
  title and description, stretching across the viewport like the Discover cards. Selected tiles
  use `-c-primary-soft`/accent text.
- Toggles write through `UserSettingsManager`; Settings and external preference changes
  re-synchronise tiles and summary.

### 5.9 Settings — `settings.fxml` / `SettingsController`

Stacked cards inside a scrollable content column:

1. **Appearance:** Light / Dark toggle chips (`ToggleGroup`); choosing one updates
   `UserSettingsManager` and immediately re-themes the scene. Clicking the active option keeps a
   theme selected.
2. **Region:** Language and Country `ComboBox`es (15 options each: English, Spanish, French, German,
   Italian, Portuguese, Dutch, Swedish, Polish, Turkish, Russian, Arabic, Hindi, Japanese, Chinese;
   United States, United Kingdom, Canada, Australia, India, Germany, France, Spain, Italy,
   Netherlands, Brazil, Mexico, Japan, Singapore, South Africa). Description explains these are
   sent to providers that support them, such as GNews.
3. **Preferred categories:** the same canonical categories as toggle chips, with a summary
   explaining that when any are selected Home keeps only those sections while search and explicit
   browsing remain unfiltered.
4. **Preferred sources:** text field + "Add source" button, removable source pills with a close
   button, and an empty hint when none are set. Duplicate and blank entries report status feedback.
5. **Reset preferences:** description of what resets and a "Reset preferences" button restoring
   light theme, English (US), all categories and all sources.
6. Page subtitle notes "Changes save automatically." Status messages confirm each change; failed
   persistence reports "Could not save preferences".

### 5.10 Empty state — `fxml/components/empty-state.fxml`

Dashed card with soft icon disc, serif title, one sentence of guidance and one primary action.
Used with contextual copy:

| Situation | Title | Action |
|---|---|---|
| No search matches | "No stories found" | Clear search |
| No articles in a category/topic | "No stories in <name>" | Show all stories |
| Feed returns nothing | "No stories yet" | Refresh |
| Feed failed | "Couldn't load stories" | Try again (when retryable) |
| No bookmarks | "No bookmarks yet" | Browse stories |
| Bookmark load failed | "Couldn't load bookmarks" | Try again |

---

## 6. States

| State | Treatment |
|---|---|
| Card hover | Border moves to `-c-fg-subtle`, soft `-c-shadow` |
| Card focus | 1 px `-c-focus` outline; no glow on cards |
| Card active/open | Whole card opens detail except child bookmark button events |
| Bookmark unsaved → saved | Icon fills accent; button gets active/saved style and "Remove…" accessibility action |
| Chip hover | `-c-hover` fill, text to `-c-fg` |
| Chip selected | Foreground fill, background text |
| Discover card hover/focus/pressed | Border/shadow/focus ring/pressed fill |
| Category tile selected | `-c-primary-soft` fill, accent text and border |
| Source pill | Neutral pill with text and icon-only remove button |
| Search focus | Container border becomes `-c-focus` via the `:focus-within` pseudo-class; the inner text field stays borderless |
| Nav active | Full-width `-c-primary-soft` fill, `-c-primary-strong` text and icon |
| Image loading | Placeholder stays visible while loading; loaded images are cover-cropped; failed images stay placeholder |
| Loading feed/bookmarks | Small spinner beside count; count shows "Loading…" until first data |
| No results | Contextual empty state, count reads "0 stories" / "0 saved stories" |
| Load failure | Error empty state + status pill; retry action if provider error is retryable |
| Refresh | Button disables briefly (2.6 s), status pill explains the outcome |
| Theme switch | Token stylesheet swaps in place; no restart and no layout shift |
| Storage degraded | Status pill "Storage unavailable — changes won't be saved this session" |

The UI is motion-light: there are no entrance animations, skeleton loaders or image fade-ins; the
only timed elements are the search debounce, transient status pill and refresh button guard.

---

## 7. Accessibility

- Every interactive control has an accessible name: nav buttons use their labels; theme/refresh
  buttons describe their action; chips say "Filter by …" / "Prefer …"; category tiles say
  "Follow …"; Discover cards say "Browse …"; bookmark buttons describe save/remove; detail back
  button uses its label; detail open button says "Read the full story at <source>"; source remove
  buttons say "Remove <source> from preferred sources".
- Cards are focusable links (`AccessibleRole.HYPERLINK`) with text "<title>, <source>" and open
  with <kbd>Enter</kbd> or <kbd>Space</kbd>. Focused bookmark buttons consume their own
  activation so keyboard users can save without opening the story.
- Focus is always visible and uses the dedicated focus token with at least 3:1 contrast against
  surrounding surfaces.
- Text meets WCAG AA; metadata stays at 4.5:1 or better in both themes.
- Color is never the only signal: selected chips invert, the live badge carries a word, bookmark
  state has a shape/fill change plus accessible label, selected category tiles use accent text.
- Search receives focus once the stage is showing so keyboard users can type immediately; status
  messages are plain labels and do not steal focus. Content scroll panes are not focus-traversable,
  keeping keyboard tab order on controls and cards.
- Remote images are decorative; the title, source and metadata carry the meaning.

---

## 8. Known gaps and limitations

- System fonts only (Segoe UI/Georgia fallbacks); no bundled OFL font files.
- Responsive grids are verified at 1024 px, 1280 px and maximised (~1550 px logical / 1920×1080
  at 125% scaling); there are no separate CSS breakpoint classes.
- No animations, skeleton screens or image fade-in by design.
- Discover curated topics currently contain one entry (Middle East) and are Guardian-backed; in
  sample-data mode the topic is empty and shows the standard empty state.
- Settings language/country lists are curated 15-option sets rather than exhaustive ISO pickers;
  stored/unknown codes are still displayed safely if present.
- The bookmark and category controls use standard JavaFX buttons/toggles rather than a custom
  design-system component library; consistency is maintained through style classes and tokens.
