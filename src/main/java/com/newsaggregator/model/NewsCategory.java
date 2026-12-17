package com.newsaggregator.model;

import java.util.Locale;

/**
 * A section of the news, as the application understands it.
 *
 * <p>This is the canonical vocabulary: providers are normalised into these values by
 * {@code NewsCategoryFactory}, which is also responsible for creating categories the catalogue
 * does not contain yet. Keeping the catalogue here means a default category can exist without
 * the model depending on the factory package.</p>
 */
public record NewsCategory(String id, String slug, String displayName) {

    public static final NewsCategory GENERAL = new NewsCategory("general", "general", "General");
    public static final NewsCategory WORLD = new NewsCategory("world", "world", "World");
    public static final NewsCategory POLITICS = new NewsCategory("politics", "politics", "Politics");
    public static final NewsCategory BUSINESS = new NewsCategory("business", "business", "Business");
    public static final NewsCategory TECHNOLOGY = new NewsCategory("technology", "technology", "Technology");
    public static final NewsCategory SCIENCE = new NewsCategory("science", "science", "Science");
    public static final NewsCategory HEALTH = new NewsCategory("health", "health", "Health");
    public static final NewsCategory SPORTS = new NewsCategory("sports", "sports", "Sports");
    public static final NewsCategory ENTERTAINMENT =
            new NewsCategory("entertainment", "entertainment", "Entertainment");

    public NewsCategory {
        id = requireText(id, "id");
        slug = requireText(slug, "slug").toLowerCase(Locale.ROOT);
        displayName = requireText(displayName, "displayName");
    }

    public boolean isGeneral() {
        return GENERAL.slug.equals(slug);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("NewsCategory." + field + " must not be blank");
        }
        return value.trim();
    }

    @Override
    public String toString() {
        return displayName;
    }
}
