package com.newsaggregator.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * A raw HTTP response, transport-independent.
 *
 * <p>Small enough to fake in tests, which is what keeps the provider tests off the network. Header
 * names are lower-cased on construction so lookups are case-insensitive as they are on the wire.</p>
 *
 * @param statusCode the HTTP status code
 * @param body       the body, never {@code null} but possibly empty
 * @param headers    response headers keyed by lower-cased name, never {@code null}
 */
public record ApiResponse(int statusCode, String body, Map<String, String> headers) {

    public ApiResponse {
        body = body == null ? "" : body;
        Map<String, String> normalised = new LinkedHashMap<>();
        if (headers != null) {
            headers.forEach((name, value) -> {
                if (name != null && value != null) {
                    normalised.put(name.toLowerCase(Locale.ROOT), value);
                }
            });
        }
        headers = Collections.unmodifiableMap(normalised);
    }

    public static ApiResponse of(int statusCode, String body) {
        return new ApiResponse(statusCode, body, Map.of());
    }

    public static ApiResponse of(int statusCode, String body, Map<String, String> headers) {
        return new ApiResponse(statusCode, body, headers);
    }

    public boolean isSuccessful() {
        return statusCode >= 200 && statusCode < 300;
    }

    public Optional<String> header(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(headers.get(name.toLowerCase(Locale.ROOT)));
    }
}
