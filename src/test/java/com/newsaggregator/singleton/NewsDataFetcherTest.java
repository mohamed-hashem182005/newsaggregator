package com.newsaggregator.singleton;

import com.newsaggregator.domain.NewsProvider;
import com.newsaggregator.domain.NewsProviderException;
import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewsDataFetcherTest {

    private static final Instant NOON = Instant.parse("2026-12-12T12:00:00Z");
    private static final Instant EARLIER = Instant.parse("2026-12-12T08:00:00Z");

    private NewsDataFetcher fetcher;

    @BeforeEach
    void setUp() {
        NewsDataFetcher.resetForTests();
        fetcher = NewsDataFetcher.getInstance();
    }

    private static NewsArticle article(String title, String url, Instant publishedAt) {
        return NewsArticle.builder()
                .title(title)
                .articleUrl(url)
                .publishedAt(publishedAt)
                .build();
    }

    @Test
    @DisplayName("getInstance always returns the same fetcher")
    void singletonIdentity() {
        assertSame(fetcher, NewsDataFetcher.getInstance());
    }

    @Test
    @DisplayName("with no providers the fetcher returns nothing instead of failing")
    void noProviders() {
        assertTrue(fetcher.topHeadlines(NewsQuery.defaults()).isEmpty());
        assertTrue(fetcher.searchNews("election", NewsQuery.defaults()).isEmpty());
    }

    @Test
    @DisplayName("the same story from two providers is returned once")
    void deduplicatesAcrossProviders() {
        FakeProvider first = FakeProvider.returning("a",
                article("Rates held", "https://example.com/rates?utm_source=a", NOON));
        FakeProvider second = FakeProvider.returning("b",
                article("Rates held steady", "http://www.example.com/rates/", EARLIER));
        fetcher.registerProviders(List.of(first, second));

        List<NewsArticle> result = fetcher.topHeadlines(NewsQuery.defaults());

        assertEquals(1, result.size());
        assertEquals("Rates held", result.get(0).title(), "the freshest version wins");
    }

    @Test
    @DisplayName("results are newest first and undated articles last")
    void sortsNewestFirst() {
        FakeProvider provider = FakeProvider.returning("a",
                article("Undated", "https://example.com/3", null),
                article("Older", "https://example.com/2", EARLIER),
                article("Newer", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));

        List<NewsArticle> result = fetcher.topHeadlines(NewsQuery.defaults());

        assertEquals(List.of("Newer", "Older", "Undated"),
                result.stream().map(NewsArticle::title).toList());
    }

    @Test
    @DisplayName("a repeated request is served from cache")
    void cachesResponses() {
        FakeProvider provider = FakeProvider.returning("a",
                article("One", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));

        fetcher.topHeadlines(NewsQuery.defaults());
        fetcher.topHeadlines(NewsQuery.defaults());

        assertEquals(1, provider.calls());
    }

    @Test
    @DisplayName("different queries are cached separately")
    void cacheIsPerQuery() {
        FakeProvider provider = FakeProvider.returning("a",
                article("One", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));

        fetcher.topHeadlines(NewsQuery.defaults());
        fetcher.topHeadlines(NewsQuery.defaults().withCountry("gb"));

        assertEquals(2, provider.calls());
    }

    @Test
    @DisplayName("invalidate forces the next call to hit the provider")
    void invalidateRefetches() {
        FakeProvider provider = FakeProvider.returning("a",
                article("One", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));

        fetcher.topHeadlines(NewsQuery.defaults());
        fetcher.invalidate();
        fetcher.topHeadlines(NewsQuery.defaults());

        assertEquals(2, provider.calls());
    }

    @Test
    @DisplayName("an expired cache entry is refetched")
    void expiredCacheRefetches() {
        FakeProvider provider = FakeProvider.returning("a",
                article("One", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));
        fetcher.setCacheTtl(Duration.ZERO);

        fetcher.topHeadlines(NewsQuery.defaults());
        fetcher.topHeadlines(NewsQuery.defaults());

        assertEquals(2, provider.calls());
    }

    @Test
    @DisplayName("one failing provider does not blank out the working one")
    void failureIsToleratedWhenAnotherProviderAnswers() {
        FakeProvider broken = FakeProvider.failing("broken",
                new NewsProviderException("broken", NewsProviderException.Reason.NETWORK, "offline"));
        FakeProvider healthy = FakeProvider.returning("healthy",
                article("Still here", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(broken, healthy));

        List<NewsArticle> result = fetcher.topHeadlines(NewsQuery.defaults());

        assertEquals(1, result.size());
        assertEquals("Still here", result.get(0).title());
    }

    @Test
    @DisplayName("when every provider fails the error reaches the caller")
    void allProvidersFailingPropagates() {
        FakeProvider broken = FakeProvider.failing("broken",
                new NewsProviderException("broken", NewsProviderException.Reason.QUOTA_EXCEEDED, "quota"));
        FakeProvider alsoBroken = FakeProvider.failing("also-broken",
                new NewsProviderException("also-broken", NewsProviderException.Reason.TIMEOUT, "timeout"));
        fetcher.registerProviders(List.of(broken, alsoBroken));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> fetcher.topHeadlines(NewsQuery.defaults()));

        assertEquals("broken", error.providerName(), "the first failure is reported");
    }

    @Test
    @DisplayName("a failing provider's error is not cached")
    void failuresAreNotCached() {
        FakeProvider broken = FakeProvider.failing("broken",
                new NewsProviderException("broken", NewsProviderException.Reason.NETWORK, "offline"));
        fetcher.registerProviders(List.of(broken));

        assertThrows(NewsProviderException.class, () -> fetcher.topHeadlines(NewsQuery.defaults()));
        assertThrows(NewsProviderException.class, () -> fetcher.topHeadlines(NewsQuery.defaults()));

        assertEquals(2, broken.calls());
    }

    @Test
    @DisplayName("unconfigured providers are skipped at registration")
    void skipsUnconfiguredProviders() {
        FakeProvider unconfigured = new FakeProvider("no-key", false, List.of(), null);

        fetcher.registerProviders(List.of(unconfigured));

        assertTrue(fetcher.providers().isEmpty());
        assertTrue(fetcher.topHeadlines(NewsQuery.defaults()).isEmpty());
        assertEquals(0, unconfigured.calls());
    }

    @Test
    @DisplayName("a blank keyword never costs a request")
    void blankSearchDoesNotCallProvider() {
        FakeProvider provider = FakeProvider.returning("a",
                article("One", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));

        assertTrue(fetcher.searchNews("   ", NewsQuery.defaults()).isEmpty());
        assertTrue(fetcher.searchNews(null, NewsQuery.defaults()).isEmpty());

        assertEquals(0, provider.calls());
    }

    @Test
    @DisplayName("search is case-insensitive for caching purposes")
    void searchCacheIgnoresKeywordCase() {
        FakeProvider provider = FakeProvider.returning("a",
                article("One", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));

        fetcher.searchNews("AI", NewsQuery.defaults());
        fetcher.searchNews("ai", NewsQuery.defaults());

        assertEquals(1, provider.calls());
    }

    @Test
    @DisplayName("category requests carry the resolved category")
    void categoryRequestsAreSeparate() {
        FakeProvider provider = FakeProvider.returning("a",
                article("One", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));

        fetcher.newsByCategory(NewsCategory.SCIENCE, NewsQuery.defaults());

        assertEquals(NewsCategory.SCIENCE, provider.lastCategory);

        fetcher.newsByCategory(null, NewsQuery.defaults());

        assertEquals(2, provider.calls());
        assertEquals(NewsCategory.GENERAL, provider.lastCategory);
    }

    @Test
    @DisplayName("topic requests are normalised, cached, and blank topics never reach a provider")
    void topicRequests() {
        FakeProvider provider = FakeProvider.returning("a",
                article("Regional story", "https://example.com/1", NOON));
        fetcher.registerProviders(List.of(provider));

        assertTrue(fetcher.newsByTopic("  ", NewsQuery.defaults()).isEmpty());
        assertEquals(0, provider.calls());

        fetcher.newsByTopic("Middle-East", NewsQuery.defaults());
        fetcher.newsByTopic("middle-east", NewsQuery.defaults());

        assertEquals("middle-east", provider.lastTopic);
        assertEquals(1, provider.calls());
    }

    @Test
    @DisplayName("merge keeps the article with an image when neither has a date")
    void mergePrefersImageWithoutDates() {
        NewsArticle plain = article("Story", "https://example.com/story", null);
        NewsArticle withImage = NewsArticle.builder()
                .title("Story")
                .articleUrl("https://example.com/story")
                .imageUrl("https://example.com/story.jpg")
                .build();

        List<NewsArticle> merged = NewsDataFetcher.merge(List.of(plain, withImage));

        assertEquals(1, merged.size());
        assertTrue(merged.get(0).hasImage());
    }

    /** Provider double: counts calls, can fail, and remembers what it was asked for. */
    private static final class FakeProvider implements NewsProvider {

        private final String name;
        private final boolean configured;
        private final List<NewsArticle> articles;
        private final NewsProviderException failure;
        private NewsCategory lastCategory;
        private String lastTopic;
        private int calls;

        FakeProvider(String name, boolean configured, List<NewsArticle> articles,
                     NewsProviderException failure) {
            this.name = name;
            this.configured = configured;
            this.articles = articles;
            this.failure = failure;
        }

        static FakeProvider returning(String name, NewsArticle... articles) {
            return new FakeProvider(name, true, List.of(articles), null);
        }

        static FakeProvider failing(String name, NewsProviderException failure) {
            return new FakeProvider(name, true, List.of(), failure);
        }

        int calls() {
            return calls;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public String displayName() {
            return name;
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public List<NewsArticle> topHeadlines(NewsQuery query) {
            return answer();
        }

        @Override
        public List<NewsArticle> searchNews(String keyword, NewsQuery query) {
            return answer();
        }

        @Override
        public List<NewsArticle> newsByCategory(NewsCategory category, NewsQuery query) {
            lastCategory = category;
            return answer();
        }

        @Override
        public List<NewsArticle> newsByTopic(String topic, NewsQuery query) {
            lastTopic = topic;
            return answer();
        }

        private List<NewsArticle> answer() {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return articles;
        }
    }
}
