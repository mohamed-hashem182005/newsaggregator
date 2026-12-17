package com.newsaggregator.api.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.newsaggregator.domain.NewsProvider;
import com.newsaggregator.domain.NewsQuery;
import com.newsaggregator.factory.NewsCategoryFactory;
import com.newsaggregator.model.ContentType;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.util.Json;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Deterministic sample data, always available.
 *
 * <p>This is what makes {@code mvn clean javafx:run} work on a fresh checkout with no credentials
 * and no network. It is a real {@link NewsProvider}, not a special case in the UI, so every screen
 * exercises the same code path as with a live provider.</p>
 *
 * <p>The articles are explicitly fictional and link to {@code example.com}; nothing here claims to
 * be reporting. Dates are relative to a {@link Clock} so the demo always looks current while tests
 * stay deterministic.</p>
 */
public final class MockNewsProvider implements NewsProvider {

    public static final String NAME = "mock";
    public static final String DISPLAY_NAME = "Sample data";

    private static final String RESOURCE = "/mock/articles.json";

    private final Clock clock;
    private final List<NewsArticle> articles;

    public MockNewsProvider() {
        this(Clock.systemUTC());
    }

    public MockNewsProvider(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.articles = load(readBundledArticles());
    }

    /** For tests that need to control the exact article set. */
    public MockNewsProvider(Clock clock, List<NewsArticle> articles) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.articles = List.copyOf(articles);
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
        return true;
    }

    @Override
    public List<NewsArticle> topHeadlines(NewsQuery query) {
        return page(sorted(articles), query);
    }

    @Override
    public List<NewsArticle> searchNews(String keyword, NewsQuery query) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        List<String> terms = List.of(keyword.trim().toLowerCase(Locale.ROOT).split("\\s+"));
        List<NewsArticle> matches = sorted(articles).stream()
                .filter(article -> matchesAll(article, terms))
                .toList();
        return page(matches, query);
    }

    @Override
    public List<NewsArticle> newsByCategory(NewsCategory category, NewsQuery query) {
        NewsCategory resolved = category == null ? NewsCategory.GENERAL : category;
        List<NewsArticle> matches = sorted(articles).stream()
                .filter(article -> article.category().slug().equals(resolved.slug()))
                .toList();
        return page(matches, query);
    }

    private List<NewsArticle> sorted(List<NewsArticle> source) {
        List<NewsArticle> copy = new ArrayList<>(source);
        copy.sort(Comparator.comparing(NewsArticle::publishedAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return List.copyOf(copy);
    }

    private static boolean matchesAll(NewsArticle article, List<String> terms) {
        String haystack = String.join(" ",
                article.title(),
                article.description() == null ? "" : article.description(),
                article.displaySource(),
                article.category().displayName(),
                article.author() == null ? "" : article.author())
                .toLowerCase(Locale.ROOT);
        return terms.stream().allMatch(haystack::contains);
    }

    private static List<NewsArticle> page(List<NewsArticle> source, NewsQuery query) {
        int from = Math.min((query.page() - 1) * query.pageSize(), source.size());
        int to = Math.min(from + query.pageSize(), source.size());
        return source.subList(from, to);
    }

    private List<NewsArticle> load(List<MockArticle> raw) {
        List<NewsArticle> mapped = new ArrayList<>(raw.size());
        for (MockArticle item : raw) {
            Instant publishedAt = clock.instant().minusSeconds(item.hoursAgo() * 3600L);
            NewsCategory category = NewsCategoryFactory.resolve(item.category());
            mapped.add(NewsArticle.builder()
                    .title(item.title())
                    .articleUrl(articleUrl(item.title()))
                    .description(item.description())
                    .imageUrl(item.imageUrl())
                    .sourceName(item.sourceName())
                    .author(item.author())
                    .publishedAt(publishedAt)
                    .category(category)
                    .language("en")
                    .contentType(ContentType.fromProviderType(item.contentType()))
                    .build());
        }
        return List.copyOf(mapped);
    }

    private static String articleUrl(String title) {
        return "https://example.com/sample/" + NewsCategoryFactory.slugify(title);
    }

    private static List<MockArticle> readBundledArticles() {
        try (InputStream in = MockNewsProvider.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Bundled mock data is missing: " + RESOURCE);
            }
            return Json.mapper().readValue(in, new TypeReference<List<MockArticle>>() { });
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read bundled mock data: " + RESOURCE, ex);
        }
    }

    /**
     * One row of {@code /mock/articles.json}.
     *
     * @param hoursAgo how old the article should appear, so the demo never looks stale
     */
    record MockArticle(
            String title,
            String description,
            String category,
            String contentType,
            String sourceName,
            String author,
            String imageUrl,
            int hoursAgo) {
    }
}
