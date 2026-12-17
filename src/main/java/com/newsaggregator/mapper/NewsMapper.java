package com.newsaggregator.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;

import java.util.List;

/**
 * Turns one provider's JSON payload into the application's articles.
 *
 * <p>Each implementation is a pure function over a parsed response, which is why provider tests
 * can run against checked-in fixtures instead of the network. Implementations must skip
 * unusable entries (no title, no URL) rather than throw: one broken item must not cost the page.</p>
 */
public interface NewsMapper {

    /**
     * @param payload           the provider's parsed response root
     * @param fallbackCategory  the category requested, used when the payload does not say
     * @param language          the language requested, recorded on each article
     * @return an immutable list, never {@code null}
     */
    List<NewsArticle> map(JsonNode payload, NewsCategory fallbackCategory, String language);
}
