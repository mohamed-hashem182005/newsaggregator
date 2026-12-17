package com.newsaggregator.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalises the language and country codes the news APIs expect.
 *
 * <p>Both are ISO codes, both are two letters, and both must be lower case in a query string.
 * Validating in one place keeps the model, the query object and the settings screen consistent —
 * and turns a typo into a clear error instead of a silently empty result set.</p>
 */
public final class IsoCodes {

    private static final Pattern TWO_LETTERS = Pattern.compile("[a-z]{2}");

    private IsoCodes() {
        // utility
    }

    /** ISO 639-1 language code, lower case. */
    public static String language(String raw) {
        return twoLetters(raw, "language");
    }

    /** ISO 3166-1 alpha-2 country code, lower case. */
    public static String country(String raw) {
        return twoLetters(raw, "country");
    }

    public static boolean isValidLanguage(String raw) {
        return raw != null && TWO_LETTERS.matcher(raw.trim().toLowerCase(Locale.ROOT)).matches();
    }

    public static boolean isValidCountry(String raw) {
        return isValidLanguage(raw);
    }

    private static String twoLetters(String raw, String field) {
        if (raw == null) {
            throw new IllegalArgumentException("ISO " + field + " code must not be null");
        }
        String normalised = raw.trim().toLowerCase(Locale.ROOT);
        if (!TWO_LETTERS.matcher(normalised).matches()) {
            throw new IllegalArgumentException(
                    "Not a two-letter ISO " + field + " code: '" + raw + "'");
        }
        return normalised;
    }
}
