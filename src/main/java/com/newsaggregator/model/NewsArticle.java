package com.newsaggregator.model;

import com.newsaggregator.util.UrlNormalizer;

import java.time.Instant;
import java.util.Optional;

/**
 * One normalised news article, independent of the provider that produced it.
 *
 * <p>Only {@code title} and {@code articleUrl} are mandatory: they are what makes an article
 * usable and linkable. Every other field is genuinely optional in the real APIs, so it may be
 * {@code null} (or blank) and callers must use the {@code has*} helpers rather than assuming.</p>
 *
 * <p>Instances are immutable and therefore safe to hand to background threads and to the
 * JavaFX thread. Use {@link #builder()} in mappers.</p>
 */
public record NewsArticle(
        String id,
        String title,
        String description,
        String imageUrl,
        String articleUrl,
        String sourceName,
        String author,
        Instant publishedAt,
        NewsCategory category,
        String language,
        ContentType contentType) {

    public NewsArticle {
        title = require(title, "title");
        articleUrl = require(articleUrl, "articleUrl");
        category = category == null ? NewsCategory.GENERAL : category;
        contentType = contentType == null ? ContentType.UNKNOWN : contentType;
        sourceName = blankToNull(sourceName);
        description = blankToNull(description);
        imageUrl = blankToNull(imageUrl);
        author = blankToNull(author);
        language = blankToNull(language);
        id = blankToNull(id);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Published timestamp, or empty when the provider did not supply one. */
    public Optional<Instant> publishedTime() {
        return Optional.ofNullable(publishedAt);
    }

    public boolean hasImage() {
        return imageUrl != null;
    }

    public boolean hasDescription() {
        return description != null;
    }

    public boolean hasAuthor() {
        return author != null;
    }

    /** Source name for display, never blank. */
    public String displaySource() {
        return sourceName == null ? "Unknown source" : sourceName;
    }

    /**
     * Stable key used to collapse the same story coming from several providers.
     *
     * <p>Prefers the canonical URL because it is the only identifier providers agree on in
     * practice; falls back to the provider id and finally to the title.</p>
     */
    public String canonicalKey() {
        String urlKey = UrlNormalizer.comparisonKey(articleUrl);
        if (urlKey != null) {
            return urlKey;
        }
        if (id != null) {
            return "id:" + id;
        }
        return "title:" + title.toLowerCase(java.util.Locale.ROOT).trim();
    }

    public NewsArticle withCategory(NewsCategory replacement) {
        return new NewsArticle(id, title, description, imageUrl, articleUrl, sourceName, author,
                publishedAt, replacement, language, contentType);
    }

    private static String require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("NewsArticle." + field + " must not be blank");
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Mutable helper so mappers stay readable when providers omit fields. */
    public static final class Builder {

        private String id;
        private String title;
        private String description;
        private String imageUrl;
        private String articleUrl;
        private String sourceName;
        private String author;
        private Instant publishedAt;
        private NewsCategory category;
        private String language;
        private ContentType contentType;

        public Builder id(String value) {
            this.id = value;
            return this;
        }

        public Builder title(String value) {
            this.title = value;
            return this;
        }

        public Builder description(String value) {
            this.description = value;
            return this;
        }

        public Builder imageUrl(String value) {
            this.imageUrl = value;
            return this;
        }

        public Builder articleUrl(String value) {
            this.articleUrl = value;
            return this;
        }

        public Builder sourceName(String value) {
            this.sourceName = value;
            return this;
        }

        public Builder author(String value) {
            this.author = value;
            return this;
        }

        public Builder publishedAt(Instant value) {
            this.publishedAt = value;
            return this;
        }

        public Builder category(NewsCategory value) {
            this.category = value;
            return this;
        }

        public Builder language(String value) {
            this.language = value;
            return this;
        }

        public Builder contentType(ContentType value) {
            this.contentType = value;
            return this;
        }

        public NewsArticle build() {
            return new NewsArticle(id, title, description, imageUrl, articleUrl, sourceName,
                    author, publishedAt, category, language, contentType);
        }
    }
}
