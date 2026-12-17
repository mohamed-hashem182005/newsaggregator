package com.newsaggregator.model;

/**
 * Everything the detail view needs for one article.
 *
 * <p>Kept separate from {@link NewsArticle} because full body text is only available from some
 * providers and must never be required to render a card. {@code body} is {@code null} when the
 * provider gives only a summary.</p>
 *
 * @param body          full article text when the provider supplies it, otherwise {@code null}
 * @param excerpt       short readable summary, never {@code null} but may be empty
 * @param readingMinutes estimated reading time for {@code body}; {@code 0} when there is no body
 * @param attribution    ready-to-display credit line pointing at the publisher
 */
public record NewsContent(
        NewsArticle article,
        String body,
        String excerpt,
        int readingMinutes,
        String attribution) {

    public NewsContent {
        if (article == null) {
            throw new IllegalArgumentException("NewsContent.article must not be null");
        }
        excerpt = excerpt == null ? "" : excerpt.trim();
        body = body == null || body.isBlank() ? null : body;
        if (readingMinutes < 0) {
            throw new IllegalArgumentException("NewsContent.readingMinutes must not be negative");
        }
        attribution = attribution == null ? "" : attribution.trim();
    }

    public boolean hasFullText() {
        return body != null;
    }

    public boolean hasImage() {
        return article.hasImage();
    }

    public boolean hasReadingTime() {
        return readingMinutes > 0;
    }
}
