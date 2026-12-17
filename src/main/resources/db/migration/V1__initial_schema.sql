-- Initial SQLite schema for News Aggregator (version 1).
-- API credentials are never stored in the database.

CREATE TABLE IF NOT EXISTS user_preferences (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    theme TEXT NOT NULL DEFAULT 'LIGHT',
    language TEXT NOT NULL DEFAULT 'en',
    country TEXT NOT NULL DEFAULT 'us',
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS preferred_categories (
    user_preferences_id INTEGER NOT NULL,
    category_id TEXT NOT NULL,
    PRIMARY KEY (user_preferences_id, category_id),
    FOREIGN KEY (user_preferences_id) REFERENCES user_preferences(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS preferred_sources (
    user_preferences_id INTEGER NOT NULL,
    source_name TEXT NOT NULL,
    PRIMARY KEY (user_preferences_id, source_name),
    FOREIGN KEY (user_preferences_id) REFERENCES user_preferences(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS bookmarks (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    article_key TEXT NOT NULL UNIQUE,
    provider_article_id TEXT,
    title TEXT NOT NULL,
    description TEXT,
    image_url TEXT,
    article_url TEXT NOT NULL,
    source_name TEXT,
    author TEXT,
    published_at TEXT,
    category_id TEXT NOT NULL,
    language TEXT,
    content_type TEXT NOT NULL,
    saved_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_bookmarks_saved_at ON bookmarks (saved_at DESC, id DESC);
