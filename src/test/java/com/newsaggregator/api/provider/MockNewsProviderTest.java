package com.newsaggregator.api.provider;

import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MockNewsProviderTest {

    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");

    private MockNewsProvider provider;

    @BeforeEach
    void setUp() {
        provider = new MockNewsProvider(Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("sample data needs no credentials and no network")
    void alwaysConfigured() {
        assertEquals("mock", provider.name());
        assertEquals("Sample data", provider.displayName());
        assertTrue(provider.isConfigured());
    }

    @Test
    @DisplayName("the bundled catalogue is returned newest first")
    void returnsBundledArticles() {
        List<NewsArticle> articles = provider.topHeadlines(new NewsQuery("en", "us", 1, 100));

        assertEquals(18, articles.size());
        assertEquals("Small manufacturers report fastest growth in three years",
                articles.get(0).title(), "one hour old is the newest entry");
        assertEquals(NOW.minusSeconds(3600), articles.get(0).publishedAt());

        for (int i = 1; i < articles.size(); i++) {
            assertFalse(articles.get(i).publishedAt().isAfter(articles.get(i - 1).publishedAt()));
        }
    }

    @Test
    @DisplayName("every article has a unique canonical key")
    void canonicalKeysAreUnique() {
        Set<String> keys = provider.topHeadlines(new NewsQuery("en", "us", 1, 100)).stream()
                .map(NewsArticle::canonicalKey)
                .collect(Collectors.toSet());

        assertEquals(18, keys.size());
    }

    @Test
    @DisplayName("category filtering returns only that category")
    void filtersByCategory() {
        List<NewsArticle> technology = provider.newsByCategory(
                NewsCategory.TECHNOLOGY, new NewsQuery("en", "us", 1, 100));

        assertEquals(2, technology.size());
        assertTrue(technology.stream().allMatch(article -> article.category().equals(NewsCategory.TECHNOLOGY)));

        List<NewsArticle> general = provider.newsByCategory(null, new NewsQuery("en", "us", 1, 100));
        assertEquals(2, general.size());
        assertTrue(general.stream().allMatch(article -> article.category().isGeneral()));
    }

    @Test
    @DisplayName("search matches title, description and source, case-insensitively")
    void searchesEverywhere() {
        assertEquals(1, provider.searchNews("DATABASE", NewsQuery.defaults()).size());
        assertEquals(1, provider.searchNews("touchline", NewsQuery.defaults()).size(),
                "source name is searchable");
        assertEquals(1, provider.searchNews("machinery", NewsQuery.defaults()).size(),
                "description is searchable");
    }

    @Test
    @DisplayName("all search terms must match")
    void requiresAllTerms() {
        assertEquals(1, provider.searchNews("free bus", NewsQuery.defaults()).size());
        assertTrue(provider.searchNews("free telescope", NewsQuery.defaults()).isEmpty());
    }

    @Test
    @DisplayName("a blank search returns nothing instead of everything")
    void blankSearchReturnsNothing() {
        assertTrue(provider.searchNews("   ", NewsQuery.defaults()).isEmpty());
        assertTrue(provider.searchNews(null, NewsQuery.defaults()).isEmpty());
    }

    @Test
    @DisplayName("pagination slices the filtered list without overlap")
    void paginates() {
        List<NewsArticle> first = provider.topHeadlines(new NewsQuery("en", "us", 1, 5));
        List<NewsArticle> second = provider.topHeadlines(new NewsQuery("en", "us", 2, 5));

        assertEquals(5, first.size());
        assertEquals(5, second.size());
        assertNotEquals(first.get(0).canonicalKey(), second.get(0).canonicalKey());
        assertTrue(first.stream().noneMatch(article -> second.contains(article)));

        List<NewsArticle> beyond = provider.topHeadlines(new NewsQuery("en", "us", 9, 5));
        assertTrue(beyond.isEmpty());
    }

    @Test
    @DisplayName("a caller-supplied list is used verbatim, which keeps tests deterministic")
    void acceptsExplicitArticles() {
        NewsArticle article = NewsArticle.builder()
                .title("Only story")
                .articleUrl("https://example.com/only")
                .build();
        MockNewsProvider single = new MockNewsProvider(Clock.fixed(NOW, ZoneOffset.UTC), List.of(article));

        assertEquals(List.of(article), single.topHeadlines(NewsQuery.defaults()));
        assertEquals(1, single.newsByCategory(NewsCategory.GENERAL, NewsQuery.defaults()).size());
    }
}
