package com.newsaggregator.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewsArticleTest {

    private static NewsArticle.Builder validArticle() {
        return NewsArticle.builder()
                .title("Nasa confirms water ice near the lunar south pole")
                .articleUrl("https://www.example.com/space/water-ice");
    }

    @Test
    @DisplayName("title and article URL are mandatory")
    void rejectsMissingIdentity() {
        assertThrows(IllegalArgumentException.class,
                () -> NewsArticle.builder().articleUrl("https://example.com/a").build());
        assertThrows(IllegalArgumentException.class,
                () -> NewsArticle.builder().title("Story").build());
        assertThrows(IllegalArgumentException.class,
                () -> NewsArticle.builder().title("   ").articleUrl("https://example.com/a").build());
    }

    @Test
    @DisplayName("blank optional fields become null instead of empty strings")
    void normalisesOptionalFields() {
        NewsArticle article = validArticle()
                .description("   ")
                .imageUrl("")
                .author(" ")
                .sourceName("  Reuters ")
                .language(" en ")
                .build();

        assertNull(article.description());
        assertNull(article.imageUrl());
        assertNull(article.author());
        assertNull(article.id());
        assertEquals("Reuters", article.sourceName());
        assertEquals("en", article.language());
        assertFalse(article.hasDescription());
        assertFalse(article.hasImage());
    }

    @Test
    @DisplayName("missing category and content type fall back to safe defaults")
    void defaultsCategoryAndContentType() {
        NewsArticle article = validArticle().build();

        assertEquals(NewsCategory.GENERAL, article.category());
        assertEquals(ContentType.UNKNOWN, article.contentType());
    }

    @Test
    @DisplayName("published time is optional")
    void publishedTimeIsOptional() {
        assertTrue(validArticle().build().publishedTime().isEmpty());
        assertTrue(validArticle().publishedAt(Instant.parse("2026-12-12T08:00:00Z"))
                .build().publishedTime().isPresent());
    }

    @Test
    @DisplayName("identical URLs from different providers collapse onto one key")
    void canonicalKeyIgnoresTrackingAndScheme() {
        NewsArticle fromGNews = validArticle()
                .id("gnews-1")
                .articleUrl("http://www.example.com/space/water-ice/?utm_source=gnews")
                .build();
        NewsArticle fromGuardian = validArticle()
                .id("guardian-9")
                .articleUrl("https://example.com/space/water-ice")
                .build();

        assertEquals(fromGNews.canonicalKey(), fromGuardian.canonicalKey());
        assertNotEquals(fromGNews, fromGuardian);
    }

    @Test
    @DisplayName("when the URL cannot be canonicalised the provider id is used")
    void canonicalKeyFallsBackToId() {
        NewsArticle article = NewsArticle.builder()
                .title("Reader mailbag")
                .articleUrl("mailto:letters@example.com")
                .id("letters-1")
                .build();

        assertEquals("id:letters-1", article.canonicalKey());
    }

    @Test
    @DisplayName("display helpers never hand the UI a null or blank value")
    void displayHelpers() {
        NewsArticle article = validArticle().sourceName("   ").build();

        assertEquals("Unknown source", article.displaySource());
        assertEquals("Nasa confirms water ice near the lunar south pole", article.title());
    }

    @Test
    @DisplayName("withCategory returns a modified copy")
    void withCategoryCopies() {
        NewsArticle original = validArticle().build();
        NewsArticle recategorised = original.withCategory(NewsCategory.SCIENCE);

        assertEquals(NewsCategory.GENERAL, original.category());
        assertEquals(NewsCategory.SCIENCE, recategorised.category());
        assertEquals(original.canonicalKey(), recategorised.canonicalKey());
    }

    @Test
    @DisplayName("content types map from provider vocabulary")
    void contentTypes() {
        assertEquals(ContentType.NEWS, ContentType.fromProviderType("article"));
        assertEquals(ContentType.LIVE, ContentType.fromProviderType("LiveBlog"));
        assertEquals(ContentType.OPINION, ContentType.fromProviderType("comment"));
        assertEquals(ContentType.UNKNOWN, ContentType.fromProviderType("hologram"));
        assertEquals(ContentType.UNKNOWN, ContentType.fromProviderType(null));
        assertTrue(ContentType.NEWS.isReadable());
        assertFalse(ContentType.VIDEO.isReadable());
    }
}
