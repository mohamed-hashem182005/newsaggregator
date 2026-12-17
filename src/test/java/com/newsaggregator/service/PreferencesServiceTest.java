package com.newsaggregator.service;

import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.database.DatabaseException;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.repository.UserPreferencesRepository;
import com.newsaggregator.singleton.UserSettingsManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreferencesServiceTest {

    private UserSettingsManager settings;
    private UserPreferences initial;

    @BeforeEach
    void setUp() {
        settings = UserSettingsManager.getInstance();
        initial = settings.preferences();
        settings.load(UserPreferences.defaults());
    }

    @AfterEach
    void tearDown() {
        settings.load(initial);
    }

    @Test
    @DisplayName("first launch seeds the database with the packaged defaults and loads them")
    void seedsFallbackWhenEmpty() {
        UserPreferences fallback = new UserPreferences(ThemeMode.DARK, "de", "de",
                Set.of(NewsCategory.TECHNOLOGY), Set.of("Signal Review"));
        FakeRepository repository = new FakeRepository();
        PreferencesService service = new PreferencesService(repository, settings);

        UserPreferences active = service.restoreOrSeed(fallback);

        assertEquals(fallback, active);
        assertEquals(Optional.of(fallback), repository.load());
        assertEquals(fallback, settings.preferences());
        assertEquals(1, repository.saveCount());
    }

    @Test
    @DisplayName("restore prefers stored preferences and does not overwrite them")
    void restoresStoredPreferences() {
        UserPreferences stored = new UserPreferences(ThemeMode.DARK, "fr", "ca",
                Set.of(NewsCategory.SPORTS), Set.of("Harbour Post"));
        UserPreferences fallback = UserPreferences.defaults();
        FakeRepository repository = new FakeRepository(stored);
        PreferencesService service = new PreferencesService(repository, settings);

        UserPreferences active = service.restoreOrSeed(fallback);

        assertEquals(stored, active);
        assertEquals(stored, settings.preferences());
        assertEquals(0, repository.saveCount());
    }

    @Test
    @DisplayName("repository failures while restoring propagate so startup can degrade safely")
    void restorePropagatesFailure() {
        UserPreferencesRepository failing = new UserPreferencesRepository() {
            @Override
            public Optional<UserPreferences> load() {
                throw new DatabaseException("disk unavailable");
            }

            @Override
            public void save(UserPreferences preferences) {
                throw new DatabaseException("disk unavailable");
            }
        };
        PreferencesService service = new PreferencesService(failing, settings);

        assertThrows(DatabaseException.class, () -> service.restoreOrSeed(UserPreferences.defaults()));
        assertEquals(UserPreferences.defaults(), settings.preferences());
    }

    @Test
    @DisplayName("save persists synchronously on the caller's thread")
    void saveIsSynchronous() {
        FakeRepository repository = new FakeRepository();
        PreferencesService service = new PreferencesService(repository, settings);
        UserPreferences target = UserPreferences.defaults().withTheme(ThemeMode.DARK);

        service.save(target);

        assertEquals(Optional.of(target), repository.load());
    }

    @Test
    @DisplayName("auto-save persists every change off-thread in order")
    void autoSavePersistsChangesInOrder() throws Exception {
        FakeRepository repository = new FakeRepository();
        PreferencesService service = new PreferencesService(repository, settings);
        service.restoreOrSeed(UserPreferences.defaults());
        service.enableAutoSave(null);

        settings.setTheme(ThemeMode.DARK);
        settings.setLanguage("fr");
        settings.toggleCategory(NewsCategory.TECHNOLOGY);

        waitUntil(() -> repository.saveCount() >= 4, 3000);
        List<UserPreferences> snapshots = repository.saveSnapshots();
        assertEquals(4, snapshots.size());
        assertEquals(ThemeMode.LIGHT, snapshots.get(0).theme(), "initial seed");
        assertEquals(ThemeMode.DARK, snapshots.get(1).theme());
        assertEquals("fr", snapshots.get(2).language());
        assertEquals(ThemeMode.DARK, snapshots.get(2).theme());
        assertEquals(Set.of(NewsCategory.TECHNOLOGY), snapshots.get(3).preferredCategories());
        assertEquals("fr", snapshots.get(3).language());
        assertEquals(ThemeMode.DARK, snapshots.get(3).theme());
        assertEquals(snapshots.get(3), repository.load().orElseThrow());

        service.close();
    }

    @Test
    @DisplayName("auto-save reports persistence errors to the callback")
    void autoSaveReportsErrors() throws Exception {
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch reported = new CountDownLatch(1);
        UserPreferencesRepository failing = new UserPreferencesRepository() {
            @Override
            public Optional<UserPreferences> load() {
                return Optional.empty();
            }

            @Override
            public void save(UserPreferences preferences) {
                throw new DatabaseException("write failed");
            }
        };
        PreferencesService service = new PreferencesService(failing, settings);
        service.enableAutoSave(throwable -> {
            error.set(throwable);
            reported.countDown();
        });

        settings.setTheme(ThemeMode.DARK);

        assertTrue(reported.await(3, TimeUnit.SECONDS));
        assertNotNull(error.get());
        assertTrue(error.get() instanceof DatabaseException);
        service.close();
    }

    @Test
    @DisplayName("closing flushes queued writes and stops listening for further changes")
    void closeFlushesAndStopsListening() throws Exception {
        CountDownLatch writerStarted = new CountDownLatch(1);
        CountDownLatch releaseWriter = new CountDownLatch(1);
        List<UserPreferences> saved = new CopyOnWriteArrayList<>();
        UserPreferencesRepository slow = new UserPreferencesRepository() {
            @Override
            public Optional<UserPreferences> load() {
                return Optional.empty();
            }

            @Override
            public void save(UserPreferences preferences) {
                writerStarted.countDown();
                try {
                    releaseWriter.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                saved.add(preferences);
            }
        };
        PreferencesService service = new PreferencesService(slow, settings);
        service.enableAutoSave(null);
        settings.setTheme(ThemeMode.DARK);

        assertTrue(writerStarted.await(2, TimeUnit.SECONDS));
        Thread closer = new Thread(service::close, "test-closer");
        closer.start();
        releaseWriter.countDown();
        closer.join(4000);
        assertFalse(closer.isAlive(), "close should wait for the queued write");
        assertEquals(List.of(settings.preferences()), saved);

        settings.setLanguage("de");
        Thread.sleep(150);
        assertEquals(1, saved.size(), "no writes after close");
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition, long timeoutMs)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("Condition was not met within " + timeoutMs + " ms");
            }
            Thread.sleep(15);
        }
    }

    /** In-memory fake repository recording every saved snapshot. */
    private static final class FakeRepository implements UserPreferencesRepository {

        private UserPreferences stored;
        private final List<UserPreferences> saves = new ArrayList<>();

        FakeRepository() {
        }

        FakeRepository(UserPreferences stored) {
            this.stored = stored;
        }

        @Override
        public synchronized Optional<UserPreferences> load() {
            return Optional.ofNullable(stored);
        }

        @Override
        public synchronized void save(UserPreferences preferences) {
            saves.add(preferences);
            stored = preferences;
        }

        synchronized int saveCount() {
            return saves.size();
        }

        synchronized List<UserPreferences> saveSnapshots() {
            return List.copyOf(saves);
        }
    }
}
