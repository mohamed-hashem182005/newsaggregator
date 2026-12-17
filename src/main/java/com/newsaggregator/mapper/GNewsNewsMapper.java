package com.newsaggregator.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Maps GNews' {@code {"articles":[...]}} payload.
 *
 * <p>GNews contributes no category, author or content type, so the requested category and language
 * are recorded instead of invented. Its {@code content} field is truncated by the provider and is
 * deliberately ignored: only metadata is displayed, and the reader is linked to the publisher.</p>
 */
public final class GNewsNewsMapper implements NewsMapper {

    @Override
    public List<NewsArticle> map(JsonNode payload, NewsCategory fallbackCategory, String language) {
        if (payload == null) {
            return List.of();
        }
        JsonNode articles = payload.path("articles");
        if (!articles.isArray()) {
            return List.of();
        }

        List<NewsArticle> mapped = new ArrayList<>(articles.size());
        for (JsonNode node : articles) {
            NewsArticle article = toArticle(node, fallbackCategory, language);
            if (article != null) {
                mapped.add(article);
            }
        }
        return List.copyOf(mapped);
    }

    private NewsArticle toArticle(JsonNode node, NewsCategory category, String language) {
        String title = text(node, "title");
        String url = text(node, "url");
        if (title == null || url == null) {
            return null;
        }
        return NewsArticle.builder()
                .title(title)
                .articleUrl(url)
                .description(text(node, "description"))
                .imageUrl(text(node, "image"))
                .sourceName(text(node.path("source"), "name"))
                .publishedAt(instant(text(node, "publishedAt")))
                .category(category)
                .language(language)
                .build();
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

    /** A date the provider malformed costs the timestamp, not the article. */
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
