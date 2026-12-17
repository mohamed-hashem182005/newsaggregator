package com.newsaggregator.api;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * An immutable HTTP request to a news API.
 *
 * <p>Exists so query strings are built and encoded in exactly one place, and so a request can be
 * logged safely: credentials arrive as ordinary query parameters on both GNews and The Guardian,
 * and {@link #describe()} redacts them. Never log {@link #uri()}.</p>
 */
public final class ApiRequest {

    /** Parameter names that carry credentials, never printed. */
    private static final Set<String> SENSITIVE_PARAMETERS = Set.of(
            "apikey", "api-key", "api_key", "key", "token", "access_token");

    private final String providerName;
    private final URI uri;
    private final Map<String, String> headers;

    private ApiRequest(String providerName, URI uri, Map<String, String> headers) {
        this.providerName = providerName;
        this.uri = uri;
        this.headers = headers;
    }

    public static Builder builder(String providerName, String baseUrl) {
        return new Builder(providerName, baseUrl);
    }

    public String providerName() {
        return providerName;
    }

    public URI uri() {
        return uri;
    }

    public Map<String, String> headers() {
        return headers;
    }

    /** Log-safe description: path and non-sensitive query parameters only. */
    public String describe() {
        StringBuilder text = new StringBuilder(providerName).append(' ').append(uri.getPath());
        String query = redactedQuery();
        if (!query.isEmpty()) {
            text.append('?').append(query);
        }
        return text.toString();
    }

    @Override
    public String toString() {
        return describe();
    }

    private String redactedQuery() {
        String raw = uri.getRawQuery();
        if (raw == null || raw.isBlank()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (String pair : raw.split("&")) {
            if (pair.isBlank()) {
                continue;
            }
            if (!text.isEmpty()) {
                text.append('&');
            }
            int separator = pair.indexOf('=');
            String name = separator < 0 ? pair : pair.substring(0, separator);
            if (isSensitive(name)) {
                text.append(name).append("=***");
            } else {
                text.append(pair);
            }
        }
        return text.toString();
    }

    private static boolean isSensitive(String rawName) {
        return SENSITIVE_PARAMETERS.contains(rawName.toLowerCase(Locale.ROOT));
    }

    public static final class Builder {

        private final String providerName;
        private final String baseUrl;
        private final Map<String, String> parameters = new LinkedHashMap<>();
        private final Map<String, String> headers = new LinkedHashMap<>();

        private Builder(String providerName, String baseUrl) {
            if (providerName == null || providerName.isBlank()) {
                throw new IllegalArgumentException("providerName must not be blank");
            }
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new IllegalArgumentException("baseUrl must not be blank");
            }
            String trimmed = baseUrl.trim();
            while (trimmed.endsWith("/")) {
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }
            URI parsed = URI.create(trimmed);
            if (parsed.getScheme() == null || parsed.getHost() == null) {
                throw new IllegalArgumentException("baseUrl must be an absolute URL: " + baseUrl);
            }
            String scheme = parsed.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) {
                throw new IllegalArgumentException("baseUrl must be http(s): " + baseUrl);
            }
            this.providerName = providerName.trim();
            this.baseUrl = trimmed;
        }

        /**
         * Adds a query parameter. Blank values are skipped so callers can pass optional fields
         * straight through; a repeated name is a programming error, not a provider quirk.
         */
        public Builder query(String name, Object value) {
            if (value == null || name == null || name.isBlank()) {
                return this;
            }
            String text = String.valueOf(value).trim();
            if (text.isEmpty()) {
                return this;
            }
            if (parameters.putIfAbsent(name, text) != null) {
                throw new IllegalStateException("Duplicate query parameter: " + name);
            }
            return this;
        }

        public Builder header(String name, String value) {
            if (name != null && !name.isBlank() && value != null && !value.isBlank()) {
                headers.put(name, value);
            }
            return this;
        }

        public ApiRequest build() {
            StringBuilder url = new StringBuilder(baseUrl);
            if (!parameters.isEmpty()) {
                url.append('?');
                boolean first = true;
                for (Map.Entry<String, String> entry : parameters.entrySet()) {
                    if (!first) {
                        url.append('&');
                    }
                    first = false;
                    url.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
                }
            }
            return new ApiRequest(
                    providerName,
                    URI.create(url.toString()),
                    Collections.unmodifiableMap(new LinkedHashMap<>(headers)));
        }

        /** Form encoding, but spaces as {@code %20} so the URI stays readable and portable. */
        private static String encode(String value) {
            return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
        }
    }
}
