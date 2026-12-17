package com.newsaggregator.domain;

import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;

import java.util.List;

/**
 * The contract every news source implements.
 *
 * <p>Defined in the domain layer so the application can depend on *a* news source rather than on
 * GNews, The Guardian or RSS. Controllers never see this type — they talk to
 * {@code NewsDataFetcher}.</p>
 *
 * <p>Implementations must return an immutable list, never {@code null}, and must translate
 * transport and payload problems into {@link NewsProviderException} with an accurate
 * {@link NewsProviderException.Reason}.</p>
 */
public interface NewsProvider {

    /** Stable identifier used in logs and error messages, e.g. {@code "gnews"}. */
    String name();

    /** Human-readable name for the UI, e.g. {@code "GNews"}. */
    String displayName();

    /**
     * Whether the provider has what it needs to run (usually an API key).
     * Unconfigured providers are skipped by {@code NewsDataFetcher} instead of failing requests.
     */
    boolean isConfigured();

    List<NewsArticle> topHeadlines(NewsQuery query) throws NewsProviderException;

    List<NewsArticle> searchNews(String keyword, NewsQuery query) throws NewsProviderException;

    List<NewsArticle> newsByCategory(NewsCategory category, NewsQuery query) throws NewsProviderException;

    /**
     * Provider-defined topic feed, such as a curated regional tag. The default is empty so a
     * provider without topic support simply contributes nothing instead of failing a mixed feed.
     * Unknown topics also return an empty list.
     */
    default List<NewsArticle> newsByTopic(String topic, NewsQuery query) throws NewsProviderException {
        return List.of();
    }
}
