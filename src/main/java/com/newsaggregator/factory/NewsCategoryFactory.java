package com.newsaggregator.factory;

import com.newsaggregator.model.NewsCategory;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Turns whatever a provider calls a category into the application's canonical vocabulary.
 *
 * <p>This is the factory the mappers call, and it exists because the inputs are hostile:
 * GNews sends {@code "general"}, {@code "technology"} and free text; The Guardian sends section
 * ids such as {@code "uk-news"} and {@code "science"}; the UI sends whatever the user clicked.
 * Everything lands on a {@link NewsCategory} constant, and anything unknown is reported as
 * {@link NewsCategory#GENERAL} rather than dropping the article.</p>
 *
 * <p>Implemented as static factory methods on a final class — deliberately, to avoid introducing
 * a third singleton just to hold an immutable catalogue.</p>
 */
public final class NewsCategoryFactory {

    private static final List<NewsCategory> KNOWN = List.of(
            NewsCategory.GENERAL,
            NewsCategory.WORLD,
            NewsCategory.POLITICS,
            NewsCategory.BUSINESS,
            NewsCategory.TECHNOLOGY,
            NewsCategory.SCIENCE,
            NewsCategory.HEALTH,
            NewsCategory.SPORTS,
            NewsCategory.ENTERTAINMENT);

    /** Aliases that the providers and the UI actually emit, mapped onto catalogue slugs. */
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("top", "general"),
            Map.entry("headlines", "general"),
            Map.entry("latest", "general"),
            Map.entry("breaking-news", "general"),
            Map.entry("world-news", "world"),
            Map.entry("international", "world"),
            Map.entry("global", "world"),
            Map.entry("uk-news", "world"),
            Map.entry("us-news", "world"),
            Map.entry("australia-news", "world"),
            Map.entry("tech", "technology"),
            Map.entry("gadgets", "technology"),
            Map.entry("finance", "business"),
            Map.entry("money", "business"),
            Map.entry("markets", "business"),
            Map.entry("economy", "business"),
            Map.entry("medical", "health"),
            Map.entry("wellness", "health"),
            Map.entry("sport", "sports"),
            Map.entry("football", "sports"),
            Map.entry("soccer", "sports"),
            Map.entry("culture", "entertainment"),
            Map.entry("film", "entertainment"),
            Map.entry("music", "entertainment"),
            Map.entry("tv-and-radio", "entertainment"),
            Map.entry("science-and-tech", "science"));

    private static final Map<String, NewsCategory> BY_SLUG = KNOWN.stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(NewsCategory::slug, c -> c));

    private NewsCategoryFactory() {
        // static factory
    }

    /** The catalogue, in the order it should appear in navigation. */
    public static List<NewsCategory> all() {
        return KNOWN;
    }

    /** Resolves a known category, or empty when the input is not part of the vocabulary. */
    public static Optional<NewsCategory> find(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String slug = slugify(raw);
        if (slug.isEmpty()) {
            return Optional.empty();
        }
        NewsCategory direct = BY_SLUG.get(slug);
        if (direct != null) {
            return Optional.of(direct);
        }
        String aliased = ALIASES.get(slug);
        return aliased == null ? Optional.empty() : Optional.ofNullable(BY_SLUG.get(aliased));
    }

    /** Resolves a category, falling back to {@link NewsCategory#GENERAL}. */
    public static NewsCategory resolve(String raw) {
        return resolve(raw, NewsCategory.GENERAL);
    }

    /** Resolves a category, falling back to the supplied category. */
    public static NewsCategory resolve(String raw, NewsCategory fallback) {
        return find(raw).orElseGet(() -> fallback == null ? NewsCategory.GENERAL : fallback);
    }

    /**
     * Creates a category the catalogue does not contain yet, e.g. a provider-specific section.
     * An input that slugifies onto a known category returns the canonical instance instead of a
     * duplicate, so {@code custom("Technology")} and {@code resolve("tech")} agree.
     */
    public static NewsCategory custom(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Category display name must not be blank");
        }
        String slug = slugify(displayName);
        if (slug.isEmpty()) {
            throw new IllegalArgumentException("Category display name has no usable characters: '"
                    + displayName + "'");
        }
        return find(slug).orElseGet(() -> new NewsCategory(slug, slug, displayName.trim()));
    }

    /** Lower-case, hyphen-separated form used for slugs, aliases and cache keys. */
    public static String slugify(String raw) {
        if (raw == null) {
            return "";
        }
        String slug = raw.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-");
        return slug.replaceAll("^-+|-+$", "");
    }
}
