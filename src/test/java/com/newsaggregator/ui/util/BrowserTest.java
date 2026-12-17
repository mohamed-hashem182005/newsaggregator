package com.newsaggregator.ui.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrowserTest {

    @Test
    @DisplayName("absolute http and https URLs are browsable")
    void acceptsHttpAndHttps() {
        assertTrue(Browser.isBrowsable("https://www.theguardian.com/world/2026/dec/15/storm-fund"));
        assertTrue(Browser.isBrowsable("http://example.com/story?id=1"));
        assertTrue(Browser.isBrowsable("HTTPS://EXAMPLE.COM/UPPER"));
        assertTrue(Browser.isBrowsable("  https://example.com/trimmed  "));
    }

    @Test
    @DisplayName("anything that is not an absolute web URL is rejected")
    void rejectsEverythingElse() {
        assertFalse(Browser.isBrowsable(null));
        assertFalse(Browser.isBrowsable(""));
        assertFalse(Browser.isBrowsable("   "));
        assertFalse(Browser.isBrowsable("example.com/story"), "no scheme");
        assertFalse(Browser.isBrowsable("ftp://example.com/file"));
        assertFalse(Browser.isBrowsable("file:///C:/secret.txt"));
        assertFalse(Browser.isBrowsable("javascript:alert(1)"));
        assertFalse(Browser.isBrowsable("mailto:someone@example.com"));
        assertFalse(Browser.isBrowsable("http://"));
    }

    @Test
    @DisplayName("open() refuses a non-web URL instead of handing it to the desktop")
    void openRejectsInvalidUrl() {
        assertFalse(Browser.open(null));
        assertFalse(Browser.open("javascript:alert(1)"));
        assertFalse(Browser.open("not a url"));
    }
}
