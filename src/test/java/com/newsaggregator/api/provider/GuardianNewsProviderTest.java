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

class GuardianNewsProviderTest {

    private static final String KEY = "test-guardian-key";

    private TestTransport transport;
    private GuardianNewsProvider provider;

    @BeforeEach
    void setUp() {
        resetWithFixture();
    }

    private void resetWithFixture() {
        transport = TestTransport.returning(
                ApiResponse.of(200, Fixtures.json("guardian-search.json").toString()));
        provider = new GuardianNewsProvider(
                NewsApiClient.builder(transport).sleeper(duration -> { }).build(), KEY);
    }

    @Test
    @DisplayName("identity and configuration")
    void identity() {
        assertEquals("guardian", provider.name());
        assertEquals("The Guardian", provider.displayName());
        assertTrue(provider.isConfigured());
        assertFalse(new GuardianNewsProvider(NewsApiClient.defaultClient(), "").isConfigured());
    }

    @Test
    @DisplayName("its payload is normalised onto the shared model")
    void mapsPayload() {
        List<NewsArticle> articles = provider.topHeadlines(NewsQuery.defaults());

        assertEquals(2, articles.size(), "the entry without a URL is skipped");

        NewsArticle first = articles.get(0);
        assertEquals("Coastal nations agree shared fund for storm defences", first.title());
        assertEquals("world/2026/dec/15/storm-fund", first.id());
        assertEquals("https://www.theguardian.com/world/2026/dec/15/storm-fund", first.articleUrl());
        assertEquals("<p>Twelve governments signed a ten-year agreement.</p>", first.description());
        assertEquals("Priya Raman", first.author());
        assertEquals("The Guardian", first.sourceName());
        assertEquals("https://i.guim.co.uk/img/media/storm-fund.jpg", first.imageUrl());
        assertEquals(Instant.parse("2026-12-15T10:00:00Z"), first.publishedAt());
        assertEquals(NewsCategory.WORLD, first.category());
        assertEquals(ContentType.NEWS, first.contentType());
        assertEquals("en", first.language());

        NewsArticle live = articles.get(1);
        assertEquals(ContentType.LIVE, live.contentType());
        assertEquals(NewsCategory.SCIENCE, live.category());
        assertNull(live.imageUrl());
        assertNull(live.author());
    }

    @Test
    @DisplayName("headlines are a newest-first search with no section filter")
    void headlinesUseNewestSearch() {
        provider.topHeadlines(NewsQuery.defaults());

        ApiRequest request = transport.lastRequest();
        assertEquals("/search", request.uri().getPath());
        Map<String, String> query = query(request);
        assertEquals("newest", query.get("order-by"));
        assertEquals("20", query.get("page-size"));
        assertEquals("1", query.get("page"));
        assertEquals(KEY, query.get("api-key"));
        assertTrue(query.get("show-fields").contains("trailText"));
        assertFalse(query.containsKey("section"));
        assertFalse(query.containsKey("q"));
    }

    @Test
    @DisplayName("canonical categories become Guardian sections")
    void mapsCategories() {
        provider.newsByCategory(NewsCategory.HEALTH, NewsQuery.defaults());
        assertEquals("society", query(transport.lastRequest()).get("section"));

        provider.newsByCategory(NewsCategory.SPORTS, NewsQuery.defaults());
        assertEquals("sport", query(transport.lastRequest()).get("section"));

        provider.newsByCategory(NewsCategory.ENTERTAINMENT, NewsQuery.defaults());
        assertEquals("culture", query(transport.lastRequest()).get("section"));

        provider.newsByCategory(NewsCategory.GENERAL, NewsQuery.defaults());
        assertFalse(query(transport.lastRequest()).containsKey("section"));
    }

    @Test
    @DisplayName("the page size respects Guardian's documented maximum")
    void clampsPageSize() {
        provider.topHeadlines(NewsQuery.defaults().withPageSize(NewsQuery.MAX_PAGE_SIZE));

        assertEquals("50", query(transport.lastRequest()).get("page-size"));
    }

    @Test
    @DisplayName("curated topics use Guardian tags instead of broad keyword search")
    void mapsTopicsToTags() {
        provider.newsByTopic("middle-east", NewsQuery.defaults());

        Map<String, String> query = query(transport.lastRequest());
        assertEquals("world/middleeast", query.get("tag"));
        assertFalse(query.containsKey("section"));
        assertFalse(query.containsKey("q"));

        int calls = transport.calls();
        assertTrue(provider.newsByTopic("unknown-topic", NewsQuery.defaults()).isEmpty());
        assertTrue(provider.newsByTopic("   ", NewsQuery.defaults()).isEmpty());
        assertEquals(calls, transport.calls(), "unknown or blank topics never hit the network");
    }

    @Test
    @DisplayName("search forwards the keyword")
    void searchForwardsKeyword() {
        provider.searchNews("storm defences", NewsQuery.defaults());

        assertEquals("storm defences", query(transport.lastRequest()).get("q"));
        assertFalse(query(transport.lastRequest()).containsKey("section"));
    }

    @Test
    @DisplayName("a blank search keyword is rejected before the network")
    void rejectsBlankSearch() {
        assertThrows(IllegalArgumentException.class,
                () -> provider.searchNews(null, NewsQuery.defaults()));
        assertEquals(0, transport.calls());
    }

    @Test
    @DisplayName("an unconfigured provider fails clearly")
    void unconfiguredProvider() {
        GuardianNewsProvider unconfigured = new GuardianNewsProvider(NewsApiClient.defaultClient(), " ");

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> unconfigured.topHeadlines(NewsQuery.defaults()));

        assertEquals(NewsProviderException.Reason.NOT_CONFIGURED, error.reason());
    }

    @Test
    @DisplayName("the credential never appears in a log-safe request description")
    void keyIsRedacted() {
        provider.topHeadlines(NewsQuery.defaults());

        String description = transport.lastRequest().describe();
        assertTrue(description.contains("api-key=***"));
        assertFalse(description.contains(KEY));
    }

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
