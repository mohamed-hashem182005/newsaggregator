package com.newsaggregator.model;

/**
 * A publisher, as far as the UI needs to know it.
 *
 * <p>Sources are open-ended — every provider reports its own list — so equality is by name and
 * there is no fixed catalogue. Preferences persist the name, not this object.</p>
 *
 * @param url publisher home page, may be {@code null} when the provider does not supply one
 */
public record NewsSource(String name, String url) {

    public NewsSource {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("NewsSource.name must not be blank");
        }
        name = name.trim();
        url = url == null || url.isBlank() ? null : url.trim();
    }

    public static NewsSource of(String name) {
        return new NewsSource(name, null);
    }
}
