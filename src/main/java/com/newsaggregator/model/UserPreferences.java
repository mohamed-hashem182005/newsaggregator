package com.newsaggregator.model;

import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.util.IsoCodes;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Everything the user has chosen, as one immutable snapshot.
 *
 * <p>Being a record means {@code UserSettingsManager} can detect "nothing changed" with
 * {@code equals} and skip notifying the UI and writing to the database. Updates are expressed as
 * {@code with*} copies rather than setters, so no caller can mutate shared state.</p>
 */
public record UserPreferences(
        ThemeMode theme,
        String language,
        String country,
        Set<NewsCategory> preferredCategories,
        Set<String> preferredSources) {

    public static final String DEFAULT_LANGUAGE = "en";
    public static final String DEFAULT_COUNTRY = "us";

    public UserPreferences {
        theme = theme == null ? ThemeMode.LIGHT : theme;
        language = IsoCodes.language(language == null ? DEFAULT_LANGUAGE : language);
        country = IsoCodes.country(country == null ? DEFAULT_COUNTRY : country);
        preferredCategories = immutableCategories(preferredCategories);
        preferredSources = immutableSources(preferredSources);
    }

    public static UserPreferences defaults() {
        return new UserPreferences(ThemeMode.LIGHT, DEFAULT_LANGUAGE, DEFAULT_COUNTRY, Set.of(), Set.of());
    }

    /** True when the user has not narrowed down categories yet — show everything. */
    public boolean hasCategoryPreferences() {
        return !preferredCategories.isEmpty();
    }

    public boolean hasSourcePreferences() {
        return !preferredSources.isEmpty();
    }

    public boolean prefers(NewsCategory category) {
        return category != null && preferredCategories.contains(category);
    }

    public boolean prefersSource(String sourceName) {
        if (sourceName == null) {
            return false;
        }
        return preferredSources.stream().anyMatch(name -> name.equalsIgnoreCase(sourceName.trim()));
    }

    public UserPreferences withTheme(ThemeMode value) {
        return new UserPreferences(value, language, country, preferredCategories, preferredSources);
    }

    public UserPreferences withLanguage(String value) {
        return new UserPreferences(theme, value, country, preferredCategories, preferredSources);
    }

    public UserPreferences withCountry(String value) {
        return new UserPreferences(theme, language, value, preferredCategories, preferredSources);
    }

    public UserPreferences withCategories(Collection<NewsCategory> value) {
        return new UserPreferences(theme, language, country, toSet(value), preferredSources);
    }

    public UserPreferences withSources(Collection<String> value) {
        return new UserPreferences(theme, language, country, preferredCategories, toSet(value));
    }

    public UserPreferences toggleCategory(NewsCategory category) {
        Objects.requireNonNull(category, "category");
        Set<NewsCategory> updated = new LinkedHashSet<>(preferredCategories);
        if (!updated.remove(category)) {
            updated.add(category);
        }
        return withCategories(updated);
    }

    public UserPreferences addSource(String sourceName) {
        Set<String> updated = new LinkedHashSet<>(preferredSources);
        updated.add(Objects.requireNonNull(sourceName, "sourceName"));
        return withSources(updated);
    }

    public UserPreferences removeSource(String sourceName) {
        Set<String> updated = new LinkedHashSet<>(preferredSources);
        updated.removeIf(name -> name.equalsIgnoreCase(Objects.requireNonNull(sourceName, "sourceName").trim()));
        return withSources(updated);
    }

    private static Set<NewsCategory> immutableCategories(Collection<NewsCategory> values) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(toSet(values)));
    }

    /**
     * Source names are free text from providers, so they are de-duplicated case-insensitively
     * while keeping the spelling the publisher actually uses.
     */
    private static Set<String> immutableSources(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        Map<String, String> unique = new LinkedHashMap<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String trimmed = value.trim();
            unique.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(unique.values()));
    }

    private static <T> Set<T> toSet(Collection<T> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        Set<T> set = new LinkedHashSet<>();
        for (T value : values) {
            if (value != null) {
                set.add(value);
            }
        }
        return set;
    }
}
