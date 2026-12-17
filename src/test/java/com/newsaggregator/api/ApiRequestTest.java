package com.newsaggregator.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiRequestTest {

    @Test
    @DisplayName("query values are encoded, with spaces as %20")
    void encodesQueryValues() {
        ApiRequest request = ApiRequest.builder("Test", "https://example.com/api")
                .query("q", "climate change & policy")
                .query("page", 2)
                .build();

        assertEquals("q=climate%20change%20%26%20policy&page=2", request.uri().getRawQuery());
    }

    @Test
    @DisplayName("a trailing slash on the base URL does not double up")
    void normalisesBaseUrl() {
        ApiRequest request = ApiRequest.builder("Test", "https://example.com/api/")
                .build();

        assertEquals("https://example.com/api", request.uri().toString());
    }

    @Test
    @DisplayName("null and blank parameters are omitted rather than sent empty")
    void skipsBlankParameters() {
        ApiRequest request = ApiRequest.builder("Test", "https://example.com/api")
                .query("q", null)
                .query("section", "   ")
                .query("page", 1)
                .build();

        assertEquals("page=1", request.uri().getRawQuery());
    }

    @Test
    @DisplayName("repeating a parameter is a programming error, not a silent override")
    void rejectsDuplicateParameters() {
        ApiRequest.Builder builder = ApiRequest.builder("Test", "https://example.com/api")
                .query("page", 1);

        assertThrows(IllegalStateException.class, () -> builder.query("page", 2));
    }

    @Test
    @DisplayName("credentials are redacted from the log-safe description")
    void redactsCredentials() {
        ApiRequest request = ApiRequest.builder("GNews", "https://gnews.io/api/v4/search")
                .query("q", "election")
                .query("apikey", "super-secret-key")
                .build();

        String description = request.describe();

        assertTrue(description.contains("GNews /api/v4/search"));
        assertTrue(description.contains("q=election"));
        assertTrue(description.contains("apikey=***"));
        assertFalse(description.contains("super-secret-key"));
        assertEquals(description, request.toString());
    }

    @Test
    @DisplayName("every common credential spelling is redacted")
    void redactsKnownCredentialNames() {
        for (String name : new String[] {"apikey", "api-key", "api_key", "key", "token", "access_token"}) {
            ApiRequest request = ApiRequest.builder("Test", "https://example.com/api")
                    .query(name, "secret")
                    .build();

            assertFalse(request.describe().contains("secret"), name + " must be redacted");
        }
    }

    @Test
    @DisplayName("only absolute http(s) base URLs are accepted")
    void rejectsUnusableBaseUrls() {
        assertThrows(IllegalArgumentException.class,
                () -> ApiRequest.builder("Test", "not-a-url"));
        assertThrows(IllegalArgumentException.class,
                () -> ApiRequest.builder("Test", "ftp://example.com/api"));
        assertThrows(IllegalArgumentException.class,
                () -> ApiRequest.builder("Test", "  "));
        assertThrows(IllegalArgumentException.class,
                () -> ApiRequest.builder("  ", "https://example.com"));
    }

    @Test
    @DisplayName("headers are copied and exposed read-only")
    void headersAreImmutable() {
        ApiRequest request = ApiRequest.builder("Test", "https://example.com/api")
                .header("X-Trace", "abc")
                .header("X-Blank", "  ")
                .build();

        assertEquals(Map.of("X-Trace", "abc"), request.headers());
        assertThrows(UnsupportedOperationException.class,
                () -> request.headers().put("X-Other", "value"));
    }
}
