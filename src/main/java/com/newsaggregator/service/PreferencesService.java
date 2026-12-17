package com.newsaggregator.service;

import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.repository.UserPreferencesRepository;
import com.newsaggregator.singleton.UserSettingsManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Bridges {@link UserSettingsManager} and {@link UserPreferencesRepository}.
 *
 * <p>On startup, {@link #restoreOrSeed(UserPreferences)} loads persisted preferences into the
 * settings manager (or seeds the packaged defaults on first launch). Afterwards,
 * {@link #enableAutoSave(Consumer)} listens to the manager's single write path and persists every
 * change sequentially on a background thread so the JavaFX thread never waits on SQLite.</p>
 */
public final class PreferencesService implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(PreferencesService.class);
    private static final Duration SHUTDOWN_WAIT = Duration.ofSeconds(3);

    private final UserPreferencesRepository repository;
    private final UserSettingsManager settings;
    private final ExecutorService writer;
    private Consumer<UserPreferences> listener;

    public PreferencesService(UserPreferencesRepository repository, UserSettingsManager settings) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.writer = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "preferences-persister");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Restores saved preferences into {@link UserSettingsManager}, or saves {@code fallback} when
     * no preferences exist yet.
     */
    public UserPreferences restoreOrSeed(UserPreferences fallback) {
        Objects.requireNonNull(fallback, "fallback");
        Optional<UserPreferences> stored = repository.load();
        UserPreferences active = stored.orElse(fallback);
        if (stored.isEmpty()) {
            repository.save(active);
        }
        settings.load(active);
        return active;
    }

    /** Persists {@code preferences} synchronously on the caller's thread. */
    public void save(UserPreferences preferences) {
        repository.save(Objects.requireNonNull(preferences, "preferences"));
    }

    /**
     * Subscribes to {@link UserSettingsManager} so every subsequent change is persisted off the
     * JavaFX thread in strict order.
     */
    public void enableAutoSave(Consumer<Throwable> onError) {
        if (listener != null) {
            return;
        }
        listener = preferences -> writer.submit(() -> {
            try {
                repository.save(preferences);
            } catch (RuntimeException ex) {
                LOG.warn("Could not persist user preferences", ex);
                if (onError != null) {
                    try {
                        onError.accept(ex);
                    } catch (RuntimeException callbackError) {
                        LOG.warn("Preference error callback failed", callbackError);
                    }
                }
            }
        });
        settings.addListener(listener);
    }

    /**
     * Stops accepting updates and waits briefly for queued writes, so closing the app right after
     * a settings change does not lose it.
     */
    @Override
    public void close() {
        if (listener != null) {
            settings.removeListener(listener);
            listener = null;
        }
        writer.shutdown();
        try {
            if (!writer.awaitTermination(SHUTDOWN_WAIT.toMillis(), TimeUnit.MILLISECONDS)) {
                writer.shutdownNow();
            }
        } catch (InterruptedException ex) {
            writer.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
