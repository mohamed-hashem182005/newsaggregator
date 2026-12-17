package com.newsaggregator.api.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.newsaggregator.api.ApiRequest;
import com.newsaggregator.api.NewsApiClient;
import com.newsaggregator.domain.NewsProvider;
import com.newsaggregator.domain.NewsProviderException;
import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.mapper.GNewsNewsMapper;
import com.newsaggregator.mapper.NewsMapper;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;

import java.util.List;
import java.util.Map;

/**
 * GNews (gnews.io) as a {@link NewsProvider}.
 *
 * <p>Two quirks of the free tier are encoded rather than hidden:</p>
 * <ul>
 *   <li>At most ten articles per request, so {@code max} is clamped even if the caller asks for
 *       more.</li>
 *   <li>GNews has no author and no content type; those stay absent on the model instead of being
 *       filled with invented values.</li>
 * </ul>
 *
 * <p>The API key is required and travels as the {@code apikey} query parameter, which
 * {@link ApiRequest} redacts from every description.</p>
 */
public final class GNewsProvider implements NewsProvider {

    public static final String NAME = "gnews";
    public static final String DISPLAY_NAME = "GNews";
    /** Free-plan ceiling. Paid plans raise it, but the app must work on a free key. */
    static final int FREE_MAX_ARTICLES = 10;

    private static final String BASE_URL = "https://gnews.io/api/v4";
    private static final String FALLBACK_TOPIC = "general";

    /** Canonical category slug to GNews' own topic vocabulary. */
    private static final Map<String, String> TOPICS = Map.of(
            "general", "general",
            "world", "world",
            "politics", "nation",
            "business", "business",
            "technology", "technology",
            "science", "science",
            "health", "health",
            "sports", "sports",
            "entertainment", "entertainment");

    private final NewsApiClient client;
    private final String apiKey;
    private final NewsMapper mapper;

    public GNewsProvider(NewsApiClient client, String apiKey) {
        this(client, apiKey, new GNewsNewsMapper());
    }

    GNewsProvider(NewsApiClient client, String apiKey, NewsMapper mapper) {
        this.client = client;
        this.apiKey = apiKey == null || apiKey.isBlank() ? null : apiKey.trim();
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String displayName() {
        return DISPLAY_NAME;
    }

    @Override
    public boolean isConfigured() {
        return apiKey != null;
    }

    @Override
    public List<NewsArticle> topHeadlines(NewsQuery query) {
        return fetch("top-headlines", NewsCategory.GENERAL, null, query);
    }

    @Override
    public List<NewsArticle> searchNews(String keyword, NewsQuery query) {
        return fetch("search", NewsCategory.GENERAL, requireKeyword(keyword), query);
    }

    @Override
    public List<NewsArticle> newsByCategory(NewsCategory category, NewsQuery query) {
        NewsCategory resolved = category == null ? NewsCategory.GENERAL : category;
        return fetch("top-headlines", resolved, null, query);
    }

    private List<NewsArticle> fetch(String endpoint, NewsCategory category, String keyword, NewsQuery query) {
        if (!isConfigured()) {
            throw NewsProviderException.notConfigured(DISPLAY_NAME);
        }
        ApiRequest.Builder request = ApiRequest.builder(DISPLAY_NAME, BASE_URL + "/" + endpoint)
                .query("lang", query.language())
                .query("country", query.country())
                .query("max", Math.min(query.pageSize(), FREE_MAX_ARTICLES))
                .query("page", query.page())
                .query("apikey", apiKey);
        // The category filter belongs to top-headlines; sending it to /search is not part of the
        // documented contract, so search stays keyword-only.
        if ("top-headlines".equals(endpoint)) {
            request.query("category", TOPICS.getOrDefault(category.slug(), FALLBACK_TOPIC));
        }
        if (keyword != null) {
            request.query("q", keyword);
        }
        JsonNode payload = client.getJson(request.build());
        return mapper.map(payload, category, query.language());
    }

    private static String requireKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new IllegalArgumentException("Search keyword must not be blank");
        }
        return keyword.trim();
    }
}
