package com.newsaggregator.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.newsaggregator.model.ContentType;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.util.UrlNormalizer;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Maps The Guardian's {@code {"response":{"results":[...]}}} payload.
 *
 * <p>Guardian results carry a section, a content type and an author, so all three are preserved.
 * Sections are translated with Guardian's own vocabulary ({@code society}, {@code sport},
 * {@code culture}) rather than through the generic category aliases, because those words mean
 * something specific here.</p>
 */
public final class GuardianNewsMapper implements NewsMapper {

    private static final Map<String, NewsCategory> SECTIONS = Map.ofEntries(
            Map.entry("world", NewsCategory.WORLD),
            Map.entry("uk-news", NewsCategory.WORLD),
            Map.entry("us-news", NewsCategory.WORLD),
            Map.entry("australia-news", NewsCategory.WORLD),
            Map.entry("global-development", NewsCategory.WORLD),
            Map.entry("politics", NewsCategory.POLITICS),
            Map.entry("business", NewsCategory.BUSINESS),
            Map.entry("technology", NewsCategory.TECHNOLOGY),
            Map.entry("science", NewsCategory.SCIENCE),
            Map.entry("society", NewsCategory.HEALTH),
            Map.entry("sport", NewsCategory.SPORTS),
            Map.entry("football", NewsCategory.SPORTS),
            Map.entry("culture", NewsCategory.ENTERTAINMENT),
            Map.entry("film", NewsCategory.ENTERTAINMENT),
            Map.entry("music", NewsCategory.ENTERTAINMENT),
            Map.entry("tv-and-radio", NewsCategory.ENTERTAINMENT));

    @Override
    public List<NewsArticle> map(JsonNode payload, NewsCategory fallbackCategory, String language) {
        if (payload == null) {
            return List.of();
        }
        JsonNode results = payload.path("response").path("results");
        if (!results.isArray()) {
            return List.of();
        }

        List<NewsArticle> mapped = new ArrayList<>(results.size());
        for (JsonNode node : results) {
            NewsArticle article = toArticle(node, fallbackCategory, language);
            if (article != null) {
                mapped.add(article);
            }
        }
        return List.copyOf(mapped);
    }

    private NewsArticle toArticle(JsonNode node, NewsCategory fallbackCategory, String language) {
        String title = text(node, "webTitle");
        String url = text(node, "webUrl");
        if (title == null || url == null) {
            return null;
        }
        // Guardian URLs are canonical, but normalising here keeps the article key identical to
        // one produced by another provider for the same story.
        if (UrlNormalizer.comparisonKey(url) == null) {
            return null;
        }

        JsonNode fields = node.path("fields");
        return NewsArticle.builder()
                .id(text(node, "id"))
                .title(title)
                .articleUrl(url)
                .description(firstText(fields, "trailText", "headline"))
                .imageUrl(text(fields, "thumbnail"))
                .sourceName("The Guardian")
                .author(text(fields, "byline"))
                .publishedAt(instant(text(node, "webPublicationDate")))
                .category(category(text(node, "sectionId"), fallbackCategory))
                .language(language)
                .contentType(ContentType.fromProviderType(text(node, "type")))
                .build();
    }

    private static NewsCategory category(String sectionId, NewsCategory fallback) {
        if (sectionId == null) {
            return fallback;
        }
        return SECTIONS.getOrDefault(sectionId, fallback);
    }

    private static String firstText(JsonNode parent, String... fields) {
        for (String field : fields) {
            String value = text(parent, field);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private static String text(JsonNode parent, String field) {
        if (parent == null || parent.isMissingNode() || parent.isNull()) {
            return null;
        }
        JsonNode value = parent.path(field);
        if (!value.isTextual()) {
            return null;
        }
        String text = value.asText();
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static Instant instant(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Instant.parse(raw);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
