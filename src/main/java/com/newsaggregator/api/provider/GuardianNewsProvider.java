package com.newsaggregator.api.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.newsaggregator.api.ApiRequest;
import com.newsaggregator.api.NewsApiClient;
import com.newsaggregator.domain.NewsProvider;
import com.newsaggregator.domain.NewsProviderException;
import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.mapper.GuardianNewsMapper;
import com.newsaggregator.mapper.NewsMapper;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;

import java.util.List;
import java.util.Map;

/**
 * The Guardian Open Platform as a second live provider.
 *
 * <p>It shares nothing with GNews beyond the {@link NewsProvider} contract, which is the point:
 * its response has a wrapper object, ISO timestamps, sections instead of categories, content types
 * and an author. All of that is normalised by {@link GuardianNewsMapper}.</p>
 *
 * <p>Guardian has no "top headlines" endpoint. Newest-first search is the honest equivalent, and
 * the UI therefore never labels this data as breaking.</p>
 */
public final class GuardianNewsProvider implements NewsProvider {

    public static final String NAME = "guardian";
    public static final String DISPLAY_NAME = "The Guardian";

    /** Guardian's documented maximum for {@code page-size}. */
    static final int MAX_PAGE_SIZE = 50;

    private static final String BASE_URL = "https://content.guardianapis.com";
    private static final String FIELDS = "trailText,headline,byline,thumbnail";

    /** Canonical category slug to Guardian section id. */
    private static final Map<String, String> SECTIONS = Map.of(
            "world", "world",
            "politics", "politics",
            "business", "business",
            "technology", "technology",
            "science", "science",
            "health", "society",
            "sports", "sport",
            "entertainment", "culture");

    /** App topic slugs mapped to Guardian's curated tag ids. */
    private static final Map<String, String> TOPIC_TAGS = Map.of(
            "middle-east", "world/middleeast");

    private final NewsApiClient client;
    private final String apiKey;
    private final NewsMapper mapper;

    public GuardianNewsProvider(NewsApiClient client, String apiKey) {
        this(client, apiKey, new GuardianNewsMapper());
    }

    GuardianNewsProvider(NewsApiClient client, String apiKey, NewsMapper mapper) {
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
        return fetch(null, null, null, NewsCategory.GENERAL, query);
    }

    @Override
    public List<NewsArticle> searchNews(String keyword, NewsQuery query) {
        if (keyword == null || keyword.isBlank()) {
            throw new IllegalArgumentException("Search keyword must not be blank");
        }
        return fetch(null, null, keyword.trim(), NewsCategory.GENERAL, query);
    }

    @Override
    public List<NewsArticle> newsByCategory(NewsCategory category, NewsQuery query) {
        NewsCategory resolved = category == null ? NewsCategory.GENERAL : category;
        return fetch(SECTIONS.get(resolved.slug()), null, null, resolved, query);
    }

    /**
     * Curated regional feed. Guardian tags are far more precise than keyword search for a region
     * such as the Middle East, whose plain-text search would also match unrelated "middle" or
     * "east" stories.
     */
    @Override
    public List<NewsArticle> newsByTopic(String topic, NewsQuery query) {
        if (topic == null || topic.isBlank()) {
            return List.of();
        }
        String tag = TOPIC_TAGS.get(topic.trim().toLowerCase(java.util.Locale.ROOT));
        if (tag == null) {
            return List.of();
        }
        return fetch(null, tag, null, NewsCategory.WORLD, query);
    }

    private List<NewsArticle> fetch(String section, String tag, String keyword,
                                    NewsCategory category, NewsQuery query) {
        if (!isConfigured()) {
            throw NewsProviderException.notConfigured(DISPLAY_NAME);
        }
        // Guardian is English-language and does not filter by country, so the language/country
        // part of the query is intentionally not sent.
        ApiRequest.Builder request = ApiRequest.builder(DISPLAY_NAME, BASE_URL + "/search")
                .query("api-key", apiKey)
                .query("page", query.page())
                .query("page-size", Math.min(query.pageSize(), MAX_PAGE_SIZE))
                .query("order-by", "newest")
                .query("show-fields", FIELDS);
        if (section != null) {
            request.query("section", section);
        }
        if (tag != null) {
            request.query("tag", tag);
        }
        if (keyword != null) {
            request.query("q", keyword);
        }
        JsonNode payload = client.getJson(request.build());
        return mapper.map(payload, category, query.language());
    }
}
