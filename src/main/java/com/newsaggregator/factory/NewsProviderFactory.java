package com.newsaggregator.factory;

import com.newsaggregator.api.NewsApiClient;
import com.newsaggregator.api.provider.GNewsProvider;
import com.newsaggregator.api.provider.GuardianNewsProvider;
import com.newsaggregator.api.provider.MockNewsProvider;
import com.newsaggregator.config.ApiKeys;
import com.newsaggregator.domain.NewsProvider;

import java.util.ArrayList;
import java.util.List;

/**
 * Chooses which providers the application runs with.
 *
 * <p>The rule is simple and deliberate: live providers that have credentials, in priority order;
 * if there are none, sample data. The mock provider is never mixed into a live feed, because
 * blending fiction into real news would be indistinguishable to the reader.</p>
 */
public final class NewsProviderFactory {

    private NewsProviderFactory() {
        // static factory
    }

    /** Providers for the supplied credentials, using the production HTTP client. */
    public static List<NewsProvider> create(ApiKeys keys) {
        return create(keys, NewsApiClient.defaultClient());
    }

    /**
     * Providers for the supplied credentials and client.
     *
     * @return a non-empty immutable list; {@link MockNewsProvider} when no key is available
     */
    public static List<NewsProvider> create(ApiKeys keys, NewsApiClient client) {
        ApiKeys resolved = keys == null ? ApiKeys.none() : keys;
        List<NewsProvider> providers = new ArrayList<>(2);

        resolved.gnews().ifPresent(key -> providers.add(new GNewsProvider(client, key)));
        resolved.guardian().ifPresent(key -> providers.add(new GuardianNewsProvider(client, key)));

        if (providers.isEmpty()) {
            providers.add(new MockNewsProvider());
        }
        return List.copyOf(providers);
    }

    /** The offline provider, always valid. */
    public static NewsProvider mock() {
        return new MockNewsProvider();
    }
}
