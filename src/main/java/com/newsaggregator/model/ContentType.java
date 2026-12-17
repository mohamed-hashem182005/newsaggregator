package com.newsaggregator.model;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * What the publisher says the item is.
 *
 * <p>Providers disagree on vocabulary (The Guardian uses {@code article}, {@code liveblog},
 * {@code gallery}; GNews has no notion at all), so mapping is normalised here instead of in every
 * mapper. Anything unrecognised becomes {@link #UNKNOWN} rather than throwing — a missing type
 * must never cost the user an article.</p>
 */
public enum ContentType {

    NEWS("Article"),
    OPINION("Opinion"),
    ANALYSIS("Analysis"),
    LIVE("Live"),
    VIDEO("Video"),
    AUDIO("Audio"),
    GALLERY("Gallery"),
    INTERACTIVE("Interactive"),
    UNKNOWN("Story");

    private static final Map<String, ContentType> BY_PROVIDER_TYPE = Map.ofEntries(
            Map.entry("article", NEWS),
            Map.entry("news", NEWS),
            Map.entry("opinion", OPINION),
            Map.entry("comment", OPINION),
            Map.entry("analysis", ANALYSIS),
            Map.entry("feature", ANALYSIS),
            Map.entry("liveblog", LIVE),
            Map.entry("live", LIVE),
            Map.entry("video", VIDEO),
            Map.entry("audio", AUDIO),
            Map.entry("podcast", AUDIO),
            Map.entry("gallery", GALLERY),
            Map.entry("picture", GALLERY),
            Map.entry("interactive", INTERACTIVE));

    private final String label;

    ContentType(String label) {
        this.label = label;
    }

    /** Short, human-readable label for the UI. */
    public String label() {
        return label;
    }

    /** Maps a provider-specific type string; never returns {@code null}. */
    public static ContentType fromProviderType(String providerType) {
        if (providerType == null || providerType.isBlank()) {
            return UNKNOWN;
        }
        ContentType type = BY_PROVIDER_TYPE.get(providerType.trim().toLowerCase(Locale.ROOT));
        return Objects.requireNonNullElse(type, UNKNOWN);
    }

    public boolean isReadable() {
        return this == NEWS || this == OPINION || this == ANALYSIS;
    }
}
