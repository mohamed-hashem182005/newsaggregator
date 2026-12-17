# Dashboard — page overrides

> Overrides `design-system/news-aggregator/MASTER.md` for the dashboard and the article components.
> Everything not listed here follows MASTER.

## 1. Media placeholders instead of empty image boxes

**MASTER:** cards carry a `#FFFFFF` image area with an optional photograph.

**Applied:** a dedicated `-c-media` field with a low-contrast outline glyph and the category name in
italic serif. Sample articles intentionally have no images, and live providers sometimes omit them,
so the placeholder is a normal state rather than an error. It uses a neutral surface, not the brand
red, because a red block at card scale reads as a warning.

## 2. Featured story instead of a uniform grid of equal cards

**MASTER:** a single card size repeated in a grid.

**Applied:** the newest article occupies a horizontal feature card with a 380 px media column and a
25 px serif headline; the rest form a uniform tile grid. The hierarchy tells the reader where to
start without adding another accent color. At narrow widths the media column shrinks to 280 px
before the text column gives up space.

## 3. One type family for headlines, one for UI

**MASTER:** sans-serif throughout.

**Applied:** Georgia/Cambria for page, section, card and empty-state titles; Segoe UI for metadata,
controls and body copy. The serif/sans split supplies hierarchy that would otherwise require more
color or weight. Sizes follow the master scale (27 / 25 / 19 / 17 / 12–13.5 px).

## 4. Chips are toggles, not filters with an "off" state

**MASTER:** chips are optional tags.

**Applied:** the dashboard's category chips form a `ToggleGroup` with exactly one selection. "All"
is the zero-filter option; the active chip cannot be switched off. Selection uses the foreground
color, matching the master's neutral-first palette.

## 5. Filters are local and explicit

Category and keyword filters apply to the articles already loaded. When nothing matches, the
dashboard shows a dedicated empty state with a "Clear filters" action rather than an empty grid.
The result count ("0 stories") and the empty state always agree.
