package com.newsaggregator.repository.impl;

import com.newsaggregator.database.SqliteDatabase;
import com.newsaggregator.model.Bookmark;
import com.newsaggregator.model.ContentType;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteBookmarkRepositoryTest {

    private SqliteDatabase database;
    private SqliteBookmarkRepository repository;

    @BeforeEach
    void setUp() {
        database = SqliteDatabase.openInMemory();
        repository = new SqliteBookmarkRepository(database);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    @DisplayName("a saved bookmark round-trips every article field")
    void saveAndFindRoundTrip() {
        Instant savedAt = Instant.parse("2026-12-16T10:15:30Z");
        NewsArticle article = fullArticle("https://example.com/news/story-one", "Story one");
        Bookmark bookmark = Bookmark.of(article, savedAt);

        repository.save(bookmark);

        List<Bookmark> all = repository.findAll();
        assertEquals(1, all.size());
        assertEquals(article, all.get(0).article());
        assertEquals(savedAt, all.get(0).savedAt());
        assertTrue(repository.exists(article.canonicalKey()));
        assertTrue(repository.findAllKeys().contains(article.canonicalKey()));
        assertEquals(1, repository.count());
    }

    @Test
    @DisplayName("optional fields that were absent come back as null")
    void roundTripsMissingOptionalFields() {
        NewsArticle sparse = NewsArticle.builder()
                .title("Sparse story")
                .articleUrl("https://example.com/sparse")
                .build();
        Instant savedAt = Instant.parse("2026-12-16T09:00:00Z");

        repository.save(Bookmark.of(sparse, savedAt));

        NewsArticle loaded = repository.findAll().get(0).article();
        assertEquals(sparse.title(), loaded.title());
        assertEquals(sparse.articleUrl(), loaded.articleUrl());
        assertEquals(NewsCategory.GENERAL, loaded.category());
        assertEquals(ContentType.UNKNOWN, loaded.contentType());
        assertNull(loaded.id());
        assertNull(loaded.description());
        assertNull(loaded.imageUrl());
        assertNull(loaded.sourceName());
        assertNull(loaded.author());
        assertNull(loaded.publishedAt());
        assertNull(loaded.language());
    }

    @Test
    @DisplayName("saving the same canonical key updates the existing bookmark")
    void upsertByCanonicalKey() {
        Instant firstSaved = Instant.parse("2026-12-16T08:00:00Z");
        NewsArticle first = fullArticle("https://example.com/story", "Original title");
        repository.save(Bookmark.of(first, firstSaved));

        Instant secondSaved = Instant.parse("2026-12-16T09:00:00Z");
        NewsArticle updated = NewsArticle.builder()
                .id("updated-id")
                .title("Updated title")
                .description("Updated summary")
                .imageUrl("https://example.com/image-new.jpg")
                .articleUrl("https://example.com/story")
                .sourceName("Updated Source")
                .author("New Author")
                .publishedAt(Instant.parse("2026-12-16T07:30:00Z"))
                .category(NewsCategory.HEALTH)
                .language("fr")
                .contentType(ContentType.ANALYSIS)
                .build();
        repository.save(Bookmark.of(updated, secondSaved));

        assertEquals(1, repository.count());
        List<Bookmark> all = repository.findAll();
        assertEquals(1, all.size());
        assertEquals("Updated title", all.get(0).article().title());
        assertEquals(NewsCategory.HEALTH, all.get(0).article().category());
        assertEquals(ContentType.ANALYSIS, all.get(0).article().contentType());
        assertEquals(secondSaved, all.get(0).savedAt());
    }

    @Test
    @DisplayName("bookmarks are returned newest saved first with a deterministic tie-breaker")
    void findAllOrdersNewestFirst() {
        NewsArticle a = article("https://example.com/a", "A");
        NewsArticle b = article("https://example.com/b", "B");
        NewsArticle c = article("https://example.com/c", "C");
        NewsArticle d = article("https://example.com/d", "D");
        NewsArticle e = article("https://example.com/e", "E");

        repository.save(Bookmark.of(a, Instant.parse("2026-12-16T10:00:00Z")));
        repository.save(Bookmark.of(b, Instant.parse("2026-12-16T11:00:00Z")));
        repository.save(Bookmark.of(c, Instant.parse("2026-12-16T12:00:00Z")));
        repository.save(Bookmark.of(d, Instant.parse("2026-12-16T12:00:00Z")));
        repository.save(Bookmark.of(e, Instant.parse("2026-12-16T12:00:00Z")));

        List<String> titles = repository.findAll().stream()
                .map(bookmark -> bookmark.article().title())
                .toList();
        assertEquals(List.of("E", "D", "C", "B", "A"), titles);
    }

    @Test
    @DisplayName("removing a bookmark reports whether a row was deleted")
    void removeByKey() {
        NewsArticle article = article("https://example.com/remove-me", "Remove me");
        repository.save(Bookmark.of(article, Instant.parse("2026-12-16T10:00:00Z")));
        String key = article.canonicalKey();

        assertTrue(repository.removeByKey(key));
        assertFalse(repository.removeByKey(key));
        assertFalse(repository.exists(key));
        assertFalse(repository.removeByKey(null));
        assertFalse(repository.removeByKey("   "));
        assertEquals(0, repository.count());
        assertTrue(repository.findAll().isEmpty());
        assertTrue(repository.findAllKeys().isEmpty());
    }

    @Test
    @DisplayName("findAllKeys returns exactly the saved canonical keys")
    void findAllKeysMatchesSavedBookmarks() {
        NewsArticle a = article("https://example.com/keys-a", "Keys A");
        NewsArticle b = article("https://example.com/keys-b", "Keys B");
        repository.save(Bookmark.of(a, Instant.parse("2026-12-16T10:00:00Z")));
        repository.save(Bookmark.of(b, Instant.parse("2026-12-16T11:00:00Z")));

        assertEquals(Set.of(a.canonicalKey(), b.canonicalKey()), repository.findAllKeys());
    }

    private static NewsArticle article(String url, String title) {
        return NewsArticle.builder()
                .id(title)
                .title(title)
                .articleUrl(url)
                .sourceName("Test Source")
                .category(NewsCategory.GENERAL)
                .contentType(ContentType.NEWS)
                .build();
    }

    private static NewsArticle fullArticle(String url, String title) {
        return NewsArticle.builder()
                .id("provider-123")
                .title(title)
                .description("A short summary of the story.")
                .imageUrl("https://example.com/image.jpg")
                .articleUrl(url)
                .sourceName("Signal Review")
                .author("Alex Writer")
                .publishedAt(Instant.parse("2026-12-16T07:45:00Z"))
                .category(NewsCategory.TECHNOLOGY)
                .language("en")
                .contentType(ContentType.NEWS)
                .build();
    }
}
