package com.newsaggregator.util;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Produces a comparison key for article URLs so the same story arriving from two providers is
 * stored once.
 *
 * <p>This is deliberately <em>not</em> a URL for display or navigation — it is only ever compared
 * to another key. The key drops the scheme (so http and https collapse), lower-cases the host,
 * removes {@code www.}, strips the fragment and the trailing slash, and discards known tracking
 * parameters before sorting what is left.</p>
 *
 * <p>An empty result means "no usable URL", never "matches everything".</p>
 */
public final class UrlNormalizer {

    /** Parameters that identify a campaign, a click or a social share — never the article. */
    private static final Set<String> TRACKING_PARAMS = Set.of(
            "fbclid", "gclid", "gclsrc", "dclid", "msclkid", "twclid", "igshid",
            "mc_cid", "mc_eid", "mkt_tok", "ref_src", "ref_url", "cmpid", "ocid",
            "ns_campaign", "ns_mchannel", "ns_source", "ito", "smid", "smtyp",
            "yclid", "_hsenc", "_hsmi", "vero_id");

    private UrlNormalizer() {
        // utility
    }

    /**
     * @return a stable comparison key, or {@code null} when the input is blank or not an
     *         absolute http(s) URL
     */
    public static String comparisonKey(String rawUrl) {
        if (rawUrl == null) {
            return null;
        }
        String trimmed = rawUrl.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            // Unparseable but non-empty: still a usable identifier, just not a comparable one.
            return trimmed;
        }

        String scheme = uri.getScheme();
        if (scheme == null) {
            return trimmed;
        }
        scheme = scheme.toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return null;
        }

        String host = uri.getHost();
        if (host == null) {
            return trimmed;
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) {
            host = host.substring(4);
        }

        StringBuilder key = new StringBuilder(host);
        int port = uri.getPort();
        if (port != -1 && !isDefaultPort(scheme, port)) {
            key.append(':').append(port);
        }
        key.append(trimTrailingSlash(uri.getPath()));

        String query = withoutTracking(uri.getRawQuery());
        if (query != null) {
            key.append('?').append(query);
        }
        return key.toString();
    }

    /** Sorts and filters a raw query string, returning {@code null} when nothing survives. */
    private static String withoutTracking(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        List<String> kept = new ArrayList<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isBlank()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String name = (separator < 0 ? pair : pair.substring(0, separator))
                    .toLowerCase(Locale.ROOT);
            if (name.isBlank() || isTracking(name)) {
                continue;
            }
            kept.add(pair);
        }
        if (kept.isEmpty()) {
            return null;
        }
        kept.sort(Comparator.naturalOrder());
        return String.join("&", kept);
    }

    private static boolean isTracking(String name) {
        return name.startsWith("utm_") || TRACKING_PARAMS.contains(name);
    }

    private static boolean isDefaultPort(String scheme, int port) {
        return ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
    }

    private static String trimTrailingSlash(String path) {
        if (path == null) {
            return "";
        }
        int end = path.length();
        while (end > 1 && path.charAt(end - 1) == '/') {
            end--;
        }
        return path.substring(0, end);
    }
}
