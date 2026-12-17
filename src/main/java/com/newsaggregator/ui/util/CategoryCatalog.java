package com.newsaggregator.ui.util;

import com.newsaggregator.factory.NewsCategoryFactory;
import com.newsaggregator.model.NewsCategory;

import java.util.List;
import java.util.Map;

/**
 * Short editorial descriptions for the canonical sections, shared by Discover and Categories.
 *
 * <p>Kept in the UI layer rather than on {@link NewsCategory} because the model stays a pure value
 * object; any unknown custom category gets a neutral description instead of an empty card.</p>
 */
public final class CategoryCatalog {

    private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
            Map.entry("general", "Top stories and breaking developments from every section."),
            Map.entry("world", "International affairs, diplomacy and global events."),
            Map.entry("politics", "Elections, policy and the business of government."),
            Map.entry("business", "Markets, companies, the economy and personal finance."),
            Map.entry("technology", "Software, hardware, AI and the companies building them."),
            Map.entry("science", "Research, discovery, space and the natural world."),
            Map.entry("health", "Medicine, public health, wellbeing and healthcare."),
            Map.entry("sports", "Scores, competitions, transfers and sporting stories."),
            Map.entry("entertainment", "Film, music, television, arts and culture."));

    private CategoryCatalog() {
        // utility
    }

    public static String description(NewsCategory category) {
        if (category == null) {
            return "";
        }
        return DESCRIPTIONS.getOrDefault(category.slug(),
                "Stories from the " + category.displayName() + " section.");
    }

    /**
     * Sections offered by Discover. General is the uncategorised catch-all already represented by
     * "All" on the dashboard, so Discover keeps the eight focused sections.
     */
    public static List<NewsCategory> discoverSections() {
        return NewsCategoryFactory.all().stream()
                .filter(category -> !category.isGeneral())
                .toList();
    }
}
