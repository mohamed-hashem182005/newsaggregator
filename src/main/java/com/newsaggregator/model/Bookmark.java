package com.newsaggregator.model;

import java.time.Instant;
import java.util.Objects;

/**
 * A saved article.
 *
 * <p>The whole article travels with the bookmark so the Bookmarks screen still renders when the
 * article has dropped out of the provider's window or the app is offline.</p>
 */
public record Bookmark(NewsArticle article, Instant savedAt) {

    public Bookmark {
        Objects.requireNonNull(article, "article");
        Objects.requireNonNull(savedAt, "savedAt");
    }

    public static Bookmark of(NewsArticle article) {
        return new Bookmark(article, Instant.now());
    }

    public static Bookmark of(NewsArticle article, Instant savedAt) {
        return new Bookmark(article, savedAt);
    }

    /** Matches {@link NewsArticle#canonicalKey()} so a bookmark collapses any duplicate. */
    public String key() {
        return article.canonicalKey();
    }
}
