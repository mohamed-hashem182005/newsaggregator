package com.newsaggregator.domain;

import com.newsaggregator.util.IsoCodes;

/**
 * The provider-independent shape of a news request.
 *
 * <p>Providers disagree on everything else, but every one of them paginates by page and size and
 * filters by language and country. Keeping those in one validated value object stops a bad page
 * number from reaching the network.</p>
 */
public record NewsQuery(String language, String country, int page, int pageSize) {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    public NewsQuery {
        language = IsoCodes.language(language);
        country = IsoCodes.country(country);
        if (page < 1) {
            throw new IllegalArgumentException("page must be 1 or greater, was " + page);
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "pageSize must be between 1 and " + MAX_PAGE_SIZE + ", was " + pageSize);
        }
    }

    public static NewsQuery defaults() {
        return new NewsQuery("en", "us", 1, DEFAULT_PAGE_SIZE);
    }

    public static NewsQuery of(String language, String country) {
        return new NewsQuery(language, country, 1, DEFAULT_PAGE_SIZE);
    }

    public NewsQuery withLanguage(String value) {
        return new NewsQuery(value, country, page, pageSize);
    }

    public NewsQuery withCountry(String value) {
        return new NewsQuery(language, value, page, pageSize);
    }

    public NewsQuery withPage(int value) {
        return new NewsQuery(language, country, value, pageSize);
    }

    public NewsQuery withPageSize(int value) {
        return new NewsQuery(language, country, page, value);
    }

    public NewsQuery nextPage() {
        return withPage(page + 1);
    }

    /** Stable identity for caching; equal queries may share one provider response. */
    public String cacheKey() {
        return language + ':' + country + ':' + page + ':' + pageSize;
    }
}
