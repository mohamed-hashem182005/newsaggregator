package com.newsaggregator.singleton;

import com.newsaggregator.domain.NewsProvider;
import com.newsaggregator.domain.NewsProviderException;
import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The application's single entry point for getting news.
 *
 * <p>Everything a screen needs — headlines, a category feed, a search — goes through here. The
 * class owns the three concerns that must not be duplicated per screen:</p>
 *
 * <ol>
 *   <li><b>Merging.</b> Every configured provider is asked; one failing provider does not blank
 *       the screen if another answers.</li>
 *   <li><b>De-duplication.</b> The same story from two providers collapses onto one article via
 *       {@link NewsArticle#canonicalKey()}, keeping the freshest version.</li>
 *   <li><b>Caching.</b> Responses are cached briefly so switching categories back and forth does
 *       not burn the daily request quota. {@link #invalidate()} backs the Refresh button.</li>
 * </ol>
 *
 * <p>Providers are registered once at startup by the composition root; controllers never see
 * them. This class has no JavaFX dependency, so it can be called from a background task.</p>
 */
public final class NewsDataFetcher {

    private static final Logger LOG = LoggerFactory.getLogger(NewsDataFetcher.class);
    private static final Duration DEFAULT_CACHE_TTL = Duration.ofMinutes(10);
    private static final NewsDataFetcher INSTANCE = new NewsDataFetcher();

    /** Newest first; articles without a date sort last rather than jumping to the top. */
    private static final Comparator<NewsArticle> NEWEST_FIRST = Comparator
            .comparing(NewsArticle::publishedAt,
                    Comparator.nullsLast(Comparator.<Instant>reverseOrder()))
            .thenComparing(NewsArticle::title, String.CASE_INSENSITIVE_ORDER);

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    private volatile List<NewsProvider> providers = List.of();
    private volatile Duration cacheTtl = DEFAULT_CACHE_TTL;

    private NewsDataFetcher() {
        // singleton
    }

    public static NewsDataFetcher getInstance() {
        return INSTANCE;
    }

    /**
     * Installs the providers that are actually usable. Unconfigured providers (missing API key)
     * are skipped with a log line instead of failing every request.
     */
    public void registerProviders(Collection<NewsProvider> candidates) {
        List<NewsProvider> usable = new ArrayList<>();
        if (candidates != null) {
            for (NewsProvider provider : candidates) {
                if (provider == null) {
                    continue;
                }
                if (provider.isConfigured()) {
                    usable.add(provider);
                } else {
                    LOG.info("News provider '{}' is not configured and will be skipped", provider.name());
                }
            }
        }
        providers = List.copyOf(usable);
        cache.clear();
        LOG.info("Registered {} usable news provider(s)", providers.size());
    }

    public List<NewsProvider> providers() {
        return providers;
    }

    /** Cache lifetime for provider responses; used by tests to force a refetch. */
    public void setCacheTtl(Duration ttl) {
        cacheTtl = Objects.requireNonNull(ttl, "ttl");
        cache.clear();
    }

    public List<NewsArticle> topHeadlines(NewsQuery query) {
        Objects.requireNonNull(query, "query");
        return load("headlines:" + query.cacheKey(), provider -> provider.topHeadlines(query));
    }

    public List<NewsArticle> newsByCategory(NewsCategory category, NewsQuery query) {
        Objects.requireNonNull(query, "query");
        NewsCategory resolved = category == null ? NewsCategory.GENERAL : category;
        return load("category:" + resolved.slug() + ':' + query.cacheKey(),
                provider -> provider.newsByCategory(resolved, query));
    }

    /**
     * Provider-defined topic feed, such as a curated regional tag. Providers without topic
     * support contribute nothing, so a mixed feed simply gathers what each source offers.
     */
    public List<NewsArticle> newsByTopic(String topic, NewsQuery query) {
        Objects.requireNonNull(query, "query");
        if (topic == null || topic.isBlank()) {
            return List.of();
        }
        String normalised = topic.trim().toLowerCase(Locale.ROOT);
        return load("topic:" + normalised + ':' + query.cacheKey(),
                provider -> provider.newsByTopic(normalised, query));
    }

    /**
     * Returns an empty list for a blank keyword without contacting a provider — an empty search
     * would otherwise cost a request from the daily quota for a guaranteed-empty result.
     */
    public List<NewsArticle> searchNews(String keyword, NewsQuery query) {
        Objects.requireNonNull(query, "query");
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        String normalised = keyword.trim();
        return load("search:" + normalised.toLowerCase(Locale.ROOT) + ':' + query.cacheKey(),
                provider -> provider.searchNews(normalised, query));
    }

    /** Drops every cached response, forcing the next call to hit the network. */
    public void invalidate() {
        cache.clear();
    }

    private List<NewsArticle> load(String key, Function<NewsProvider, List<NewsArticle>> request) {
        Instant now = Instant.now();
        CacheEntry cached = cache.get(key);
        if (cached != null && !cached.isExpired(now)) {
            return cached.articles();
        }

        List<NewsProvider> active = providers;
        if (active.isEmpty()) {
            LOG.debug("No configured news provider; returning no articles for {}", key);
            return List.of();
        }

        List<NewsArticle> collected = new ArrayList<>();
        NewsProviderException firstFailure = null;

        for (NewsProvider provider : active) {
            try {
                List<NewsArticle> batch = request.apply(provider);
                if (batch != null) {
                    collected.addAll(batch);
                }
            } catch (NewsProviderException ex) {
                LOG.warn("Provider '{}' failed: {}", provider.name(), ex.getMessage());
                if (firstFailure == null) {
                    firstFailure = ex;
                }
            } catch (RuntimeException ex) {
                LOG.warn("Provider '{}' failed unexpectedly", provider.name(), ex);
                if (firstFailure == null) {
                    firstFailure = new NewsProviderException(provider.name(),
                            NewsProviderException.Reason.UNKNOWN, "Unexpected provider failure", ex);
                }
            }
        }

        // Only surface the failure when there is nothing at all to show.
        if (collected.isEmpty() && firstFailure != null) {
            throw firstFailure;
        }

        List<NewsArticle> merged = List.copyOf(merge(collected));
        cache.put(key, new CacheEntry(merged, now.plus(cacheTtl)));
        return merged;
    }

    /**
     * Collapses duplicates and sorts newest first.
     *
     * <p>When two providers carry the same story the freshest timestamp wins; if neither has a
     * date, the version with an image is preferred so cards look complete.</p>
     */
    static List<NewsArticle> merge(Collection<NewsArticle> articles) {
        Map<String, NewsArticle> byKey = new LinkedHashMap<>();
        for (NewsArticle article : articles) {
            if (article == null) {
                continue;
            }
            byKey.merge(article.canonicalKey(), article, NewsDataFetcher::richer);
        }
        List<NewsArticle> merged = new ArrayList<>(byKey.values());
        merged.sort(NEWEST_FIRST);
        return merged;
    }

    private static NewsArticle richer(NewsArticle existing, NewsArticle candidate) {
        Instant existingTime = existing.publishedAt();
        Instant candidateTime = candidate.publishedAt();

        if (existingTime == null && candidateTime != null) {
            return candidate;
        }
        if (existingTime != null && candidateTime == null) {
            return existing;
        }
        if (existingTime != null && !existingTime.equals(candidateTime)) {
            return candidateTime.isAfter(existingTime) ? candidate : existing;
        }
        if (existing.hasImage() != candidate.hasImage()) {
            return candidate.hasImage() ? candidate : existing;
        }
        return existing;
    }

    /** Restores pristine state between tests. Package-private on purpose. */
    static void resetForTests() {
        INSTANCE.cache.clear();
        INSTANCE.providers = List.of();
        INSTANCE.cacheTtl = DEFAULT_CACHE_TTL;
    }

    private record CacheEntry(List<NewsArticle> articles, Instant expiresAt) {
        boolean isExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
