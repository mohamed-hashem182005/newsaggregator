# App shell — page overrides

> Overrides `design-system/news-aggregator/MASTER.md` for the application shell.
> Everything not listed here follows MASTER.

## 1. Neutral surfaces instead of a red-tinted background

**MASTER:** `--color-background: #FEF2F2`, `--color-foreground: #450A0A`, `--color-border: #FECACA`.

**Applied:** neutral paper surfaces with red restricted to brand and primary actions.

| Role | MASTER | Applied (light) | Reason |
|------|--------|-----------------|--------|
| Background | `#FEF2F2` | `#F6F7F9` | A pink field across an entire reading surface lowers text contrast for long-form content and reads as an error state rather than a calm reading surface. Red is kept for brand/action so it stays meaningful. |
| Foreground | `#450A0A` | `#15181D` | Near-black neutral gives 16.4:1 instead of a warm-dark tone. |
| Border | `#FECACA` | `#E4E7EC` | Neutral dividers let the red accents carry all of the urgency signal. |
| Primary | `#DC2626` | `#C8102E` | Slightly deeper editorial red; passes 4.5:1 with white text. |

Accent/CTA blue `#1E40AF` is retained, but used **only** as the focus ring color so keyboard
focus is unmistakable against both themes.

## 2. Typography fallback

MASTER specifies Newsreader (headings) + Roboto (body) from Google Fonts. JavaFX cannot import
web fonts, so Phase 1 uses installed system faces: **Georgia** for headings and **Segoe UI**
for UI/body. Bundling the OFL-licensed Newsreader/Roboto files into `resources/fonts` is a
Phase 4 task; the type scale and weights already match MASTER.

## 3. Additional tokens MASTER does not define

Phase 1 needs explicit tokens for interaction states and dark mode parity:

`-c-sidebar`, `-c-topbar`, `-c-surface`, `-c-input`, `-c-hover`, `-c-chip`,
`-c-fg-muted`, `-c-fg-subtle`, `-c-primary-strong`, `-c-primary-soft`, `-c-on-primary`,
`-c-focus`.

Dark mode is a full second token set (`css/dark.css`), not an inverted light theme: surfaces are
deep charcoal (`#0E1116`–`#161A21`) rather than black so cards and dividers stay distinguishable,
and the brand red is lightened to `#F43F5E` with near-black label text to keep primary buttons at
≥4.5:1.

## 4. Verified in both themes

- Body/muted/subtle text ≥4.5:1 on every surface it appears on.
- Visible focus treatment: `:focus-visible` ring on buttons, chips and nav items;
  `:focus-within` border on the search container.
- No emoji as iconography — all glyphs are 24×24 SVG paths, stroked via CSS tokens.
- No layout shift on hover or press; only color/elevation changes.
