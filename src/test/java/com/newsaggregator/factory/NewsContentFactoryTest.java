package com.newsaggregator.factory;

import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsContent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewsContentFactoryTest {

    private static final ZoneId UTC = ZoneId.of("UTC");

    private static NewsArticle article() {
        return NewsArticle.builder()
                .title("Central bank holds rates steady")
                .description("Policymakers left the benchmark rate unchanged, citing cooling inflation.")
                .articleUrl("https://example.com/business/rates")
                .sourceName("The Guardian")
                .publishedAt(Instant.parse("2026-12-12T09:30:00Z"))
                .build();
    }

    private static String words(int count) {
        return String.join(" ", Collections.nCopies(count, "word"));
    }

    @Test
    @DisplayName("a summary-only provider still produces a complete content object")
    void fromSummaryOnly() {
        NewsContent content = NewsContentFactory.create(article());

        assertFalse(content.hasFullText());
        assertFalse(content.hasReadingTime());
        assertTrue(content.excerpt().startsWith("Policymakers left the benchmark rate"));
        assertEquals("The Guardian \u00b7 12 Dec 2026", content.attribution());
    }

    @Test
    @DisplayName("full article text is kept and gets a reading time")
    void fromFullText() {
        NewsContent content = NewsContentFactory.create(article(), words(450));

        assertTrue(content.hasFullText());
        assertTrue(content.hasReadingTime());
        assertEquals(3, content.readingMinutes());
    }

    @Test
    @DisplayName("blank body text is treated as absent")
    void blankBodyIsAbsent() {
        assertFalse(NewsContentFactory.create(article(), "   ").hasFullText());
        assertFalse(NewsContentFactory.create(article(), null).hasFullText());
    }

    @Test
    @DisplayName("short text is returned unchanged, without an ellipsis")
    void shortExcerptUntouched() {
        assertEquals("Short and sweet", NewsContentFactory.excerpt("Short and sweet", 200));
    }

    @Test
    @DisplayName("long text is cut on a word boundary and marked as shortened")
    void excerptCutsOnWordBoundary() {
        String text = words(80);
        String excerpt = NewsContentFactory.excerpt(text, 100);

        assertTrue(excerpt.endsWith("\u2026"));
        assertTrue(excerpt.length() <= 101, "excerpt must respect the limit");
        String kept = excerpt.substring(0, excerpt.length() - 1);
        assertTrue(text.startsWith(kept), "excerpt must be a prefix of the source text");
        assertEquals(' ', text.charAt(kept.length()), "excerpt must end on a word boundary");
    }

    @Test
    @DisplayName("HTML markup is removed and entities decoded")
    void plainTextStripsMarkup() {
        assertEquals("Hello world & friends",
                NewsContentFactory.plainText("<p>Hello <b>world</b></p>&amp; friends"));
        assertEquals("one two", NewsContentFactory.plainText("one\n\n\ttwo"));
    }

    @Test
    @DisplayName("blank input produces an empty excerpt, never null")
    void excerptHandlesBlank() {
        assertEquals("", NewsContentFactory.excerpt(null, 200));
        assertEquals("", NewsContentFactory.excerpt("   ", 200));
        assertEquals("", NewsContentFactory.excerpt("<p></p>", 200));
    }

    @Test
    @DisplayName("an invalid limit is a programming error")
    void excerptRejectsBadLimit() {
        assertThrows(IllegalArgumentException.class, () -> NewsContentFactory.excerpt("text", 0));
    }

    @Test
    @DisplayName("reading time rounds up and is zero for no body")
    void readingTime() {
        assertEquals(0, NewsContentFactory.readingMinutes(null));
        assertEquals(0, NewsContentFactory.readingMinutes("   "));
        assertEquals(1, NewsContentFactory.readingMinutes(words(1)));
        assertEquals(1, NewsContentFactory.readingMinutes(words(200)));
        assertEquals(2, NewsContentFactory.readingMinutes(words(201)));
        assertEquals(5, NewsContentFactory.readingMinutes(words(1000)));
    }

    @Test
    @DisplayName("attribution degrades gracefully without a source or a date")
    void attributionFallbacks() {
        NewsArticle undated = NewsArticle.builder()
                .title("Short update")
                .articleUrl("https://example.com/update")
                .sourceName("BBC News")
                .build();
        NewsArticle anonymous = NewsArticle.builder()
                .title("Short update")
                .articleUrl("https://example.com/update")
                .build();

        assertEquals("BBC News", NewsContentFactory.attribution(undated, UTC));
        assertEquals("Unknown source", NewsContentFactory.attribution(anonymous, UTC));
    }

    @Test
    @DisplayName("dates render in the caller's zone")
    void formatsInZone() {
        Instant instant = Instant.parse("2026-12-12T23:30:00Z");

        assertEquals("12 Dec 2026", NewsContentFactory.formatPublished(instant, UTC));
        assertEquals("13 Dec 2026",
                NewsContentFactory.formatPublished(instant, ZoneId.of("Pacific/Auckland")));
    }
}
