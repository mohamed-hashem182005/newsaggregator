package com.newsaggregator.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.newsaggregator.domain.NewsProviderException;
import com.newsaggregator.testutil.RecordingSleeper;
import com.newsaggregator.testutil.TestTransport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewsApiClientTest {

    private static final ApiRequest REQUEST =
            ApiRequest.builder("Test", "https://example.com/api").query("q", "news").build();

    private RecordingSleeper sleeper;
    private TestTransport transport;

    @BeforeEach
    void setUp() {
        sleeper = new RecordingSleeper();
        transport = new TestTransport();
    }

    private NewsApiClient client(int attempts) {
        return NewsApiClient.builder(transport)
                .maxAttempts(attempts)
                .baseBackoff(Duration.ofMillis(100))
                .sleeper(sleeper)
                .build();
    }

    @Test
    @DisplayName("a successful response is parsed into JSON")
    void parsesSuccessfulResponse() {
        transport = TestTransport.returning(ApiResponse.of(200, "{\"status\":\"ok\",\"value\":7}"));

        JsonNode node = client(3).getJson(REQUEST);

        assertEquals("ok", node.path("status").asText());
        assertEquals(7, node.path("value").asInt());
        assertEquals(1, transport.calls());
        assertTrue(sleeper.sleeps().isEmpty());
    }

    @Test
    @DisplayName("a server error is retried, then the success is returned")
    void retriesServerErrorThenSucceeds() {
        transport = TestTransport.returning(
                ApiResponse.of(500, "{}"),
                ApiResponse.of(200, "{\"ok\":true}"));

        JsonNode node = client(3).getJson(REQUEST);

        assertTrue(node.path("ok").asBoolean());
        assertEquals(2, transport.calls());
        assertEquals(List.of(Duration.ofMillis(100)), sleeper.sleeps());
    }

    @Test
    @DisplayName("persistent server errors surface after the bounded attempts")
    void givesUpAfterMaxAttempts() {
        transport = TestTransport.returning(ApiResponse.of(500, "{}"));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(3).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.SERVER_ERROR, error.reason());
        assertEquals(3, transport.calls());
        assertEquals(List.of(Duration.ofMillis(100), Duration.ofMillis(200)), sleeper.sleeps());
    }

    @Test
    @DisplayName("401 is an auth failure and is not retried")
    void unauthorizedIsNotRetried() {
        transport = TestTransport.returning(ApiResponse.of(401, "{}"));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(3).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.UNAUTHORIZED, error.reason());
        assertEquals(1, transport.calls());
        assertFalse(error.isRetryable());
    }

    @Test
    @DisplayName("403 is treated as exhausted quota, not as a kind of auth retry")
    void forbiddenIsQuotaExceeded() {
        transport = TestTransport.returning(ApiResponse.of(403, "{}"));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(3).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.QUOTA_EXCEEDED, error.reason());
        assertEquals(1, transport.calls());
        assertFalse(error.isRetryable());
    }

    @Test
    @DisplayName("Retry-After is honoured instead of the exponential default")
    void retryAfterIsHonoured() {
        transport = TestTransport.returning(
                new ApiResponse(429, "{}", Map.of("Retry-After", "2")),
                ApiResponse.of(200, "{\"ok\":true}"));

        client(3).getJson(REQUEST);

        assertEquals(List.of(Duration.ofSeconds(2)), sleeper.sleeps());
        assertEquals(2, transport.calls());
    }

    @Test
    @DisplayName("a rate limit that persists ends in a RATE_LIMITED error")
    void persistentRateLimitFails() {
        transport = TestTransport.returning(ApiResponse.of(429, "{}"));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(2).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.RATE_LIMITED, error.reason());
        assertTrue(error.isRetryable());
        assertEquals(2, transport.calls());
    }

    @Test
    @DisplayName("malformed JSON is a bad payload, not a retryable network error")
    void malformedJsonIsBadResponse() {
        transport = TestTransport.returning(ApiResponse.of(200, "{not json"));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(3).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.BAD_RESPONSE, error.reason());
        assertEquals(1, transport.calls());
    }

    @Test
    @DisplayName("an empty body is reported as a bad payload")
    void emptyBodyIsBadResponse() {
        transport = TestTransport.returning(ApiResponse.of(204, ""));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(3).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.BAD_RESPONSE, error.reason());
    }

    @Test
    @DisplayName("a network failure is retried and then reported as NETWORK")
    void networkFailureIsRetried() {
        transport = TestTransport.returning().failWith(new ConnectException("refused"));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(3).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.NETWORK, error.reason());
        assertEquals(3, transport.calls());
        assertEquals(2, sleeper.sleeps().size());
    }

    @Test
    @DisplayName("an HTTP timeout is reported as TIMEOUT")
    void timeoutIsReportedAsTimeout() {
        transport = TestTransport.returning().failWith(new HttpTimeoutException("timed out"));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(1).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.TIMEOUT, error.reason());
        assertTrue(error.isRetryable());
    }

    @Test
    @DisplayName("an IOException that is neither connect nor timeout stays NETWORK")
    void genericIoFailureIsNetwork() {
        transport = TestTransport.returning().failWith(new IOException("reset"));

        NewsProviderException error = assertThrows(NewsProviderException.class,
                () -> client(1).getJson(REQUEST));

        assertEquals(NewsProviderException.Reason.NETWORK, error.reason());
    }

    @Test
    @DisplayName("the minimum interval is enforced between consecutive requests")
    void throttleEnforcesMinimumInterval() {
        transport = TestTransport.returning(ApiResponse.of(200, "{}"));
        Clock fixed = Clock.fixed(Instant.parse("2026-12-16T12:00:00Z"), ZoneOffset.UTC);
        NewsApiClient client = NewsApiClient.builder(transport)
                .sleeper(sleeper)
                .clock(fixed)
                .minInterval(Duration.ofSeconds(1))
                .build();

        client.getJson(REQUEST);
        client.getJson(REQUEST);

        assertEquals(2, transport.calls());
        assertEquals(List.of(Duration.ofSeconds(1)), sleeper.sleeps());
    }

    @Test
    @DisplayName("no throttle sleep happens for the first request")
    void firstRequestIsNotDelayed() {
        transport = TestTransport.returning(ApiResponse.of(200, "{}"));
        NewsApiClient client = NewsApiClient.builder(transport)
                .sleeper(sleeper)
                .minInterval(Duration.ofSeconds(1))
                .build();

        client.getJson(REQUEST);

        assertTrue(sleeper.sleeps().isEmpty());
    }

    @Test
    @DisplayName("the builder rejects impossible configurations")
    void builderValidates() {
        assertThrows(IllegalArgumentException.class,
                () -> NewsApiClient.builder(transport).maxAttempts(0));
        assertThrows(IllegalArgumentException.class,
                () -> NewsApiClient.builder(transport).baseBackoff(Duration.ofMillis(-1)));
        assertThrows(IllegalArgumentException.class,
                () -> NewsApiClient.builder(transport).minInterval(Duration.ofSeconds(-1)));
        assertThrows(NullPointerException.class, () -> NewsApiClient.builder(null));
    }
}
