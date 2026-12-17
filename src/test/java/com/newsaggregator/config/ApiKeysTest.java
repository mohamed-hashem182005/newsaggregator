package com.newsaggregator.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiKeysTest {

    private static Properties localFile() {
        Properties properties = new Properties();
        properties.setProperty("gnews.api.key", "file-gnews");
        properties.setProperty("guardian.api.key", "file-guardian");
        return properties;
    }

    @Test
    @DisplayName("environment variables win over the local file")
    void environmentWins() {
        ApiKeys keys = ApiKeys.resolve(
                Map.of(ApiKeys.GNEWS_ENV, "env-gnews", ApiKeys.GUARDIAN_ENV, "env-guardian"),
                localFile());

        assertEquals("env-gnews", keys.gnews().orElseThrow());
        assertEquals("env-guardian", keys.guardian().orElseThrow());
    }

    @Test
    @DisplayName("the local file is used when the environment is empty")
    void fileIsFallback() {
        ApiKeys keys = ApiKeys.resolve(Map.of(), localFile());

        assertEquals("file-gnews", keys.gnews().orElseThrow());
        assertEquals("file-guardian", keys.guardian().orElseThrow());
    }

    @Test
    @DisplayName("blank environment values fall through to the file")
    void blankEnvironmentFallsThrough() {
        ApiKeys keys = ApiKeys.resolve(
                Map.of(ApiKeys.GNEWS_ENV, "   ", ApiKeys.GUARDIAN_ENV, ""),
                localFile());

        assertEquals("file-gnews", keys.gnews().orElseThrow());
        assertEquals("file-guardian", keys.guardian().orElseThrow());
    }

    @Test
    @DisplayName("keys are trimmed and empty ones are absent")
    void normalisesKeys() {
        ApiKeys keys = ApiKeys.of("  gnews-key  ", "   ");

        assertTrue(keys.hasGNews());
        assertFalse(keys.hasGuardian());
        assertEquals("gnews-key", keys.gnews().orElseThrow());
        assertTrue(keys.guardian().isEmpty());
    }

    @Test
    @DisplayName("no keys at all is a valid state, not a failure")
    void noKeysIsValid() {
        ApiKeys keys = ApiKeys.resolve(Map.of(), new Properties());

        assertFalse(keys.hasAny());
        assertTrue(keys.gnews().isEmpty());
        assertTrue(keys.guardian().isEmpty());
        assertEquals("none (sample data)", keys.describe());
    }

    @Test
    @DisplayName("descriptions name only the providers that are configured")
    void describesConfiguredProviders() {
        assertEquals("GNews", ApiKeys.of("a", null).describe());
        assertEquals("Guardian", ApiKeys.of(null, "b").describe());
        assertEquals("GNews, Guardian", ApiKeys.of("a", "b").describe());
    }

    @Test
    @DisplayName("toString can never leak a key")
    void toStringIsSafe() {
        ApiKeys keys = ApiKeys.of("super-secret-gnews", "super-secret-guardian");
        String text = keys.toString();

        assertFalse(text.contains("super-secret"));
        assertEquals("ApiKeys[gnews, guardian]", text);
    }
}
