package com.newsaggregator.singleton;

import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * The single source of truth for user preferences at runtime.
 *
 * <p>Preferences are immutable ({@link UserPreferences}), so every change is an explicit
 * transition: callers describe the new state with a {@code with*} copy, this manager publishes it,
 * and observers react. That gives exactly one write path — which is what makes persisting to
 * SQLite in a later phase a two-line change instead of a hunt through controllers.</p>
 *
 * <p>Deliberately narrow: it holds state and notifies. It does not read or write the database,
 * and it does not touch JavaFX, so it is safe to call from any thread. Listeners are notified
 * outside the lock and a throwing listener cannot stop the others.</p>
 */
public final class UserSettingsManager {

    private static final Logger LOG = LoggerFactory.getLogger(UserSettingsManager.class);
    private static final UserSettingsManager INSTANCE = new UserSettingsManager();

    private final List<Consumer<UserPreferences>> listeners = new CopyOnWriteArrayList<>();

    private volatile UserPreferences preferences = UserPreferences.defaults();

    private UserSettingsManager() {
        // singleton
    }

    public static UserSettingsManager getInstance() {
        return INSTANCE;
    }

    public UserPreferences preferences() {
        return preferences;
    }

    /**
     * Applies a change and notifies listeners when the result actually differs.
     *
     * @return the current preferences after the call
     */
    public UserPreferences update(UnaryOperator<UserPreferences> change) {
        Objects.requireNonNull(change, "change");
        UserPreferences updated;
        synchronized (this) {
            UserPreferences candidate = Objects.requireNonNull(
                    change.apply(preferences), "change must not return null");
            if (candidate.equals(preferences)) {
                return preferences;
            }
            preferences = candidate;
            updated = candidate;
        }
        notifyListeners(updated);
        return updated;
    }

    /** Restores persisted values at startup (Phase 6) and notifies observers. */
    public UserPreferences load(UserPreferences restored) {
        Objects.requireNonNull(restored, "restored");
        UserPreferences previous;
        synchronized (this) {
            previous = preferences;
            preferences = restored;
        }
        if (!previous.equals(restored)) {
            notifyListeners(restored);
        }
        return restored;
    }

    public void setTheme(ThemeMode theme) {
        update(current -> current.withTheme(theme));
    }

    public void toggleTheme() {
        update(current -> current.withTheme(current.theme().opposite()));
    }

    public void setLanguage(String language) {
        update(current -> current.withLanguage(language));
    }

    public void setCountry(String country) {
        update(current -> current.withCountry(country));
    }

    public void toggleCategory(NewsCategory category) {
        Objects.requireNonNull(category, "category");
        update(current -> current.toggleCategory(category));
    }

    public void addSource(String sourceName) {
        update(current -> current.addSource(sourceName));
    }

    public void removeSource(String sourceName) {
        update(current -> current.removeSource(sourceName));
    }

    /** Registers an observer of preference changes. */
    public void addListener(Consumer<UserPreferences> listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void removeListener(Consumer<UserPreferences> listener) {
        listeners.remove(listener);
    }

    public void resetToDefaults() {
        load(UserPreferences.defaults());
    }

    /** Restores pristine state between tests. Package-private on purpose. */
    static void resetForTests() {
        INSTANCE.listeners.clear();
        synchronized (INSTANCE) {
            INSTANCE.preferences = UserPreferences.defaults();
        }
    }

    private void notifyListeners(UserPreferences updated) {
        for (Consumer<UserPreferences> listener : listeners) {
            try {
                listener.accept(updated);
            } catch (RuntimeException ex) {
                // One broken observer must not corrupt the others or the stored state.
                LOG.warn("Preference listener failed", ex);
            }
        }
    }
}
