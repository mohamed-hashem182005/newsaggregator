package com.newsaggregator.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UrlNormalizerTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "https://www.bbc.com/news/tech,                bbc.com/news/tech",
            "https://www.bbc.com/news/tech/,               bbc.com/news/tech",
            "https://WWW.Example.COM/Path,                 example.com/Path",
            "https://example.com/a#section-2,              example.com/a",
            "https://example.com:443/a,                    example.com/a",
            "https://example.com:8443/a,                   example.com:8443/a",
            "https://example.com/,                         example.com/",
            "https://example.com/a?id=2&b=1,               example.com/a?b=1&id=2"
    })
    @DisplayName("canonicalises host, path, port and query")
    void canonicalises(String raw, String expected) {
        assertEquals(expected, UrlNormalizer.comparisonKey(raw));
    }

    @Test
    @DisplayName("http and https produce the same key")
    void schemeIsIgnored() {
        assertEquals(
                UrlNormalizer.comparisonKey("http://www.example.com/story?id=7"),
                UrlNormalizer.comparisonKey("https://example.com/story/?id=7&utm_source=newsletter"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"utm_source", "utm_medium", "utm_campaign", "fbclid", "gclid", "mc_cid", "ref_src"})
    @DisplayName("tracking parameters never reach the key")
    void trackingParametersAreDropped(String param) {
        assertEquals("example.com/story",
                UrlNormalizer.comparisonKey("https://example.com/story?" + param + "=abc"));
    }

    @Test
    @DisplayName("a tracker sitting next to a real parameter only removes the tracker")
    void keepsMeaningfulParameters() {
        assertEquals("example.com/story?id=42",
                UrlNormalizer.comparisonKey("https://example.com/story?utm_source=x&id=42&fbclid=y"));
    }

    @Test
    @DisplayName("different articles do not collapse onto one key")
    void distinctUrlsStayDistinct() {
        assertNotEquals(
                UrlNormalizer.comparisonKey("https://example.com/story/1"),
                UrlNormalizer.comparisonKey("https://example.com/story/2"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "mailto:news@example.com", "ftp://example.com/file"})
    @DisplayName("blank and non-http URLs have no comparison key")
    void unusableUrlsHaveNoKey(String raw) {
        assertNull(UrlNormalizer.comparisonKey(raw));
    }

    @Test
    @DisplayName("unparseable or relative input is returned trimmed rather than discarded")
    void unparseableFallsBackToTrimmedInput() {
        assertEquals("not a url", UrlNormalizer.comparisonKey("  not a url  "));
        assertEquals("example.com/story", UrlNormalizer.comparisonKey("example.com/story"));
    }
}
