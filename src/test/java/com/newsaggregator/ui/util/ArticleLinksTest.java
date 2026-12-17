package com.newsaggregator.ui.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArticleLinksTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "https://example.com/sample/story",
            "http://example.com",
            "https://EXAMPLE.com/sample/story",
            "https://news.example.com/story"
    })
    void recognisesSampleLinks(String url) {
        assertTrue(ArticleLinks.isSampleLink(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.theguardian.com/world/2026/jan/01/story",
            "https://www.bbc.co.uk/news/story",
            "https://notexample.com/story",
            "https://example.com.evil.test/story"
    })
    void rejectsRealAndLookalikeLinks(String url) {
        assertFalse(ArticleLinks.isSampleLink(url));
    }

    @Test
    void handlesMissingInput() {
        assertFalse(ArticleLinks.isSampleLink(null));
        assertFalse(ArticleLinks.isSampleLink(""));
        assertFalse(ArticleLinks.isSampleLink("not a url"));
        assertNull(ArticleLinks.host(null));
        assertNull(ArticleLinks.host("   "));
    }

    @Test
    void exposesTheNormalisedHost() {
        assertEquals("example.com", ArticleLinks.host("HTTPS://Example.COM/path"));
        assertEquals("www.bbc.co.uk", ArticleLinks.host("https://www.bbc.co.uk/news"));
    }
}
