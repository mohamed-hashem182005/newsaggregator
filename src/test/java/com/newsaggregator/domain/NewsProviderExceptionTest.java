package com.newsaggregator.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewsProviderExceptionTest {

    @Test
    @DisplayName("only transient reasons are retryable")
    void retryability() {
        assertTrue(error(NewsProviderException.Reason.NETWORK).isRetryable());
        assertTrue(error(NewsProviderException.Reason.TIMEOUT).isRetryable());
        assertTrue(error(NewsProviderException.Reason.RATE_LIMITED).isRetryable());
        assertTrue(error(NewsProviderException.Reason.SERVER_ERROR).isRetryable());

        assertFalse(error(NewsProviderException.Reason.UNAUTHORIZED).isRetryable());
        assertFalse(error(NewsProviderException.Reason.QUOTA_EXCEEDED).isRetryable());
        assertFalse(error(NewsProviderException.Reason.NOT_CONFIGURED).isRetryable());
        assertFalse(error(NewsProviderException.Reason.BAD_RESPONSE).isRetryable());
        assertFalse(error(NewsProviderException.Reason.UNKNOWN).isRetryable());
    }

    @Test
    @DisplayName("every reason has a user-facing message")
    void everyReasonHasAMessage() {
        for (NewsProviderException.Reason reason : NewsProviderException.Reason.values()) {
            String message = error(reason).userMessage();
            assertFalse(message.isBlank(), reason + " must have a message");
            assertTrue(message.contains("GNews"), reason + " must name the provider");
        }
    }

    @Test
    @DisplayName("missing configuration produces a typed exception")
    void notConfiguredFactory() {
        NewsProviderException error = NewsProviderException.notConfigured("GNews");

        assertEquals(NewsProviderException.Reason.NOT_CONFIGURED, error.reason());
        assertEquals("GNews", error.providerName());
    }

    @Test
    @DisplayName("a missing provider name degrades safely")
    void nullProviderName() {
        NewsProviderException error = new NewsProviderException(
                null, null, "something happened");

        assertEquals("unknown", error.providerName());
        assertEquals(NewsProviderException.Reason.UNKNOWN, error.reason());
    }

    private static NewsProviderException error(NewsProviderException.Reason reason) {
        return new NewsProviderException("GNews", reason, "test");
    }
}
