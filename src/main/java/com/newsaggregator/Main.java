package com.newsaggregator;

import com.newsaggregator.config.AppConfig;
import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.controller.AppShellController;
import com.newsaggregator.database.SqliteDatabase;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.repository.impl.SqliteBookmarkRepository;
import com.newsaggregator.repository.impl.SqliteUserPreferencesRepository;
import com.newsaggregator.service.BookmarkService;
import com.newsaggregator.service.NewsService;
import com.newsaggregator.service.PreferencesService;
import com.newsaggregator.service.ThemeService;
import com.newsaggregator.singleton.UserSettingsManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * JavaFX entry point and composition root.
 *
 * <p>Opens the per-user SQLite database, restores persisted preferences before the scene is
 * themed, injects the services into the application shell, and closes the persistence layer after
 * queued preference writes have flushed. No network access happens during startup; providers are
 * only configured.</p>
 */
public final class Main extends Application {

    private static final Logger LOG = LoggerFactory.getLogger(Main.class);

    private static final double START_WIDTH = 1280;
    private static final double START_HEIGHT = 800;
    private static final double MIN_WIDTH = 1024;
    private static final double MIN_HEIGHT = 640;

    private AppShellController controller;
    private SqliteDatabase database;
    private PreferencesService preferencesService;
    private UserSettingsManager settings;
    private ThemeService themeService;
    private Consumer<UserPreferences> themeListener;

    @Override
    public void start(Stage stage) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) ->
                LOG.error("Uncaught error on thread {}", thread.getName(), error));

        settings = UserSettingsManager.getInstance();
        UserPreferences fallback = packagedDefaults();

        Persistence persistence = openPersistence();
        database = persistence.database();
        boolean storageDegraded = persistence.degraded();

        SqliteUserPreferencesRepository preferencesRepository =
                new SqliteUserPreferencesRepository(database);
        BookmarkService bookmarkService =
                new BookmarkService(new SqliteBookmarkRepository(database));
        preferencesService = new PreferencesService(preferencesRepository, settings);

        try {
            preferencesService.restoreOrSeed(fallback);
        } catch (RuntimeException ex) {
            LOG.error("Could not restore saved preferences; using packaged defaults for this session", ex);
            settings.load(fallback);
            storageDegraded = true;
        }

        FXMLLoader loader = new FXMLLoader(Main.class.getResource("/fxml/app-shell.fxml"));
        if (loader.getLocation() == null) {
            throw new IllegalStateException("Unable to locate /fxml/app-shell.fxml on the classpath");
        }

        Parent root = loader.load();
        controller = loader.getController();

        Scene scene = new Scene(root, START_WIDTH, START_HEIGHT);

        // The theme service owns stylesheet application so no controller sets styles ad hoc.
        themeService = new ThemeService();
        themeService.attach(scene, settings.preferences().theme());

        // A settings change is the only way a theme change reaches the scene.
        themeListener = preferences -> themeService.apply(preferences.theme());
        settings.addListener(themeListener);

        // Composition root for the news layer: chooses live or sample providers, registers them
        // with the shared fetcher. No network access happens here, only configuration reading.
        NewsService newsService = NewsService.createDefault();
        LOG.info("News providers ready: {}", newsService.providerSummary());

        controller.init(settings, newsService, bookmarkService);

        // Every preference change after startup is persisted sequentially off the JavaFX thread.
        preferencesService.enableAutoSave(error -> Platform.runLater(() ->
                controller.reportStatus("Could not save preferences")));

        stage.setTitle(AppConfig.get("app.name", "News Aggregator"));
        stage.setMinWidth(MIN_WIDTH);
        stage.setMinHeight(MIN_HEIGHT);
        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();
        Platform.runLater(controller::focusSearch);

        if (storageDegraded) {
            Platform.runLater(() -> controller.reportStatus(
                    "Storage unavailable \u2014 changes won't be saved this session"));
        }

        LOG.info("{} {} started", AppConfig.get("app.name", "News Aggregator"), AppConfig.version());
        LOG.info("Active theme: {}", settings.preferences().theme());
        LOG.info("Database: {}", storageDegraded
                ? "in-memory fallback"
                : SqliteDatabase.defaultPath());
    }

    @Override
    public void stop() {
        try {
            if (controller != null) {
                controller.shutdown();
            }
        } catch (RuntimeException ex) {
            LOG.warn("Error while shutting down controllers", ex);
        }
        try {
            if (settings != null && themeListener != null) {
                settings.removeListener(themeListener);
                themeListener = null;
            }
        } catch (RuntimeException ex) {
            LOG.warn("Error while detaching theme listener", ex);
        }
        try {
            if (preferencesService != null) {
                preferencesService.close();
            }
        } catch (RuntimeException ex) {
            LOG.warn("Error while flushing preferences", ex);
        }
        try {
            if (database != null) {
                database.close();
            }
        } catch (RuntimeException ex) {
            LOG.warn("Error while closing the database", ex);
        }
        LOG.info("{} stopped", AppConfig.get("app.name", "News Aggregator"));
    }

    private static UserPreferences packagedDefaults() {
        String theme = AppConfig.get("ui.theme.default", ThemeMode.LIGHT.name());
        String language = AppConfig.get("news.default.language", UserPreferences.DEFAULT_LANGUAGE);
        String country = AppConfig.get("news.default.country", UserPreferences.DEFAULT_COUNTRY);
        return UserPreferences.defaults()
                .withTheme(ThemeMode.fromName(theme))
                .withLanguage(language)
                .withCountry(country);
    }

    private static Persistence openPersistence() {
        try {
            return new Persistence(SqliteDatabase.open(SqliteDatabase.defaultPath()), false);
        } catch (RuntimeException ex) {
            LOG.warn("Could not open {}; falling back to an in-memory database for this session",
                    SqliteDatabase.defaultPath(), ex);
            return new Persistence(SqliteDatabase.openInMemory(), true);
        }
    }

    private record Persistence(SqliteDatabase database, boolean degraded) {
        Persistence {
            Objects.requireNonNull(database, "database");
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
