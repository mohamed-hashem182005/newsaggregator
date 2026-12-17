package com.newsaggregator.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.newsaggregator.domain.NewsProviderException;
import com.newsaggregator.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * The only place that talks HTTP to a news API.
 *
 * <p>Everything the individual providers must not re-implement lives here:</p>
 * <ul>
 *   <li>timeouts, on the client and on every request;</li>
 *   <li>HTTP status validation, translated into the reason vocabulary of
 *       {@link NewsProviderException};</li>
 *   <li>bounded retries with exponential backoff, honouring {@code Retry-After};</li>
 *   <li>a minimum interval between requests, so Guardian's 1 call/second limit is respected
 *       rather than discovered through a 429;</li>
 *   <li>JSON parsing.</li>
 * </ul>
 *
 * <p>Construction is injectable ({@link #builder(Transport)}) so tests exercise retries and
 * throttling deterministically, without sleeping and without the network. Nothing here logs a
 * URL or a body — only the provider name, the status and the retry delay.</p>
 */
public final class NewsApiClient {

    private static final Logger LOG = LoggerFactory.getLogger(NewsApiClient.class);

    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);
    public static final int DEFAULT_MAX_ATTEMPTS = 3;
    /** Backoff is capped so a retry never holds a screen hostage. */
    static final Duration MAX_BACKOFF = Duration.ofSeconds(30);

    /** The seam tests replace: send one request, receive one response. */
    @FunctionalInterface
    public interface Transport {
        ApiResponse send(ApiRequest request) throws IOException, InterruptedException;
    }

    /** The seam tests replace so backoff is recorded instead of waited out. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private final Transport transport;
    private final ObjectMapper mapper;
    private final int maxAttempts;
    private final Duration baseBackoff;
    private final Duration minInterval;
    private final Sleeper sleeper;
    private final Clock clock;

    private Instant lastRequest;

    private NewsApiClient(Builder builder) {
        this.transport = builder.transport;
        this.mapper = builder.mapper;
        this.maxAttempts = builder.maxAttempts;
        this.baseBackoff = builder.baseBackoff;
        this.minInterval = builder.minInterval;
        this.sleeper = builder.sleeper;
        this.clock = builder.clock;
    }

    public static Builder builder(Transport transport) {
        return new Builder(transport);
    }

    /**
     * The production client: real {@link HttpClient}, 10 s timeouts, three attempts and a
     * one-request-per-second floor that satisfies The Guardian's free tier.
     */
    public static NewsApiClient defaultClient() {
        return builder(httpTransport(DEFAULT_TIMEOUT))
                .minInterval(Duration.ofSeconds(1))
                .build();
    }

    /** Production transport. Kept separate so it is easy to wrap or replace. */
    public static Transport httpTransport(Duration timeout) {
        Objects.requireNonNull(timeout, "timeout");
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        return request -> {
            HttpRequest.Builder builder = HttpRequest.newBuilder(request.uri())
                    .timeout(timeout)
                    .GET()
                    .header("Accept", "application/json")
                    .header("User-Agent", "NewsAggregator/1.0");
            request.headers().forEach(builder::header);
            HttpResponse<String> response = client.send(
                    builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, String> headers = response.headers().map().entrySet().stream()
                    .filter(entry -> !entry.getValue().isEmpty())
                    .collect(java.util.stream.Collectors.toMap(
                            entry -> entry.getKey().toLowerCase(java.util.Locale.ROOT),
                            entry -> entry.getValue().get(0)));
            return ApiResponse.of(response.statusCode(), response.body(), headers);
        };
    }

    /**
     * Fetches and parses a JSON document.
     *
     * @throws NewsProviderException with an accurate reason when the request cannot be completed
     */
    public JsonNode getJson(ApiRequest request) {
        Objects.requireNonNull(request, "request");
        String provider = request.providerName();

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                throttle();
                ApiResponse response = transport.send(request);

                if (response.isSuccessful()) {
                    return parse(provider, response);
                }

                NewsProviderException failure = statusFailure(provider, response);
                LOG.warn("{} answered HTTP {} ({}), attempt {}/{}", provider,
                        response.statusCode(), failure.reason(), attempt, maxAttempts);
                if (!failure.isRetryable() || attempt == maxAttempts) {
                    throw failure;
                }
                pause(provider, attempt, response);
            } catch (IOException ex) {
                NewsProviderException failure = transportFailure(provider, ex);
                LOG.warn("{} transport failure ({}), attempt {}/{}", provider,
                        failure.reason(), attempt, maxAttempts);
                if (!failure.isRetryable() || attempt == maxAttempts) {
                    throw failure;
                }
                pause(provider, attempt, null);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new NewsProviderException(provider, NewsProviderException.Reason.NETWORK,
                        "Interrupted while contacting " + provider, ex);
            }
        }
        // Unreachable: the loop either returns or throws.
        throw new IllegalStateException("retry loop exited without a result");
    }

    private JsonNode parse(String provider, ApiResponse response) {
        String body = response.body();
        if (body.isBlank()) {
            throw new NewsProviderException(provider, NewsProviderException.Reason.BAD_RESPONSE,
                    provider + " returned an empty response");
        }
        try {
            return mapper.readTree(body);
        } catch (JsonProcessingException ex) {
            throw new NewsProviderException(provider, NewsProviderException.Reason.BAD_RESPONSE,
                    provider + " returned malformed JSON", ex);
        }
    }

    private static NewsProviderException statusFailure(String provider, ApiResponse response) {
        int status = response.statusCode();
        NewsProviderException.Reason reason;
        if (status == 401) {
            reason = NewsProviderException.Reason.UNAUTHORIZED;
        } else if (status == 403) {
            // GNews signals "daily quota exhausted" this way; treating it as retryable auth
            // failure would burn the remaining quota instead of telling the user.
            reason = NewsProviderException.Reason.QUOTA_EXCEEDED;
        } else if (status == 429) {
            reason = NewsProviderException.Reason.RATE_LIMITED;
        } else if (status >= 500) {
            reason = NewsProviderException.Reason.SERVER_ERROR;
        } else {
            reason = NewsProviderException.Reason.BAD_RESPONSE;
        }
        return new NewsProviderException(provider, reason,
                provider + " responded with HTTP " + status);
    }

    private static NewsProviderException transportFailure(String provider, IOException ex) {
        if (ex instanceof HttpTimeoutException) {
            return new NewsProviderException(provider, NewsProviderException.Reason.TIMEOUT,
                    "Timed out while contacting " + provider, ex);
        }
        if (ex instanceof ConnectException) {
            return new NewsProviderException(provider, NewsProviderException.Reason.NETWORK,
                    "Could not connect to " + provider, ex);
        }
        return new NewsProviderException(provider, NewsProviderException.Reason.NETWORK,
                "Network error while contacting " + provider, ex);
    }

    /** Waits before the next attempt: {@code Retry-After} when present, else exponential. */
    private void pause(String provider, int attempt, ApiResponse response) {
        Duration wait = retryAfter(response)
                .orElseGet(() -> baseBackoff.multipliedBy(1L << (attempt - 1)));
        if (wait.compareTo(MAX_BACKOFF) > 0) {
            wait = MAX_BACKOFF;
        }
        if (wait.isNegative() || wait.isZero()) {
            return;
        }
        LOG.info("{}: retrying in {} ms", provider, wait.toMillis());
        try {
            sleeper.sleep(wait);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new NewsProviderException(provider, NewsProviderException.Reason.NETWORK,
                    "Interrupted while waiting to retry " + provider, ex);
        }
    }

    /** Reads a delta-seconds {@code Retry-After}; HTTP-date form is ignored deliberately. */
    private static java.util.Optional<Duration> retryAfter(ApiResponse response) {
        if (response == null) {
            return java.util.Optional.empty();
        }
        return response.header("retry-after").flatMap(value -> {
            try {
                long seconds = Long.parseLong(value.trim());
                return seconds < 0
                        ? java.util.Optional.<Duration>empty()
                        : java.util.Optional.of(Duration.ofSeconds(seconds));
            } catch (NumberFormatException ex) {
                return java.util.Optional.empty();
            }
        });
    }

    /** Enforces the per-client minimum interval between requests. */
    private synchronized void throttle() throws InterruptedException {
        if (minInterval.isZero() || minInterval.isNegative()) {
            return;
        }
        Instant now = clock.instant();
        if (lastRequest != null) {
            Duration elapsed = Duration.between(lastRequest, now);
            if (elapsed.compareTo(minInterval) < 0) {
                sleeper.sleep(minInterval.minus(elapsed));
            }
        }
        lastRequest = clock.instant();
    }

    public static final class Builder {

        private final Transport transport;
        private ObjectMapper mapper = Json.mapper();
        private int maxAttempts = DEFAULT_MAX_ATTEMPTS;
        private Duration baseBackoff = Duration.ofMillis(500);
        private Duration minInterval = Duration.ZERO;
        private Sleeper sleeper = duration -> Thread.sleep(duration.toMillis());
        private Clock clock = Clock.systemUTC();

        private Builder(Transport transport) {
            this.transport = Objects.requireNonNull(transport, "transport");
        }

        public Builder objectMapper(ObjectMapper value) {
            this.mapper = Objects.requireNonNull(value, "mapper");
            return this;
        }

        public Builder maxAttempts(int value) {
            if (value < 1) {
                throw new IllegalArgumentException("maxAttempts must be at least 1, was " + value);
            }
            this.maxAttempts = value;
            return this;
        }

        public Builder baseBackoff(Duration value) {
            if (value == null || value.isNegative()) {
                throw new IllegalArgumentException("baseBackoff must not be negative");
            }
            this.baseBackoff = value;
            return this;
        }

        public Builder minInterval(Duration value) {
            if (value == null || value.isNegative()) {
                throw new IllegalArgumentException("minInterval must not be negative");
            }
            this.minInterval = value;
            return this;
        }

        public Builder sleeper(Sleeper value) {
            this.sleeper = Objects.requireNonNull(value, "sleeper");
            return this;
        }

        public Builder clock(Clock value) {
            this.clock = Objects.requireNonNull(value, "clock");
            return this;
        }

        public NewsApiClient build() {
            return new NewsApiClient(this);
        }
    }
}
