package com.newsaggregator.api.provider;

import com.newsaggregator.api.ApiRequest;
import com.newsaggregator.api.ApiResponse;
import com.newsaggregator.api.NewsApiClient;
import com.newsaggregator.domain.NewsProviderException;
import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.model.ContentType;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.testutil.Fixtures;
import com.newsaggregator.testutil.TestTransport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GNewsProviderTest {

    private static final String KEY = "test-gnews-key";

    private TestTransport transport;
    private GNewsProvider provider;

    @BeforeEach
    void setUp() {
        transport = new TestTransport();
        provider = new GNewsProvider(NewsApiClient.builder(transport).sleeper(duration -> { }).build(), KEY);
    }

    private void respondWithFixture() {
        transport = TestTransport.returning(
                ApiResponse.of(200, Fixtures.json("gnews-headlines.json").toString()));
        provider = new GNewsProvider(NewsApiClient.builder(transport).sleeper(duration -> { }).build(), KEY);
    }

    @Test
    @DisplayName("identity and configuration")
    void identity() {
        assertEquals("gnews", provider.name());
        assertEquals("GNews", provider.displayName());
        assertTrue(provider.isConfigured());
        assertFalse(new GNewsProvider(NewsApiClient.defaultClient(), " ").isConfigured());
    }

    @Test
    @DisplayName("its payload is normalised onto the shared model")
    void mapsPayload() {
        respondWithFixture();

        List<NewsArticle> articles = provider.topHeadlines(NewsQuery.defaults());

        assertEquals(3, articles.size());
        NewsArticle first = articles.get(0);
        assertEquals("Coastal nations agree shared fund for storm defences", first.title());
        assertEquals("https://example.com/world/storm-fund?utm_source=gnews", first.articleUrl());
        assertEquals("Atlas Briefing", first.sourceName());
        assertEquals("https://example.com/images/storm-fund.jpg", first.imageUrl());
        assertEquals(Instant.parse("2026-12-15T09:30:00Z"), first.publishedAt());
        assertEquals(NewsCategory.GENERAL, first.category());
        assertEquals("en", first.language());
        assertEquals(ContentType.UNKNOWN, first.contentType());

        assertFalse(articles.get(1).hasImage(), "missing image stays missing");
        assertEquals("Meridian Wire", articles.get(1).sourceName());
        assertNull(articles.get(2).publishedAt(), "a malformed date loses only the date");
    }

    @Test
    @DisplayName("entries without a title or a link are skipped, not fatal")
    void skipsUnusableEntries() {
        respondWithFixture();

        List<String> titles = provider.topHeadlines(NewsQuery.defaults()).stream()
                .map(NewsArticle::title)
                .toList();

        assertFalse(titles.contains("Story without a link"));
        assertFalse(titles.stream().anyMatch(String::isBlank));
        assertEquals(3, titles.size());
    }

    @Test
    @DisplayName("the free-tier query shape is exactly what GNews documents")
    void buildsTopHeadlinesQuery() {
        respondWithFixture();

        provider.topHeadlines(NewsQuery.defaults());

        ApiRequest request = transport.lastRequest();
        assertEquals("/api/v4/top-headlines", request.uri().getPath());
        Map<String, String> query = query(request);
        assertEquals("general", query.get("category"));
        assertEquals("en", query.get("lang"));
        assertEquals("us", query.get("country"));
        assertEquals("10", query.get("max"));
        assertEquals("1", query.get("page"));
        assertEquals(KEY, query.get("apikey"));
    }

    @Test
    @DisplayName("a larger page size is clamped to the free-plan ceiling")
    void clampsPageSize() {
        respondWithFixture();

        provider.topHeadlines(NewsQuery.defaults().withPageSize(100));

        assertEquals("10", query(transport.lastRequest()).get("max"));
        assertEquals("1", query(transport.lastRequest()).get("page"));
    }

    @Test
    @DisplayName("page number is forwarded for pagination")
    void forwardsPageNumber() {
        respondWithFixture();

        provider.topHeadlines(NewsQuery.defaults().nextPage());

        assertEquals("2", query(transport.lastRequest()).get("page"));
    }

    @Test
    @DisplayName("canonical categories become GNews topics")
    void mapsCategories() {
        respondWithFixture();

        provider.newsByCategory(NewsCategory.POLITICS, NewsQuery.defaults());
        assertEquals("nation", query(transport.lastRequest()).get("category"));

        provider.newsByCategory(NewsCategory.TECHNOLOGY, NewsQuery.defaults());
        assertEquals("technology", query(transport.lastRequest()).get("category"));

        provider.newsByCategory(NewsCategory.SPORTS, NewsQuery.defaults());
        assertEquals("sports", query(transport.lastRequest()).get("category"));
    }

    @Test
    @DisplayName("search uses the search endpoint and encodes the keyword")
    void searchUsesSearchEndpoint() {
        respondWithFixture();

        provider.searchNews("climate change", NewsQuery.defaults());

        ApiRequest request = transport.lastRequest();
        assertEquals("/api/v4/search", request.uri().getPath());
        assertEquals("climate change", query(request).get("q"));
        assertFalse(query(request).containsKey("category"),
                "category filtering is a top-headlines feature, not a search parameter");
    }

    @Test
    @DisplayName("a blank search keyword is rejected before it costs a request")
    void rejectsBlankSearch() {
        assertThrows(IllegalArgumentException.class,
                () -> provider.searchNews("  ", NewsQuery.defaults()));
        assertEquals(0, transport.calls());
    }

    @Test
    @DisplayName("an unconfigured provider fails clearly and silently")
    void unconfiguredProvider() {
        GNewsProvider unconfigured = new GNewsProvider(NewsApiClient.defaultClient(), null);

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> unconfigured.topHeadlines(NewsQuery.defaults()));

        assertEquals(NewsProviderException.Reason.NOT_CONFIGURED, error.reason());
    }

    @Test
    @DisplayName("the credential never appears in a log-safe request description")
    void keyIsRedacted() {
        respondWithFixture();

        provider.topHeadlines(NewsQuery.defaults());

        String description = transport.lastRequest().describe();
        assertTrue(description.contains("apikey=***"));
        assertFalse(description.contains(KEY));
    }

    /** Decodes the raw query string so assertions read like the API contract. */
    private static Map<String, String> query(ApiRequest request) {
        Map<String, String> values = new LinkedHashMap<>();
        String raw = request.uri().getRawQuery();
        if (raw == null) {
            return values;
        }
        for (String pair : raw.split("&")) {
            String[] parts = pair.split("=", 2);
            values.put(
                    URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                    parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
        }
        return values;
    }
}
