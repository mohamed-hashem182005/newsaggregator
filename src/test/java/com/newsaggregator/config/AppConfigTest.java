package com.newsaggregator.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AppConfigTest {

    @Test
    @DisplayName("reads metadata from the packaged app.properties")
    void readsPackagedDescriptor() {
        assertEquals("News Aggregator", AppConfig.get("app.name", "fallback"));
        assertFalse(AppConfig.version().isBlank());
    }

    @Test
    @DisplayName("missing keys return the supplied fallback")
    void missingKeyUsesFallback() {
        assertEquals("fallback", AppConfig.get("does.not.exist", "fallback"));
        assertEquals(42, AppConfig.getInt("does.not.exist", 42));
    }

    @Test
    @DisplayName("non-numeric values degrade to the fallback instead of throwing")
    void malformedIntUsesFallback() {
        assertEquals(7, AppConfig.getInt("app.name", 7));
    }

    @Test
    @DisplayName("null keys are rejected loudly")
    void nullKeyIsRejected() {
        assertThrows(NullPointerException.class, () -> AppConfig.get(null, "x"));
    }
}
