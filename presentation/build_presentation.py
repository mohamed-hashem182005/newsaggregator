"""Builds the News Aggregator presentation deck.

Run from the repository root:
    python presentation/build_presentation.py

Requires: python-pptx, Pillow. Screenshots are read from docs/screenshots/ so the deck
always matches the current UI documentation.
"""

from pathlib import Path

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_CONNECTOR, MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt

ROOT = Path(__file__).resolve().parent.parent
SHOTS = ROOT / "docs" / "screenshots"
OUT = Path(__file__).resolve().parent / "NewsAggregator-Presentation.pptx"

# Design tokens mirrored from the application's dark theme.
BG = RGBColor(0x0E, 0x11, 0x16)
SURFACE = RGBColor(0x16, 0x1A, 0x21)
SURFACE_ALT = RGBColor(0x1B, 0x20, 0x28)
BORDER = RGBColor(0x2A, 0x31, 0x3D)
FG = RGBColor(0xE9, 0xEC, 0xF1)
MUTED = RGBColor(0xA3, 0xAD, 0xBB)
SUBTLE = RGBColor(0x8B, 0x95, 0xA5)
PRIMARY = RGBColor(0xF4, 0x3F, 0x5E)
PRIMARY_STRONG = RGBColor(0xFF, 0xC2, 0xCB)
PRIMARY_SOFT = RGBColor(0x2B, 0x16, 0x20)
FOCUS = RGBColor(0x7A, 0xA2, 0xF7)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)

SERIF = "Georgia"
SANS = "Segoe UI"

SLIDE_W = 13.333
SLIDE_H = 7.5


def rgb_hex(color: RGBColor) -> str:
    return f"{color[0]:02X}{color[1]:02X}{color[2]:02X}"


prs = Presentation()
prs.slide_width = Inches(SLIDE_W)
prs.slide_height = Inches(SLIDE_H)
BLANK = prs.slide_layouts[6]


def set_bg(slide, color=BG):
    bg = slide.background
    fill = bg.fill
    fill.solid()
    fill.fore_color.rgb = color


def add_rect(slide, x, y, w, h, fill=SURFACE, line=BORDER, radius=0.08, line_width=1.0):
    shape = slide.shapes.add_shape(MSO_SHAPE.ROUNDED_RECTANGLE, Inches(x), Inches(y), Inches(w), Inches(h))
    if radius:
        try:
            shape.adjustments[0] = radius
        except Exception:
            pass
    if fill is None:
        shape.fill.background()
    else:
        shape.fill.solid()
        shape.fill.fore_color.rgb = fill
    if line is None:
        shape.line.fill.background()
    else:
        shape.line.color.rgb = line
        shape.line.width = Pt(line_width)
    shape.shadow.inherit = False
    if shape.has_text_frame:
        shape.text_frame.text = ""
    return shape


def add_text(slide, x, y, w, h, text, size=16, color=FG, bold=False, font=SANS,
             align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP, italic=False, spacing=1.05,
             space_after=0, margins=(0.0, 0.0, 0.0, 0.0)):
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.word_wrap = True
    tf.vertical_anchor = anchor
    tf.margin_left = Inches(margins[0])
    tf.margin_top = Inches(margins[1])
    tf.margin_right = Inches(margins[2])
    tf.margin_bottom = Inches(margins[3])
    lines = text.split("\n") if isinstance(text, str) else list(text)
    for i, line in enumerate(lines):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        p.alignment = align
        p.line_spacing = spacing
        p.space_after = Pt(space_after)
        run = p.add_run()
        run.text = line
        run.font.name = font
        run.font.size = Pt(size)
        run.font.bold = bold
        run.font.italic = italic
        run.font.color.rgb = color
    return box


def add_bullets(slide, x, y, w, h, items, size=16, color=MUTED, bullet_color=PRIMARY,
                spacing=1.15, space_after=9, font=SANS):
    box = slide.shapes.add_textbox(Inches(x), Inches(y), Inches(w), Inches(h))
    tf = box.text_frame
    tf.word_wrap = True
    tf.margin_left = 0
    tf.margin_right = 0
    tf.margin_top = 0
    tf.margin_bottom = 0
    for i, item in enumerate(items):
        if isinstance(item, tuple):
            lead, rest = item
        else:
            lead, rest = None, item
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        p.line_spacing = spacing
        p.space_after = Pt(space_after)
        b = p.add_run()
        b.text = "•  "
        b.font.name = font
        b.font.size = Pt(size)
        b.font.bold = True
        b.font.color.rgb = bullet_color
        if lead:
            r = p.add_run()
            r.text = lead
            r.font.name = font
            r.font.size = Pt(size)
            r.font.bold = True
            r.font.color.rgb = FG
        r2 = p.add_run()
        r2.text = rest
        r2.font.name = font
        r2.font.size = Pt(size)
        r2.font.color.rgb = color
    return box


def add_header(slide, number, kicker, title, subtitle=None):
    add_text(slide, 0.65, 0.42, 6.0, 0.3, f"{number:02d}  ·  {kicker.upper()}", size=10.5,
             color=PRIMARY, bold=True)
    add_text(slide, 0.65, 0.72, 12.0, 0.75, title, size=33, color=FG, font=SERIF, spacing=0.98)
    if subtitle:
        add_text(slide, 0.65, 1.42, 12.0, 0.45, subtitle, size=14, color=MUTED)


def add_footer(slide, number):
    add_text(slide, 0.65, 7.12, 7.0, 0.25, "News Aggregator  ·  Java 21 + JavaFX 21 desktop project",
             size=9, color=SUBTLE)
    add_text(slide, 11.9, 7.12, 0.8, 0.25, f"{number:02d}", size=9, color=SUBTLE, align=PP_ALIGN.RIGHT)


def add_notes(slide, text):
    slide.notes_slide.notes_text_frame.text = text


def add_screenshot(slide, filename, x, y, w, h, crop_top_px=28, border=True, frame_fill=SURFACE):
    """Fits a screenshot inside the box, cropping the Windows title bar."""
    path = SHOTS / filename
    with Image.open(path) as img:
        iw, ih = img.size
    crop_frac = crop_top_px / ih if ih > 0 else 0
    visible_h = ih - crop_top_px
    aspect = iw / visible_h
    box_aspect = w / h
    if aspect > box_aspect:
        pw = w
        ph = w / aspect
    else:
        ph = h
        pw = h * aspect
    px = x + (w - pw) / 2
    py = y + (h - ph) / 2
    if frame_fill is not None:
        pad = 0.08
        add_rect(slide, px - pad, py - pad, pw + 2 * pad, ph + 2 * pad,
                 fill=frame_fill, line=BORDER, radius=0.04, line_width=0.75)
    pic = slide.shapes.add_picture(str(path), Inches(px), Inches(py), Inches(pw), Inches(ph))
    pic.crop_top = crop_frac
    if border:
        pic.line.color.rgb = BORDER
        pic.line.width = Pt(0.75)
    return pic


def new_slide():
    slide = prs.slides.add_slide(BLANK)
    set_bg(slide)
    return slide


# ---------------------------------------------------------------------------
# Slide 1 — Title
# ---------------------------------------------------------------------------
s = new_slide()
add_rect(s, 0.0, 0.0, 0.18, SLIDE_H, fill=PRIMARY, line=None, radius=0)
add_text(s, 0.8, 0.95, 6.0, 0.3, "JAVA 21  ·  JAVAFX 21  ·  SQLITE", size=11, color=PRIMARY, bold=True)
add_text(s, 0.8, 1.4, 6.3, 1.5, "News\nAggregator", size=56, color=FG, font=SERIF, spacing=0.92)
add_text(s, 0.8, 3.15, 5.7, 1.1,
         "A desktop news reader with live feeds, a calm reading view and\nlocal-first personalization.",
         size=18, color=MUTED, spacing=1.15)
chips = [("JavaFX + FXML", 0.8, 4.55), ("GNews + Guardian", 2.75, 4.55),
         ("SQLite", 4.75, 4.55), ("Sample mode", 0.8, 5.08), ("Light / Dark", 2.1, 5.08)]
for label, cx, cy in chips:
    w = 0.28 + 0.095 * len(label)
    add_rect(s, cx, cy, w, 0.38, fill=SURFACE_ALT, line=BORDER, radius=0.35)
    add_text(s, cx, cy + 0.085, w, 0.24, label, size=10.5, color=MUTED, align=PP_ALIGN.CENTER)
add_text(s, 0.8, 6.25, 5.5, 0.3, "Project presentation  ·  2026", size=11, color=SUBTLE)
add_rect(s, 6.95, 1.12, 5.8, 4.95, fill=SURFACE, line=BORDER, radius=0.06)
add_screenshot(s, "home-dark-full.png", 7.12, 1.62, 5.46, 3.35, frame_fill=None)
add_text(s, 7.15, 5.25, 5.4, 0.55,
         "Live GNews + Guardian feed, responsive 4-column grid, light and dark tokenized themes.",
         size=11.5, color=MUTED, spacing=1.1)
add_footer(s, 1)
add_notes(s, "Welcome. This is News Aggregator, a pure Java 21 / JavaFX 21 desktop application. "
             "I will cover the problem it solves, the feature set, how the code is organized around "
             "the required design patterns, how live news and images flow into the UI, how preferences "
             "and bookmarks persist in SQLite, and how we tested and documented the project. "
             "The app works with no API keys in sample-data mode, and uses live GNews and Guardian feeds when keys are configured.")


# ---------------------------------------------------------------------------
# Slide 2 — Agenda
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 2, "Agenda", "What we will cover",
           "From product goals to architecture, UI polish, testing and a live walkthrough.")
items = [
    ("01", "Why this app", "The problem, the goals and the product constraints."),
    ("02", "Features & stack", "What the user can do and the pure-Java technology choices."),
    ("03", "Architecture & patterns", "Layers, every design pattern used, data flow and injection."),
    ("04", "UI/UX & images", "Design tokens, responsive grids, the reader view and image pipeline."),
    ("05", "Persistence, reliability & ethics", "SQLite schema, error handling, security and attribution."),
    ("06", "Testing & demo", "Test results, how to run it, lessons learned and next steps."),
]
for i, (num, title, desc) in enumerate(items):
    col = i % 2
    row = i // 2
    x = 0.65 + col * 6.15
    y = 1.85 + row * 1.62
    add_rect(s, x, y, 5.85, 1.38, fill=SURFACE, line=BORDER, radius=0.08)
    add_text(s, x + 0.24, y + 0.2, 0.75, 0.55, num, size=24, color=PRIMARY, font=SERIF)
    add_text(s, x + 1.05, y + 0.22, 4.5, 0.35, title, size=16, color=FG, bold=True)
    add_text(s, x + 1.05, y + 0.62, 4.55, 0.6, desc, size=11.5, color=MUTED, spacing=1.1)
add_footer(s, 2)
add_notes(s, "Here is the route for the presentation. I will start with the product motivation and "
             "the feature tour, then explain the architecture and how the required patterns are used. "
             "The middle section focuses on the UI and the article reader, including the responsive grid "
             "and the asynchronous image loader. I will finish with persistence, reliability, testing "
             "results and a quick demo.")


# ---------------------------------------------------------------------------
# Slide 3 — Problem & goals
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 3, "Motivation", "News is noisy. Reading should be calm.",
           "A focused desktop client that aggregates publishers without reproducing their full content.")
add_rect(s, 0.65, 1.9, 5.85, 4.55, fill=SURFACE, line=BORDER, radius=0.07)
add_rect(s, 0.95, 2.15, 0.42, 0.05, fill=PRIMARY, line=None, radius=0)
add_text(s, 0.95, 2.32, 5.1, 0.4, "The problem", size=20, color=FG, font=SERIF)
add_bullets(s, 0.95, 2.92, 5.2, 3.2, [
    ("Fragmented sources. ", "Readers hop between publisher sites, tabs and apps."),
    ("Cluttered pages. ", "Ads, pop-ups and trackers compete with the story itself."),
    ("No personal view. ", "Hard to keep saved stories, preferred sections and themes in one place."),
    ("Fragile integrations. ", "News APIs fail, rate-limit and return images in many formats."),
], size=14.5, space_after=13)
add_rect(s, 6.85, 1.9, 5.83, 4.55, fill=SURFACE, line=BORDER, radius=0.07)
add_rect(s, 7.15, 2.15, 0.42, 0.05, fill=PRIMARY, line=None, radius=0)
add_text(s, 7.15, 2.32, 5.1, 0.4, "Our goals", size=20, color=FG, font=SERIF)
add_bullets(s, 7.15, 2.92, 5.15, 3.2, [
    ("One reading surface. ", "Home, Discover, Bookmarks, Categories and Settings in one shell."),
    ("Live when configured, useful offline. ", "GNews + Guardian live feed, or 18 bundled sample stories with zero keys."),
    ("Local-first personalization. ", "Theme, region, preferred categories/sources and bookmarks persisted in SQLite."),
    ("Honest attribution. ", "Summaries and metadata only; every story links to the original publisher."),
], size=14, space_after=10)
add_footer(s, 3)
add_notes(s, "The motivation is simple: news reading is fragmented and noisy. Our goal was not to copy "
             "full articles, but to build a clean aggregator that shows publisher metadata and summaries "
             "and sends the reader to the original source. It had to work immediately without API keys "
             "in sample mode, while supporting live feeds when keys are present, and it had to keep user "
             "preferences and bookmarks locally and reliably.")


# ---------------------------------------------------------------------------
# Slide 4 — Features
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 4, "Product", "Everything the user can do",
           "Five surfaces hosted in a single application shell, backed by one NewsService.")
features = [
    ("Home & Search", "Lead story, responsive card grid, category chips, debounced live search and manual refresh."),
    ("Discover & Topics", "Eight section cards plus the curated Middle East topic mapped to Guardian's world/middleeast tag."),
    ("Article Reader", "In-app detail with cover-cropped hero, byline, date, excerpt, attribution and publisher link."),
    ("Bookmarks", "Save from card, featured card or detail. Stored with metadata and excerpt so they survive offline."),
    ("Categories", "Follow sections to shape Home; explicit category and topic browsing stays unfiltered."),
    ("Settings & Themes", "Light/dark themes, language/country, preferred categories and sources, reset preferences."),
]
for i, (title, desc) in enumerate(features):
    col = i % 3
    row = i // 3
    x = 0.65 + col * 4.08
    y = 1.95 + row * 2.32
    add_rect(s, x, y, 3.82, 2.05, fill=SURFACE, line=BORDER, radius=0.08)
    add_rect(s, x + 0.25, y + 0.27, 0.34, 0.34, fill=PRIMARY_SOFT, line=None, radius=0.3)
    add_text(s, x + 0.25, y + 0.325, 0.34, 0.25, str(i + 1), size=11, color=PRIMARY_STRONG,
             bold=True, align=PP_ALIGN.CENTER)
    add_text(s, x + 0.72, y + 0.25, 2.9, 0.35, title, size=15.5, color=FG, bold=True)
    add_text(s, x + 0.25, y + 0.83, 3.32, 1.05, desc, size=11.5, color=MUTED, spacing=1.15)
add_footer(s, 4)
add_notes(s, "These are the six main capabilities. Home is the landing surface with the lead story, "
             "category chips, search and the responsive card grid. Discover adds section shortcuts and "
             "the Middle East curated topic. The article reader keeps everything inside the app until "
             "the user chooses to open the publisher. Bookmarks and Categories feed into SQLite-backed "
             "preferences, and Settings exposes theme, region and feed personalization.")


# ---------------------------------------------------------------------------
# Slide 5 — Stack
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 5, "Technology", "Pure Java desktop stack — no web UI, no shortcuts",
           "Every layer is a deliberate, testable Java component.")
stack = [
    ("Language", "Java 21 (Temurin 21.0.13)"),
    ("UI toolkit", "JavaFX 21 · FXML · tokenized CSS"),
    ("Build", "Maven 3.10 · javafx-maven-plugin"),
    ("HTTP", "java.net.http.HttpClient · Jackson"),
    ("Storage", "SQLite JDBC · WAL · schema v1"),
    ("Testing & logging", "JUnit 5 · SLF4J + Logback"),
]
add_rect(s, 0.65, 1.95, 6.05, 4.35, fill=SURFACE, line=BORDER, radius=0.07)
for i, (label, value) in enumerate(stack):
    yy = 2.2 + i * 0.66
    if i > 0:
        add_rect(s, 0.95, yy - 0.1, 5.45, 0.012, fill=BORDER, line=None, radius=0)
    add_text(s, 0.95, yy + 0.06, 1.75, 0.3, label, size=11, color=SUBTLE, bold=True)
    add_text(s, 2.75, yy + 0.04, 3.75, 0.32, value, size=13, color=FG)
add_rect(s, 7.05, 1.95, 5.63, 4.35, fill=SURFACE, line=BORDER, radius=0.07)
add_text(s, 7.35, 2.18, 4.9, 0.35, "Constraints we respected", size=17, color=FG, font=SERIF)
add_bullets(s, 7.35, 2.75, 5.0, 3.3, [
    "No Spring Boot, React, Angular or embedded browser.",
    "No SQL inside JavaFX controllers: repositories own persistence.",
    "Network and database work never block the JavaFX Application Thread.",
    "API keys stay in environment variables or a git-ignored local file, never in SQLite or logs.",
    "Sample mode works out of the box with zero credentials.",
], size=13, space_after=11)
add_footer(s, 5)
add_notes(s, "The brief required a pure Java desktop application. We used Java 21 and JavaFX 21 with FXML and CSS, "
             "Maven, the standard HttpClient and Jackson for JSON, SQLite for local data and JUnit 5 for tests. "
             "The constraints on the right mattered as much as the libraries: controllers never contain SQL, "
             "the UI thread never performs blocking I/O, and credentials are kept out of the repository, logs and database.")


# ---------------------------------------------------------------------------
# Slide 6 — Architecture diagram
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 6, "Architecture", "Layered architecture, one composition root",
           "Main wires concrete dependencies; controllers only talk to services and factories.")
# Layer boxes
add_rect(s, 0.65, 1.9, 12.03, 0.95, fill=SURFACE, line=BORDER, radius=0.07)
add_text(s, 0.92, 2.05, 2.4, 0.3, "PRESENTATION", size=11, color=PRIMARY, bold=True)
add_text(s, 0.92, 2.37, 11.5, 0.3,
         "app-shell.fxml · dashboard / discover / bookmarks / categories / settings · controllers · CardSupport · ResponsiveGridSupport",
         size=12.5, color=FG)
add_rect(s, 0.65, 3.02, 12.03, 0.8, fill=SURFACE, line=BORDER, radius=0.07)
add_text(s, 0.92, 3.14, 2.4, 0.3, "SERVICES", size=11, color=PRIMARY, bold=True)
add_text(s, 0.92, 3.45, 11.5, 0.3,
         "NewsService · BookmarkService · PreferencesService · ThemeService",
         size=12.5, color=FG)
# Middle row: singletons + factories
add_rect(s, 0.65, 4.0, 5.9, 0.95, fill=SURFACE, line=BORDER, radius=0.07)
add_text(s, 0.92, 4.12, 2.6, 0.3, "SINGLETONS", size=11, color=PRIMARY, bold=True)
add_text(s, 0.92, 4.43, 5.35, 0.45,
         "NewsDataFetcher — cache, merge, dedupe\nUserSettingsManager — single preference write path",
         size=11.5, color=FG, spacing=1.12)
add_rect(s, 6.78, 4.0, 5.9, 0.95, fill=SURFACE, line=BORDER, radius=0.07)
add_text(s, 7.05, 4.12, 2.6, 0.3, "FACTORIES", size=11, color=PRIMARY, bold=True)
add_text(s, 7.05, 4.43, 5.4, 0.45,
         "NewsCategoryFactory · NewsContentFactory · NewsProviderFactory\nstatic factory methods on final classes",
         size=11.5, color=FG, spacing=1.12)
# Bottom row: API + persistence
add_rect(s, 0.65, 5.13, 5.9, 1.15, fill=SURFACE, line=BORDER, radius=0.07)
add_text(s, 0.92, 5.25, 4.8, 0.3, "API & PROVIDERS", size=11, color=PRIMARY, bold=True)
add_text(s, 0.92, 5.56, 5.35, 0.6,
         "NewsApiClient (HttpClient, retries, throttling) · GNewsProvider\nGuardianNewsProvider · MockNewsProvider · NewsMapper adapters",
         size=11, color=FG, spacing=1.12)
add_rect(s, 6.78, 5.13, 5.9, 1.15, fill=SURFACE, line=BORDER, radius=0.07)
add_text(s, 7.05, 5.25, 4.8, 0.3, "PERSISTENCE", size=11, color=PRIMARY, bold=True)
add_text(s, 7.05, 5.56, 5.4, 0.6,
         "SqliteDatabase (prepared statements, transactions, migrations)\nUserPreferencesRepository · BookmarkRepository · SQLite schema v1",
         size=11, color=FG, spacing=1.12)
# connectors
for yy in (2.85, 3.82, 4.98):
    add_rect(s, 6.6, yy, 0.12, 0.16, fill=PRIMARY, line=None, radius=0.5)
add_text(s, 0.65, 6.52, 12.0, 0.32,
         "Composition root: Main opens SQLite (with in-memory fallback), restores preferences, attaches ThemeService, builds NewsService and injects everything into the shell controller.",
         size=11, color=MUTED, italic=True)
add_footer(s, 6)
add_notes(s, "This is the whole system shape. The presentation layer is FXML, CSS and controllers. Controllers call services; "
             "services coordinate the two required Singletons and the factories. On the left, providers and the HTTP client "
             "handle live news; on the right, repositories and SqliteDatabase handle local state. Main is the composition root: "
             "it constructs the object graph explicitly and injects collaborators, which keeps controllers free of service-locator lookups and keeps tests easy.")


# ---------------------------------------------------------------------------
# Slide 7 — Patterns
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 7, "Design patterns", "Required patterns, applied where they fit",
           "Singleton and Factory are used as specified; everything else is constructor-injected. Full catalogue on slides 8–9.")
patterns = [
    ("Singleton", "One shared instance", [
        "NewsDataFetcher: single fetch, merge, dedupe and 10-minute cache gate.",
        "UserSettingsManager: single write path for preferences and theme.",
        "Listeners keep UI surfaces in sync without shared mutable controllers.",
    ]),
    ("Factory", "Creation without wiring leaks", [
        "NewsCategoryFactory: provider aliases and slug normalisation.",
        "NewsContentFactory: safe excerpts, reading time and attribution.",
        "NewsProviderFactory: live GNews + Guardian or mock fallback, never mixed.",
    ]),
    ("Injection", "Testable collaborators", [
        "Services, repositories and controllers receive dependencies from Main.",
        "JavaFX controllers stay thin; no SQL and no HTTP in the UI layer.",
        "Tests inject fake transports, repositories and fixed clocks.",
    ]),
]
for i, (title, sub, bullets) in enumerate(patterns):
    x = 0.65 + i * 4.08
    add_rect(s, x, 1.92, 3.82, 4.45, fill=SURFACE, line=BORDER, radius=0.08)
    add_rect(s, x + 0.28, 2.2, 0.42, 0.05, fill=PRIMARY, line=None, radius=0)
    add_text(s, x + 0.28, 2.38, 3.3, 0.4, title, size=21, color=FG, font=SERIF)
    add_text(s, x + 0.28, 2.88, 3.25, 0.3, sub.upper(), size=10, color=PRIMARY, bold=True)
    add_bullets(s, x + 0.28, 3.35, 3.28, 2.75, bullets, size=12.5, space_after=12)
add_footer(s, 7)
add_notes(s, "The PRD asked specifically for Singleton and Factory patterns. NewsDataFetcher is the singleton that owns "
             "fetching, merging and caching across providers, and UserSettingsManager is the singleton that owns preference "
             "writes and notifies listeners. The three factories centralize category normalization, content excerpt creation "
             "and provider selection so live and sample providers are never mixed. Everything else is constructor-injected, "
             "which is why the test suite can swap in fake transports, repositories and clocks without a framework. "
             "This slide shows the required core; the next two slides catalogue every other design pattern used in the project.")


# ---------------------------------------------------------------------------
# Slide 8 — Complete pattern catalogue (1/2)
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 8, "Design patterns · 1 / 2", "Pattern catalogue — core application patterns",
           "Creational, structural and integration patterns, with the classes that implement them.")
creational_structural = [
    ("CREATIONAL", "Singleton", "NewsDataFetcher.getInstance()\nUserSettingsManager.getInstance()",
     "One shared fetch/cache/merge point and one preference write path."),
    ("CREATIONAL", "Factory (static)", "NewsProviderFactory\nNewsCategoryFactory\nNewsContentFactory",
     "Centralizes provider choice, category mapping and safe content creation."),
    ("CREATIONAL", "Builder", "ApiRequest.Builder\nNewsApiClient.Builder\nNewsArticle.Builder",
     "Step-by-step construction of immutable requests, clients and articles."),
    ("STRUCTURAL", "Repository", "BookmarkRepository\nUserPreferencesRepository\nSqlite*Repository",
     "Persistence behind interfaces; services never see SQL or JDBC."),
    ("STRUCTURAL", "Adapter / Mapper", "NewsMapper\nGNewsNewsMapper\nGuardianNewsMapper",
     "Adapts each provider's JSON payload to the domain NewsArticle model."),
    ("BEHAVIORAL", "Strategy", "NewsProvider\nGNews · Guardian · Mock providers\nTransport / Sleeper",
     "Interchangeable news sources and injectable HTTP and sleep behavior."),
    ("STRUCTURAL", "Facade / Services", "NewsService · BookmarkService\nPreferencesService · ThemeService",
     "A small application API hiding fetchers, repositories, settings and CSS."),
    ("ARCHITECTURAL", "Dependency Injection", "Main (composition root)\nconstructor injection in services\nand controllers",
     "Explicit object graph; tests inject fake transports, repositories and clocks."),
]
for i, (kind, title, where, desc) in enumerate(creational_structural):
    col = i % 4
    row = i // 4
    x = 0.65 + col * 3.06
    y = 1.82 + row * 2.48
    w = 2.87
    h = 2.30
    add_rect(s, x, y, w, h, fill=SURFACE, line=BORDER, radius=0.08)
    add_text(s, x + 0.2, y + 0.16, w - 0.4, 0.2, kind, size=8, color=PRIMARY, bold=True)
    add_text(s, x + 0.2, y + 0.37, w - 0.4, 0.32, title, size=14.5, color=FG, font=SERIF)
    add_text(s, x + 0.2, y + 0.76, w - 0.4, 0.62, where, size=8.8, color=PRIMARY_STRONG,
             font="Consolas", spacing=1.12)
    add_text(s, x + 0.2, y + 1.47, w - 0.4, 0.7, desc, size=9.5, color=MUTED, spacing=1.12)
add_footer(s, 8)
add_notes(s, "The previous slide highlighted the required Singleton and Factory patterns. This slide is the start of the "
             "complete catalogue of patterns actually implemented in the codebase. Singleton: NewsDataFetcher and "
             "UserSettingsManager. Static factories: NewsProviderFactory, NewsCategoryFactory and NewsContentFactory. "
             "Builder: ApiRequest.Builder, NewsApiClient.Builder and NewsArticle.Builder build immutable objects step by step. "
             "Repository: BookmarkRepository and UserPreferencesRepository hide SQL behind interfaces, implemented by the "
             "Sqlite repositories. Adapter/Mapper: NewsMapper implementations translate each provider's JSON into NewsArticle. "
             "Strategy: NewsProvider has interchangeable GNews, Guardian and Mock implementations, and NewsApiClient accepts "
             "Transport and Sleeper strategies for testing. Facade/Service Layer: NewsService, BookmarkService, "
             "PreferencesService and ThemeService give controllers a simple API. Dependency Injection: Main is the "
             "composition root and everything else receives collaborators through constructors.")


# ---------------------------------------------------------------------------
# Slide 9 — Complete pattern catalogue (2/2)
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 9, "Design patterns · 2 / 2", "Pattern catalogue — behavioral & architectural",
           "How state, the JavaFX UI and I/O stay in sync, thread-safe and resilient.")
behavioral_architectural = [
    ("BEHAVIORAL", "Observer", "UserSettingsManager.addListener()\nBookmarkService.addListener()\nPreferencesService.enableAutoSave()",
     "One change notifies every subscriber; JavaFX property and binding listeners keep the shell, cards and detail controls synchronized."),
    ("ARCHITECTURAL", "MVC + Data Binding", "app-shell.fxml + *Controller\nmodel records: NewsArticle, UserPreferences, Bookmark",
     "FXML is the view, controllers mediate user events, services hold behavior; observable properties drive theme, focus and label state."),
    ("BEHAVIORAL", "Immutable Value Object / DTO", "NewsArticle · NewsQuery\nBookmark · ApiResponse",
     "Java records with compact-constructor validation; immutable snapshots are safe to pass from background workers to the FX thread."),
    ("ARCHITECTURAL", "Cache-aside + Fallback", "NewsDataFetcher (10-min cache, invalidate)\nImageSupport (LRU cache, in-flight de-dup)",
     "Protects API quotas and speeds repeat views; Refresh bypasses the cache; failed images and providers fall back gracefully."),
]
for i, (kind, title, where, desc) in enumerate(behavioral_architectural):
    col = i % 2
    row = i // 2
    x = 0.65 + col * 6.15
    y = 1.86 + row * 2.42
    w = 5.85
    h = 2.22
    add_rect(s, x, y, w, h, fill=SURFACE, line=BORDER, radius=0.08)
    add_text(s, x + 0.28, y + 0.17, w - 0.56, 0.2, kind, size=8.5, color=PRIMARY, bold=True)
    add_text(s, x + 0.28, y + 0.39, w - 0.56, 0.35, title, size=18, color=FG, font=SERIF)
    add_text(s, x + 0.28, y + 0.82, w - 0.56, 0.62, where, size=9.6, color=PRIMARY_STRONG,
             font="Consolas", spacing=1.12)
    add_text(s, x + 0.28, y + 1.5, w - 0.56, 0.62, desc, size=10.5, color=MUTED, spacing=1.12)
add_footer(s, 9)
add_notes(s, "The second half of the catalogue covers behavioral and architectural patterns. Observer: UserSettingsManager and "
             "BookmarkService maintain listener lists, PreferencesService subscribes to the settings manager to auto-save, and "
             "JavaFX property listeners drive the focus-within border and theme state. MVC with data binding: FXML is the view, "
             "controllers handle events, services hold behavior, and immutable records form the model. Immutable Value Object: "
             "NewsArticle, NewsQuery, Bookmark and ApiResponse are records with validation in compact constructors, which makes "
             "them safe across the background and FX threads. Cache-aside with fallback: NewsDataFetcher caches responses for "
             "ten minutes and exposes invalidate() for Refresh, while ImageSupport keeps an LRU cache with in-flight request "
             "de-duplication and falls back to the designed placeholder when an image fails.")


# ---------------------------------------------------------------------------
# Slide 10 Data flow & threading
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 10, "Data flow", "From a click to a rendered card",
           "Background work, request cancellation and graceful failure keep the UI responsive.")
steps = [
    ("1", "User action", "Category chip, search typing,\nDiscover topic or Refresh"),
    ("2", "Controller", "Debounce 400 ms, request IDs,\nJavaFX Task on worker"),
    ("3", "NewsService", "Builds NewsQuery from\nlanguage, country, filters"),
    ("4", "NewsDataFetcher", "10-min cache, merge,\ndedupe, newest-first sort"),
    ("5", "Providers", "GNews + Guardian via\nHttpClient, or Mock"),
    ("6", "Mappers → UI", "Normalised NewsArticle;\nFX thread updates cards"),
]
bw = 1.82
gap = 0.25
x0 = 0.65
for i, (num, title, desc) in enumerate(steps):
    x = x0 + i * (bw + gap)
    add_rect(s, x, 1.95, bw, 1.85, fill=SURFACE, line=BORDER, radius=0.09)
    add_text(s, x + 0.16, 2.1, 0.35, 0.28, num, size=15, color=PRIMARY, font=SERIF, bold=True)
    add_text(s, x + 0.16, 2.46, bw - 0.3, 0.3, title, size=12.5, color=FG, bold=True)
    add_text(s, x + 0.16, 2.86, bw - 0.3, 0.75, desc, size=10, color=MUTED, spacing=1.12)
    if i < len(steps) - 1:
        add_text(s, x + bw - 0.02, 2.72, 0.24, 0.3, "›", size=18, color=PRIMARY, bold=True)
add_rect(s, 0.65, 4.22, 5.85, 1.95, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 0.95, 4.44, 5.2, 0.35, "Threading rules", size=17, color=FG, font=SERIF)
add_bullets(s, 0.95, 4.95, 5.2, 1.1, [
    "Feeds, bookmarks, preferences and images load off the FX thread.",
    "Stale search responses are discarded by request id; Refresh bypasses cache.",
    "ImageSupport uses daemon HTTP threads with timeouts, retries and a cache.",
], size=11.5, space_after=5)
add_rect(s, 6.82, 4.22, 5.86, 1.95, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 7.12, 4.44, 5.2, 0.35, "Failure handling", size=17, color=FG, font=SERIF)
add_bullets(s, 7.12, 4.95, 5.2, 1.1, [
    "Partial provider failure returns the stories that succeeded.",
    "Total failure shows an actionable empty state and status pill.",
    "Database timeout/invalid file falls back to in-memory storage with a warning.",
], size=11.5, space_after=5)
add_footer(s, 10)
add_notes(s, "This is the main live-feed path. A user action starts in a controller, which debounces search, tracks a request "
             "identifier so stale results cannot overwrite newer ones, and runs the work in a background task. NewsService builds a "
             "provider-neutral query from preferences. NewsDataFetcher is the singleton cache and merge point: it asks GNews and Guardian, "
             "normalizes via mappers, de-duplicates and sorts. Results return to the JavaFX thread to rebuild cards. The bottom cards "
             "summarize the two cross-cutting rules: never block the UI thread, and degrade gracefully when a provider or the database fails.")


# ---------------------------------------------------------------------------
# Slide 11 Persistence
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 11, "Persistence", "SQLite keeps preferences and bookmarks local",
           "Schema version 1 in ~/.newsaggregator/news-aggregator.db with a safe in-memory fallback.")
tables = [
    ("user_preferences", "id (fixed row 1) · theme · language · country"),
    ("preferred_categories", "category slugs, foreign key → user_preferences, cascade delete"),
    ("preferred_sources", "publisher names, foreign key → user_preferences, cascade delete"),
    ("bookmarks", "article key, title, source, category, excerpt, image URL, publisher URL, saved time"),
]
for i, (name, desc) in enumerate(tables):
    yy = 1.95 + i * 1.08
    add_rect(s, 0.65, yy, 6.15, 0.92, fill=SURFACE, line=BORDER, radius=0.08)
    add_text(s, 0.92, yy + 0.16, 5.5, 0.28, name, size=12.5, color=PRIMARY_STRONG, bold=True)
    add_text(s, 0.92, yy + 0.46, 5.6, 0.38, desc, size=10.5, color=MUTED, spacing=1.05)
add_rect(s, 7.12, 1.95, 5.56, 4.17, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 7.42, 2.18, 4.9, 0.35, "Database guarantees", size=17, color=FG, font=SERIF)
add_bullets(s, 7.42, 2.72, 4.95, 3.2, [
    "Prepared statements everywhere; multi-row updates run in transactions.",
    "PRAGMAs: foreign_keys=ON, busy_timeout=5000, WAL for file databases.",
    "PRAGMA user_version tracks migrations (V1 initial schema).",
    "Preferences auto-save sequentially on a background writer; close flushes.",
    "API credentials are never written to SQLite, logs, CSS or FXML.",
    "Bookmarks keep publisher metadata and excerpts only — no full article text.",
], size=11.5, space_after=8)
add_text(s, 0.65, 6.35, 12.0, 0.3,
         "Tests cover in-memory and @TempDir file databases, reopen persistence, transactions, cascades and repository round-trips.",
         size=10.5, color=SUBTLE, italic=True)
add_footer(s, 11)
add_notes(s, "Persistence is intentionally local and small. One preferences row stores theme, language and country; preferred "
             "categories and sources are separate child tables with cascading foreign keys; bookmarks keep the normalized article "
             "metadata and excerpt so saved cards still render offline. The database class owns prepared statements, transactions "
             "and PRAGMA user_version migrations. If the on-disk database cannot be opened, Main falls back to an in-memory database "
             "and tells the user through the status pill, so the app stays usable. Credentials never enter the database.")


# ---------------------------------------------------------------------------
# Slide 12 UI design system
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 12, "UI / UX", "A calm editorial design system in two themes",
           "Structure in FXML, appearance in CSS, colors only in light.css and dark.css.")
add_screenshot(s, "home-light.png", 0.65, 1.95, 6.0, 3.72)
add_screenshot(s, "home-dark-full.png", 6.85, 1.95, 5.95, 3.72)
add_text(s, 0.65, 5.77, 5.9, 0.28, "LIGHT · 1280×800 — centred 440 px search, 3 columns", size=10.5, color=SUBTLE)
add_text(s, 6.85, 5.77, 5.95, 0.28, "DARK · maximised — 4 stretched columns, no right whitespace", size=10.5, color=SUBTLE)
add_bullets(s, 0.65, 6.12, 12.1, 0.85, [
    ("Tokens + editorial type: ", "red accent, neutral surfaces, Georgia headlines, Segoe UI chrome; base.css has no literal colors."),
    ("Responsive grids: ", "FlowPane bound to the viewport via ResponsiveGridSupport — 2 / 3 / 4 columns, cover-cropped images, focus rings."),
], size=10.5, space_after=2, spacing=1.1)
add_footer(s, 12)
add_notes(s, "The UI follows the editorial design system we documented: warm neutral surfaces, one red accent, Georgia for headlines, "
             "Segoe UI for controls, and a strict token contract where base.css holds structure and states while light.css and dark.css "
             "supply every color. The screenshots show the same layout in light and dark themes. The top search field is centered at a "
             "medium 440px width, and card grids use FlowPane bound to the viewport so cards stretch and reflow from two columns at the "
             "minimum size to four columns when maximized, with no empty strip on the right.")


# ---------------------------------------------------------------------------
# Slide 13 Reader & image pipeline
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 13, "Reading experience", "The article reader and the image pipeline",
           "Every story opens in-app, centered and readable; images load asynchronously with a safe fallback.")
add_screenshot(s, "detail-dark-full.png", 0.65, 1.9, 7.45, 4.3)
add_rect(s, 8.35, 1.9, 4.35, 4.3, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 8.6, 2.12, 3.85, 0.35, "Detail layout", size=16, color=FG, font=SERIF)
add_bullets(s, 8.6, 2.62, 3.85, 1.7, [
    "Centered 1080 px column; title, meta and excerpt wrap instead of clipping.",
    "Hero image at 16:9 with adaptive 200–440 px height.",
    "Opens at top; Esc or Back returns to the feed or bookmarks.",
], size=10.5, space_after=6)
add_text(s, 8.6, 4.35, 3.85, 0.35, "ImageSupport", size=16, color=FG, font=SERIF)
add_bullets(s, 8.6, 4.83, 3.85, 1.35, [
    "Daemon loader threads, 4 s connect / 6 s read timeouts, 3 retries.",
    "In-flight URL de-duplication, 96-entry LRU cache, cover-crop viewport.",
    "JPEG/PNG/GIF/BMP negotiation; designed placeholder on failure.",
], size=10, space_after=4)
add_text(s, 0.65, 6.35, 7.45, 0.3,
         "Preview: lifestyle/editorial imagery is loaded from publisher URLs; the complete article stays on the publisher's site.",
         size=10, color=SUBTLE, italic=True)
add_footer(s, 13)
add_notes(s, "Opening a card replaces the feed with the in-app reader. The reading column is centered and capped at 1080 pixels, "
             "long labels wrap, and the hero image uses a width-bound 16:9 height. We fixed two subtle bugs here: the detail page could "
             "open scrolled down while its layout settled, and images could intermittently fail when a CDN negotiated AVIF or WebP, which "
             "JavaFX cannot decode. The ImageSupport loader now restricts accepted formats, retries with timeouts, de-duplicates concurrent "
             "requests and caches results. Failed or missing images simply keep the designed placeholder.")


# ---------------------------------------------------------------------------
# Slide 14 Screen tour
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 14, "Tour", "The other surfaces",
           "Discover, Categories, Settings and Bookmarks all share the same shell and visual language.")
tour = [
    ("Discover", "discover-dark-full.png", "Sections + curated Middle East topic"),
    ("Categories", "categories-dark-full.png", "Follow sections to shape Home"),
    ("Settings", "settings-dark-full.png", "Theme, region, preferred categories/sources"),
    ("Bookmarks", "bookmarks-dark-full.png", "Saved stories kept locally, newest first"),
]
for i, (title, img, caption) in enumerate(tour):
    col = i % 2
    row = i // 2
    x = 0.65 + col * 6.15
    y = 1.78 + row * 2.55
    add_text(s, x, y, 5.5, 0.28, title, size=14, color=FG, bold=True)
    add_screenshot(s, img, x, y + 0.32, 5.85, 1.83, frame_fill=SURFACE)
    add_text(s, x, y + 2.23, 5.8, 0.25, caption, size=10, color=SUBTLE)
add_footer(s, 14)
add_notes(s, "The other four surfaces round out the product. Discover offers one-click browsing of eight sections plus the "
             "Middle East topic backed by Guardian's tag feed. Categories lets users follow sections; the selection is shared with "
             "Settings and filters Home only. Settings handles appearance, region, preferred categories and sources, plus reset. "
             "Bookmarks lists saved stories newest first and can be removed in place or from the detail view. All four stretch cleanly "
             "to the window width in the dark theme shown here.")


# ---------------------------------------------------------------------------
# Slide 15 Reliability, security, ethics
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 15, "Trust", "Reliability, security and responsible publishing",
           "The application is designed to fail visibly and never pretend sample data is live news.")
cards = [
    ("Reliability", [
        "Provider errors are mapped to user-readable reasons with retry rules.",
        "Partial failures keep the stories that succeeded; total failures show retry.",
        "Preferences save sequentially off-thread and flush on shutdown.",
        "In-memory SQLite fallback when the disk database cannot open.",
    ]),
    ("Security", [
        "Keys come only from environment variables or config.local.properties.",
        "That file is git-ignored; the example file contains empty values.",
        "ApiKeys.toString() and request logs redact credentials and full URLs.",
        "No keys exist in FXML, CSS, app.properties, logs or SQLite.",
    ]),
    ("Responsible publishing", [
        "Every card and detail attributes the publisher and links to the original article.",
        "The app shows summaries and metadata only — never full copyrighted text.",
        "Sample article links on example.com are blocked with clear feedback.",
        "No scraping or bypassing of provider limits or terms.",
    ]),
]
for i, (title, bullets) in enumerate(cards):
    x = 0.65 + i * 4.08
    add_rect(s, x, 1.92, 3.82, 4.4, fill=SURFACE, line=BORDER, radius=0.08)
    add_rect(s, x + 0.28, 2.18, 0.42, 0.05, fill=PRIMARY, line=None, radius=0)
    add_text(s, x + 0.28, 2.35, 3.3, 0.4, title, size=18, color=FG, font=SERIF)
    add_bullets(s, x + 0.28, 2.93, 3.3, 3.1, bullets, size=11.5, space_after=11)
add_footer(s, 15)
add_notes(s, "Three cross-cutting concerns are worth calling out. Reliability means failures are explicit: provider errors produce "
             "actionable empty states, partial provider failures still render results, and database problems fall back to memory for the "
             "session. Security means credentials stay outside the repository and database and are redacted from logs. And responsible "
             "publishing is a product rule: we show attributable metadata and excerpts, block fictional sample links, and always send the "
             "reader to the publisher for the full story.")


# ---------------------------------------------------------------------------
# Slide 16 Testing
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 16, "Verification", "Automated tests plus manual UI sweeps",
           "The final clean build passes with zero failures, errors or skipped tests.")
add_rect(s, 0.65, 1.92, 3.55, 4.35, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 0.95, 2.22, 2.9, 1.1, "291", size=72, color=PRIMARY, font=SERIF, bold=False)
add_text(s, 0.95, 3.38, 2.95, 0.35, "tests passing", size=17, color=FG, bold=True)
add_text(s, 0.95, 3.86, 2.95, 0.6, "0 failures\n0 errors\n0 skipped", size=13, color=MUTED, spacing=1.2)
add_rect(s, 0.95, 5.02, 2.95, 0.012, fill=BORDER, line=None, radius=0)
add_text(s, 0.95, 5.22, 2.95, 0.8,
         "mvn -B clean test\nmvn -B -q -DskipTests package\n29 test classes",
         size=11.5, color=MUTED, spacing=1.35)
add_rect(s, 4.45, 1.92, 4.05, 4.35, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 4.72, 2.15, 3.5, 0.35, "What the suite covers", size=16, color=FG, font=SERIF)
add_bullets(s, 4.72, 2.66, 3.5, 3.35, [
    "HTTP client: status mapping, retries, backoff, throttling, timeouts.",
    "Providers + mappers with JSON fixtures (no live network).",
    "Singletons, services, preference filters and bookmark state.",
    "SQLite in-memory and temp-file repos, transactions, cascades.",
    "ResponsiveGridSupport column math and snap safety margin.",
    "Utilities: URL normalization, ISO codes, excerpts, time-ago.",
], size=10.5, space_after=5, spacing=1.1)
add_rect(s, 8.72, 1.92, 3.96, 4.35, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 8.98, 2.15, 3.45, 0.35, "Manual UI verification", size=16, color=FG, font=SERIF)
add_bullets(s, 8.98, 2.66, 3.45, 3.35, [
    "Live GNews + Guardian feeds and images; sample mode with no keys.",
    "Default 1280×800, minimum 1024×640 and maximized layouts.",
    "Light and dark themes, theme persistence across restarts.",
    "Bookmarks add/remove/persist; Discover, Categories, Settings flows.",
    "Detail opens at top, centered at 1080 px, with working hero image.",
    "Reference captures stored in docs/screenshots/.",
], size=10.5, space_after=5, spacing=1.1)
add_footer(s, 16)
add_notes(s, "Verification is two-layered. The automated suite now has 291 tests across 29 classes, all passing. It focuses on logic "
             "and persistence: HTTP behavior, provider mapping with fixtures, services, singletons, SQLite repositories and the responsive "
             "grid math. The UI itself was verified manually with both live providers and sample mode, at default, minimum and maximized "
             "window sizes, in both themes, including the layout and image fixes we made in the final polish. Screenshots from that sweep "
             "are committed under docs/screenshots.")


# ---------------------------------------------------------------------------
# Slide 17 Run/demo
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 17, "Demo", "Run it in under a minute",
           "Sample mode needs no credentials; adding keys switches the same UI to live publishers.")
add_rect(s, 0.65, 1.92, 6.0, 2.35, fill=RGBColor(0x0B, 0x0E, 0x13), line=BORDER, radius=0.07)
add_text(s, 0.95, 2.12, 5.4, 0.3, "TERMINAL", size=10, color=SUBTLE, bold=True)
add_text(s, 0.95, 2.55, 5.4, 1.5,
         "mvn clean javafx:run\n\n# optional live keys (git-ignored file)\n# config.local.properties\ngnews.api.key=…\nguardian.api.key=…",
         size=12, color=FG, font="Consolas", spacing=1.18)
add_rect(s, 6.88, 1.92, 5.8, 2.35, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 7.15, 2.14, 5.2, 0.35, "What to show in the demo", size=16, color=FG, font=SERIF)
add_bullets(s, 7.15, 2.65, 5.25, 1.45, [
    "Home feed + search + category chips, resize to show responsive grid.",
    "Open a story to show the centered reader and paper-plane publisher link.",
    "Save a bookmark, switch theme, add a preferred source, restart to show persistence.",
], size=11, space_after=5)
add_rect(s, 0.65, 4.52, 12.03, 1.75, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 0.95, 4.74, 3.0, 0.35, "Project deliverables", size=16, color=FG, font=SERIF)
deliverables = [
    ("Source + tests", "Maven project, 291 tests"),
    ("Documentation", "README + 6 guides in docs/"),
    ("Presentation", "PPTX deck + speaker guide"),
    ("Evidence", "Screenshots in docs/screenshots/"),
]
for i, (title, desc) in enumerate(deliverables):
    x = 0.95 + i * 2.95
    add_text(s, x, 5.26, 2.75, 0.3, title, size=12.5, color=PRIMARY_STRONG, bold=True)
    add_text(s, x, 5.58, 2.75, 0.45, desc, size=10.5, color=MUTED)
add_footer(s, 17)
add_notes(s, "Running the app is just mvn clean javafx:run. With no keys it opens in sample mode with 18 fictional stories, which is "
             "great for a safe demo. If keys are placed in the git-ignored config.local.properties, the same controllers load live GNews "
             "and Guardian stories. For a short demo I would show the responsive home feed, open an article in the reader, save a bookmark, "
             "switch the theme and mention that restarting keeps the preference and bookmark state.")


# ---------------------------------------------------------------------------
# Slide 18 Lessons / limitations / next
# ---------------------------------------------------------------------------
s = new_slide()
add_header(s, 18, "Reflection", "What we learned, what is next",
           "A polished desktop app is mostly about the seams: layout, async work and graceful failure.")
cols = [
    ("Lessons learned", [
        "JavaFX CSS does not support every web property; layout sizes belong in FXML/Java.",
        "Responsive grids need viewport-aware column math and a small snap safety margin.",
        "Image CDNs negotiate formats — restricting Accept headers fixed intermittent failures.",
        "Focus and scroll position race during dynamic layout; an initial scroll guard makes detail open at the top.",
    ]),
    ("Current limitations", [
        "First page only (20 requested; GNews clamps to 10); no Load more or background auto-refresh.",
        "Curated topics are Guardian-only; Middle East returns empty in sample mode.",
        "Single local profile; schema v1 only; thin jar launched with mvn javafx:run.",
        "No TestFX/visual regression suite; system fonts only; motion-light UI by design.",
    ]),
    ("Next steps", [
        "Add pagination / Load more and scheduled background refresh.",
        "Package a jlink/jpackage installer with a bundled runtime.",
        "More curated topics and provider-specific filters.",
        "Add TestFX smoke tests and optional bundled OFL fonts.",
    ]),
]
for i, (title, bullets) in enumerate(cols):
    x = 0.65 + i * 4.08
    add_rect(s, x, 1.92, 3.82, 4.45, fill=SURFACE, line=BORDER, radius=0.08)
    add_text(s, x + 0.28, 2.16, 3.3, 0.35, title, size=17, color=FG, font=SERIF)
    add_bullets(s, x + 0.28, 2.7, 3.3, 3.45, bullets, size=10.8, space_after=10, spacing=1.12)
add_footer(s, 18)
add_notes(s, "The final polish phase taught us a few practical JavaFX lessons. CSS support is not identical to the web, so sizing "
             "must be set in FXML or Java in some places. Responsive layout needs to account for pixel snapping and viewport width. "
             "Remote images require controlling accepted formats and handling failures asynchronously. And focus plus dynamic layout can "
             "race, which is why the detail view now guards its initial scroll position. The limitations list is honest: this is a "
             "single-page reader without background refresh, and there is no installer or headless UI suite yet. Those are natural next steps.")


# ---------------------------------------------------------------------------
# Slide 19 Thank you
# ---------------------------------------------------------------------------
s = new_slide()
add_rect(s, 0.0, 0.0, 0.18, SLIDE_H, fill=PRIMARY, line=None, radius=0)
add_text(s, 0.85, 1.2, 7.4, 0.3, "THANK YOU", size=11.5, color=PRIMARY, bold=True)
add_text(s, 0.85, 1.68, 7.8, 1.5, "Questions?", size=60, color=FG, font=SERIF)
add_text(s, 0.85, 3.35, 7.2, 1.1,
         "News Aggregator is ready to demo: run mvn clean javafx:run,\nor configure keys for live GNews and Guardian feeds.",
         size=17, color=MUTED, spacing=1.18)
recap = [("291", "automated tests"), ("5", "surfaces, one shell"), ("2", "live providers + mock"), ("100%", "pure Java desktop")]
for i, (big, label) in enumerate(recap):
    x = 0.85 + i * 2.0
    add_rect(s, x, 5.0, 1.82, 1.15, fill=SURFACE, line=BORDER, radius=0.09)
    add_text(s, x, 5.2, 1.82, 0.45, big, size=24, color=PRIMARY_STRONG, font=SERIF, align=PP_ALIGN.CENTER)
    add_text(s, x, 5.68, 1.82, 0.3, label, size=9.5, color=MUTED, align=PP_ALIGN.CENTER)
add_rect(s, 8.75, 1.25, 3.93, 5.2, fill=SURFACE, line=BORDER, radius=0.08)
add_text(s, 9.05, 1.55, 3.3, 0.35, "Project pack", size=16, color=FG, font=SERIF)
add_bullets(s, 9.05, 2.05, 3.35, 4.0, [
    "README.md — overview and run steps",
    "docs/ARCHITECTURE.md — layers, flows, threading",
    "docs/DESIGN_PATTERNS.md — full pattern catalogue",
    "docs/DATABASE.md — schema, migrations, repositories",
    "docs/UI_DESIGN.md — tokens, components, states",
    "docs/API_SETUP.md — credentials and providers",
    "docs/TESTING.md — strategy and verification",
    "docs/PRESENTATION.md — this talk, slide by slide",
], size=9.8, space_after=4)
add_footer(s, 19)
add_notes(s, "To summarize: News Aggregator is a pure Java 21 / JavaFX 21 desktop news client with five surfaces, "
             "two live providers plus an offline sample mode, SQLite-backed preferences and bookmarks, a polished responsive "
             "editorial UI, and 291 passing tests. The repository includes complete documentation, reference screenshots, "
             "the presentation and a speaker guide. Thank you — I am happy to answer questions or walk through the live demo.")


assert OUT.parent.exists()
prs.save(str(OUT))
print(f"Saved {OUT} with {len(prs.slides)} slides")
