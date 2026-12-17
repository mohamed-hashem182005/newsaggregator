package com.newsaggregator.factory;

import com.newsaggregator.api.NewsApiClient;
import com.newsaggregator.api.provider.GNewsProvider;
import com.newsaggregator.api.provider.GuardianNewsProvider;
import com.newsaggregator.api.provider.MockNewsProvider;
import com.newsaggregator.config.ApiKeys;
import com.newsaggregator.domain.NewsProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewsProviderFactoryTest {

    private static final NewsApiClient CLIENT =
            NewsApiClient.builder(request -> com.newsaggregator.api.ApiResponse.of(200, "{}"))
                    .sleeper(duration -> { })
                    .build();

    @Test
    @DisplayName("no credentials selects sample data, never an error")
    void noKeysUseMock() {
        List<NewsProvider> providers = NewsProviderFactory.create(ApiKeys.none(), CLIENT);

        assertEquals(1, providers.size());
        assertInstanceOf(MockNewsProvider.class, providers.get(0));
        assertTrue(providers.get(0).isConfigured());
    }

    @Test
    @DisplayName("null credentials are treated as no credentials")
    void nullKeysUseMock() {
        List<NewsProvider> providers = NewsProviderFactory.create(null, CLIENT);

        assertEquals(1, providers.size());
        assertInstanceOf(MockNewsProvider.class, providers.get(0));
    }

    @Test
    @DisplayName("a GNews key configures exactly one live provider")
    void gnewsOnly() {
        List<NewsProvider> providers = NewsProviderFactory.create(
                ApiKeys.of("gnews-key", null), CLIENT);

        assertEquals(1, providers.size());
        assertInstanceOf(GNewsProvider.class, providers.get(0));
        assertEquals("GNews", providers.get(0).displayName());
    }

    @Test
    @DisplayName("a Guardian key configures exactly one live provider")
    void guardianOnly() {
        List<NewsProvider> providers = NewsProviderFactory.create(
                ApiKeys.of(null, "guardian-key"), CLIENT);

        assertEquals(1, providers.size());
        assertInstanceOf(GuardianNewsProvider.class, providers.get(0));
        assertEquals("The Guardian", providers.get(0).displayName());
    }

    @Test
    @DisplayName("both keys give both providers, GNews first")
    void bothKeys() {
        List<NewsProvider> providers = NewsProviderFactory.create(
                ApiKeys.of("gnews-key", "guardian-key"), CLIENT);

        assertEquals(2, providers.size());
        assertInstanceOf(GNewsProvider.class, providers.get(0));
        assertInstanceOf(GuardianNewsProvider.class, providers.get(1));
    }

    @Test
    @DisplayName("sample data is never mixed into a live feed")
    void mockIsNotBlendedIntoLiveFeeds() {
        List<NewsProvider> providers = NewsProviderFactory.create(
                ApiKeys.of("gnews-key", "guardian-key"), CLIENT);

        assertTrue(providers.stream().noneMatch(MockNewsProvider.class::isInstance));
    }

    @Test
    @DisplayName("the offline provider is available directly")
    void mockFactory() {
        NewsProvider mock = NewsProviderFactory.mock();

        assertInstanceOf(MockNewsProvider.class, mock);
        assertTrue(mock.isConfigured());
    }
}
