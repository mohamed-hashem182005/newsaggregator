package com.newsaggregator.service;

import com.newsaggregator.api.provider.MockNewsProvider;
import com.newsaggregator.domain.NewsProvider;
import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.singleton.NewsDataFetcher;
import com.newsaggregator.singleton.UserSettingsManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewsServiceTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-16T12:00:00Z"), ZoneOffset.UTC);

    private UserSettingsManager settings;
    private NewsDataFetcher fetcher;

    @BeforeEach
    void setUp() {
        settings = UserSettingsManager.getInstance();
        settings.load(UserPreferences.defaults());
        fetcher = NewsDataFetcher.getInstance();
    }

    @AfterEach
    void tearDown() {
        settings.load(UserPreferences.defaults());
    }

    private NewsService mockService() {
        return new NewsService(fetcher, settings, List.of(new MockNewsProvider(FIXED_CLOCK)));
    }

    @Test
    @DisplayName("sample data is detected and described honestly")
    void mockModeIsDetected() {
        NewsService service = mockService();

        assertTrue(service.isMockMode());
        assertTrue(service.providerSummary().contains("Sample data"));
        assertEquals(1, service.providers().size());
    }

    @Test
    @DisplayName("headlines, categories and search all flow through the same service")
    void delegatesToFetcher() {
        NewsService service = mockService();

        assertEquals(18, service.topHeadlines().size());
        assertEquals(2, service.newsByCategory(NewsCategory.TECHNOLOGY).size());

        List<NewsArticle> search = service.search("database");
        assertEquals(1, search.size());
        assertTrue(search.get(0).title().contains("database"));
    }

    @Test
    @DisplayName("a blank search never reaches a provider")
    void blankSearchDoesNotReachProvider() {
        CapturingProvider provider = new CapturingProvider();
        NewsService service = new NewsService(fetcher, settings, List.of(provider));

        assertTrue(service.search("   ").isEmpty());

        assertEquals(0, provider.calls);
    }

    @Test
    @DisplayName("the query follows the user's language and country preferences")
    void queryUsesPreferences() {
        settings.load(UserPreferences.defaults().withLanguage("de").withCountry("de"));
        CapturingProvider provider = new CapturingProvider();
        NewsService service = new NewsService(fetcher, settings, List.of(provider));

        service.topHeadlines();

        assertEquals("de", provider.lastQuery.language());
        assertEquals("de", provider.lastQuery.country());
        assertEquals(NewsQuery.DEFAULT_PAGE_SIZE, provider.lastQuery.pageSize());
    }

    @Test
    @DisplayName("cached responses are reused, and refresh forces a refetch")
    void refreshBypassesCache() {
        CapturingProvider provider = new CapturingProvider();
        NewsService service = new NewsService(fetcher, settings, List.of(provider));

        service.topHeadlines();
        service.topHeadlines();
        assertEquals(1, provider.calls, "the second call is served from cache");

        service.refresh();
        service.topHeadlines();
        assertEquals(2, provider.calls, "refresh forces a new request");
    }

    @Test
    @DisplayName("a live provider is named in the summary")
    void liveProviderSummary() {
        CapturingProvider provider = new CapturingProvider();
        NewsService service = new NewsService(fetcher, settings, List.of(provider));

        assertFalse(service.isMockMode());
        assertEquals("Test Wire", service.providerSummary());
    }

    @Test
    @DisplayName("an empty provider list degrades to an empty, honest service")
    void noProviders() {
        NewsService service = new NewsService(fetcher, settings, List.of());

        assertEquals("No news provider", service.providerSummary());
        assertFalse(service.isMockMode());
        assertTrue(service.topHeadlines().isEmpty());
    }

    @Test
    @DisplayName("the UI label is concise while the log summary stays explanatory")
    void sourceLabelIsConcise() {
        NewsService sample = mockService();
        assertEquals("Sample data", sample.sourceLabel());

        NewsService live = new NewsService(fetcher, settings, List.of(new CapturingProvider()));
        assertEquals("Test Wire", live.sourceLabel());
    }

    @Test
    @DisplayName("preferred categories narrow only top headlines")
    void preferredCategoriesFilterTopHeadlines() {
        settings.load(UserPreferences.defaults().withCategories(List.of(NewsCategory.TECHNOLOGY)));
        NewsService service = mockService();

        List<NewsArticle> headlines = service.topHeadlines();

        assertEquals(2, headlines.size());
        assertTrue(headlines.stream().allMatch(article -> article.category() == NewsCategory.TECHNOLOGY));
        assertEquals(2, service.newsByCategory(NewsCategory.SPORTS).size(),
                "explicit category browsing ignores preferred categories");
        assertEquals(1, service.search("database").size(),
                "search covers every section regardless of preferred categories");
    }

    @Test
    @DisplayName("preferred sources narrow only top headlines")
    void preferredSourcesFilterTopHeadlines() {
        settings.load(UserPreferences.defaults().withSources(List.of("Signal Review")));
        NewsService service = mockService();

        List<NewsArticle> headlines = service.topHeadlines();

        assertEquals(3, headlines.size());
        assertTrue(headlines.stream().allMatch(article -> "Signal Review".equals(article.sourceName())));
    }

    @Test
    @DisplayName("category and source preferences combine on top headlines")
    void preferredFiltersCombine() {
        settings.load(UserPreferences.defaults()
                .withCategories(List.of(NewsCategory.TECHNOLOGY))
                .withSources(List.of("Signal Review")));
        NewsService service = mockService();

        List<NewsArticle> headlines = service.topHeadlines();

        assertTrue(headlines.size() <= 2);
        assertTrue(headlines.stream().allMatch(article ->
                article.category() == NewsCategory.TECHNOLOGY
                        && "Signal Review".equals(article.sourceName())));
    }

    @Test
    @DisplayName("preference filtering matches source names case-insensitively")
    void preferredSourceMatchingIsCaseInsensitive() {
        UserPreferences preferences = UserPreferences.defaults().withSources(List.of("signal review"));
        NewsArticle article = NewsArticle.builder()
                .title("Test")
                .articleUrl("https://example.com/test")
                .sourceName("Signal Review")
                .category(NewsCategory.TECHNOLOGY)
                .build();

        assertEquals(List.of(article), NewsService.applyPreferredFilters(List.of(article), preferences));
    }

    @Test
    @DisplayName("curated topics bypass Home preference filters")
    void curatedTopicsBypassPreferenceFilters() {
        settings.load(UserPreferences.defaults().withSources(List.of("Some Other Source")));
        NewsArticle regional = NewsArticle.builder()
                .title("Regional story")
                .articleUrl("https://example.com/regional")
                .sourceName("The Guardian")
                .build();
        CapturingProvider provider = new CapturingProvider(List.of(regional));
        NewsService service = new NewsService(fetcher, settings, List.of(provider));

        assertEquals(List.of(regional), service.newsByTopic("middle-east"));
        assertEquals("middle-east", provider.lastTopic);
        assertTrue(service.topHeadlines().isEmpty(), "Home still applies preferred sources");
    }

    /** Provider double that records the query and counts how often it was asked. */
    private static final class CapturingProvider implements NewsProvider {

        private final List<NewsArticle> topicArticles;
        private int calls;
        private NewsQuery lastQuery;
        private String lastTopic;

        CapturingProvider() {
            this(List.of());
        }

        CapturingProvider(List<NewsArticle> topicArticles) {
            this.topicArticles = topicArticles;
        }

        @Override
        public String name() {
            return "capture";
        }

        @Override
        public String displayName() {
            return "Test Wire";
        }

        @Override
        public boolean isConfigured() {
            return true;
        }

        @Override
        public List<NewsArticle> topHeadlines(NewsQuery query) {
            return answer(query);
        }

        @Override
        public List<NewsArticle> searchNews(String keyword, NewsQuery query) {
            return answer(query);
        }

        @Override
        public List<NewsArticle> newsByCategory(NewsCategory category, NewsQuery query) {
            return answer(query);
        }

        @Override
        public List<NewsArticle> newsByTopic(String topic, NewsQuery query) {
            lastTopic = topic;
            calls++;
            lastQuery = query;
            return topicArticles;
        }

        private List<NewsArticle> answer(NewsQuery query) {
            calls++;
            lastQuery = query;
            return List.of();
        }
    }
}
