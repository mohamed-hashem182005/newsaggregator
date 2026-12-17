package com.newsaggregator.service;

import com.newsaggregator.database.SqliteDatabase;
import com.newsaggregator.model.Bookmark;
import com.newsaggregator.model.ContentType;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.repository.impl.SqliteBookmarkRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookmarkServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");

    private SqliteDatabase database;
    private BookmarkService service;

    @BeforeEach
    void setUp() {
        database = SqliteDatabase.openInMemory();
        service = new BookmarkService(new SqliteBookmarkRepository(database),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    @DisplayName("toggle saves a new story and then removes it")
    void toggleAddsThenRemoves() {
        NewsArticle article = article("https://example.com/toggle", "Toggle story");

        assertFalse(service.isBookmarked(article));
        assertTrue(service.toggle(article));
        assertTrue(service.isBookmarked(article));
        assertEquals(1, service.count());
        assertEquals(NOW, service.listAll().get(0).savedAt());

        assertFalse(service.toggle(article));
        assertFalse(service.isBookmarked(article));
        assertEquals(0, service.count());
    }

    @Test
    @DisplayName("save stores the story with the injected clock and is idempotent by key")
    void saveUsesClockAndUpserts() {
        NewsArticle article = article("https://example.com/save", "Save story");

        service.save(article);
        service.save(article);

        assertEquals(1, service.count());
        Bookmark bookmark = service.listAll().get(0);
        assertEquals(article, bookmark.article());
        assertEquals(NOW, bookmark.savedAt());
        assertEquals(List.of(article.canonicalKey()), new ArrayList<>(service.bookmarkedKeys()));
    }

    @Test
    @DisplayName("remove reports whether a bookmark existed")
    void removeReportsExistence() {
        NewsArticle article = article("https://example.com/remove", "Remove story");
        service.save(article);

        assertTrue(service.remove(article));
        assertFalse(service.remove(article));
        assertFalse(service.isBookmarked(article));
        assertEquals(0, service.count());
    }

    @Test
    @DisplayName("null articles are rejected or treated as not bookmarked")
    void handlesNullArticle() {
        assertFalse(service.isBookmarked(null));
        assertThrows(NullPointerException.class, () -> service.toggle(null));
        assertThrows(NullPointerException.class, () -> service.save(null));
        assertThrows(NullPointerException.class, () -> service.remove(null));
    }

    @Test
    @DisplayName("listeners fire on real changes and a failing listener cannot block others")
    void listenersAndErrorIsolation() {
        AtomicInteger healthy = new AtomicInteger();
        service.addListener(() -> {
            throw new IllegalStateException("broken listener");
        });
        service.addListener(healthy::incrementAndGet);

        NewsArticle article = article("https://example.com/listeners", "Listeners story");
        service.toggle(article);
        assertEquals(1, healthy.get());

        service.remove(article);
        assertEquals(2, healthy.get());

        // A failed removal changes nothing, so no listener is called.
        service.remove(article);
        assertEquals(2, healthy.get());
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
}
