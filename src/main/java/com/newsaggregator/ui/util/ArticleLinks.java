package com.newsaggregator.ui.util;

import java.net.URI;
import java.util.Locale;

/**
 * Small URL classification helpers for the UI.
 *
 * <p>Kept out of the controllers so the rule can be unit-tested without JavaFX, and so every
 * surface that links to a publisher applies the same safety check.</p>
 */
public final class ArticleLinks {

    private ArticleLinks() {
        // utility
    }

    /**
     * True for the fictional links supplied by {@code MockNewsProvider}.
     *
     * <p>Sample stories must never send a reader to a non-existent page that looks real. The
     * dashboard explains that a configured API key is needed instead of opening the link.</p>
     */
    public static boolean isSampleLink(String url) {
        String host = host(url);
        if (host == null) {
            return false;
        }
        return host.equals("example.com") || host.endsWith(".example.com");
    }

    /** Lower-cased host, or {@code null} when the URL has none or is malformed. */
    public static String host(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            String host = URI.create(url.trim()).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
