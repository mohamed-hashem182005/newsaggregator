package com.newsaggregator.repository;

import com.newsaggregator.model.UserPreferences;

import java.util.Optional;

/**
 * Persists and restores the user's preferences (theme, language, country, categories, sources).
 */
public interface UserPreferencesRepository {

    /** Returns the stored preferences, or empty when none have been saved yet. */
    Optional<UserPreferences> load();

    /** Saves {@code preferences} atomically, replacing preferred categories and sources. */
    void save(UserPreferences preferences);
}
