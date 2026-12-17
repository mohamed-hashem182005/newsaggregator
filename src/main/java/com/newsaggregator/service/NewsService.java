package com.newsaggregator.service;

import com.newsaggregator.api.provider.MockNewsProvider;
import com.newsaggregator.config.ApiKeys;
import com.newsaggregator.domain.NewsProvider;
import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.factory.NewsProviderFactory;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.singleton.NewsDataFetcher;
import com.newsaggregator.singleton.UserSettingsManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

/**
 * The application service the presentation layer talks to.
 *
 * <p>It exists so no controller has to know how providers are selected, what a query looks like,
 * or that a fetcher singleton sits underneath. A screen asks for headlines, a category or a
 * search; this class builds the request from the user's stored preferences and answers.</p>
 *
 * <p>Methods are synchronous and touch no JavaFX types, which lets the controllers wrap them in
 * {@code Task} in Phase 5 and keeps the Application Thread free. Caching belongs to
 * {@link NewsDataFetcher}; {@link #refresh()} is the one explicit way to bypass it.</p>
 */
public final class NewsService {

    private static final Logger LOG = LoggerFactory.getLogger(NewsService.class);

    private final NewsDataFetcher fetcher;
    private final UserSettingsManager settings;
    private final List<NewsProvider> providers;
    private final boolean mockMode;

    public NewsService(NewsDataFetcher fetcher, UserSettingsManager settings, List<NewsProvider> providers) {
        this.fetcher = Objects.requireNonNull(fetcher, "fetcher");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.providers = List.copyOf(Objects.requireNonNull(providers, "providers"));
        this.mockMode = !this.providers.isEmpty()
                && this.providers.stream().allMatch(provider -> MockNewsProvider.NAME.equals(provider.name()));
        this.fetcher.registerProviders(this.providers);
    }

    /**
     * Production wiring: read credentials, choose providers, register them with the shared fetcher.
     * Called once at startup; never contacts the network.
     */
    public static NewsService createDefault() {
        ApiKeys keys = ApiKeys.fromEnvironment();
        NewsService service = new NewsService(
                NewsDataFetcher.getInstance(),
                UserSettingsManager.getInstance(),
                NewsProviderFactory.create(keys));
        LOG.info("News source: {}", service.providerSummary());
        return service;
    }

    /**
     * Headlines from the configured providers, narrowed by the user's preferred categories and
     * sources on Home. Explicit category browsing and search still cover every section so a
     * preference can never hide a story the reader deliberately asked for.
     */
    public List<NewsArticle> topHeadlines() {
        return applyPreferredFilters(fetcher.topHeadlines(currentQuery()), settings.preferences());
    }

    static List<NewsArticle> applyPreferredFilters(List<NewsArticle> articles,
                                                   UserPreferences preferences) {
        if (articles == null || articles.isEmpty()) {
            return List.of();
        }
        if (!preferences.hasCategoryPreferences() && !preferences.hasSourcePreferences()) {
            return List.copyOf(articles);
        }
        boolean filterCategories = preferences.hasCategoryPreferences();
        boolean filterSources = preferences.hasSourcePreferences();
        return articles.stream()
                .filter(article -> !filterCategories || preferences.prefers(article.category()))
                .filter(article -> !filterSources || preferences.prefersSource(article.sourceName()))
                .toList();
    }

    public List<NewsArticle> newsByCategory(NewsCategory category) {
        return fetcher.newsByCategory(category, currentQuery());
    }

    /**
     * Curated topic feed, such as the Guardian's {@code world/middleeast} tag. Explicit browsing
     * stays unfiltered by Home preferences, just like category browsing and search.
     */
    public List<NewsArticle> newsByTopic(String topic) {
        return fetcher.newsByTopic(topic, currentQuery());
    }

    public List<NewsArticle> search(String keyword) {
        return fetcher.searchNews(keyword, currentQuery());
    }

    /** Drops cached responses so the next call reflects the publisher's latest state. */
    public void refresh() {
        fetcher.invalidate();
    }

    /** The query implied by the user's language and country preferences. */
    public NewsQuery currentQuery() {
        return new NewsQuery(
                settings.preferences().language(),
                settings.preferences().country(),
                1,
                NewsQuery.DEFAULT_PAGE_SIZE);
    }

    public boolean isMockMode() {
        return mockMode;
    }

    public List<NewsProvider> providers() {
        return providers;
    }

    /** Log-safe description of what is actually feeding the app. */
    public String providerSummary() {
        if (providers.isEmpty()) {
            return "No news provider";
        }
        if (mockMode) {
            return "Sample data (no API key configured)";
        }
        return String.join(", ", providers.stream().map(NewsProvider::displayName).toList());
    }

    /**
     * Short source name for UI labels.
     *
     * <p>{@link #providerSummary()} is deliberately explanatory for logs; a caption beside
     * "Latest" needs the concise form.</p>
     */
    public String sourceLabel() {
        return mockMode ? "Sample data" : providerSummary();
    }
}
