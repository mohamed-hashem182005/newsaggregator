package com.newsaggregator.controller;

import com.newsaggregator.config.AppConfig;
import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.service.BookmarkService;
import com.newsaggregator.service.NewsService;
import com.newsaggregator.singleton.UserSettingsManager;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Controller for the application shell.
 *
 * <p>Owns the chrome — theme switching, sidebar navigation state, the status pill and refresh — and
 * hosts the five content surfaces: Dashboard, Discover, Bookmarks, Categories and Settings. Each
 * surface owns its own data flow; this class only selects which one is visible and passes along
 * short feedback messages.</p>
 */
public final class AppShellController {

    /* Feather-style 24x24 icon outlines (MIT licensed), stroke rendered by CSS. */
    private static final String ICON_MOON = "M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z";
    private static final String ICON_SUN = "M12 17a5 5 0 1 0 0-10 5 5 0 0 0 0 10z "
            + "M12 1v2 M12 21v2 M4.22 4.22l1.42 1.42 M18.36 18.36l1.42 1.42 "
            + "M1 12h2 M21 12h2 M4.22 19.78l1.42-1.42 M18.36 5.64l1.42-1.42";

    private static final String NAV_ACTIVE = "nav-button-active";
    private static final PseudoClass FOCUS_WITHIN = PseudoClass.getPseudoClass("focus-within");
    private static final Duration FEEDBACK_TIME = Duration.seconds(2.6);
    private static final Duration STATUS_TIME = Duration.seconds(3.5);

    private enum Destination {
        HOME, DISCOVER, BOOKMARKS, CATEGORIES, SETTINGS
    }

    @FXML private HBox searchBox;
    @FXML private TextField searchField;
    @FXML private ToggleButton themeToggle;
    @FXML private SVGPath themeIcon;
    @FXML private Button refreshButton;
    @FXML private Label statusLabel;
    @FXML private Label footerVersion;

    @FXML private Button navHome;
    @FXML private Button navDiscover;
    @FXML private Button navBookmarks;
    @FXML private Button navCategories;
    @FXML private Button navSettings;

    @FXML private Node dashboard;
    @FXML private Node discover;
    @FXML private Node bookmarks;
    @FXML private Node categories;
    @FXML private Node settingsView;

    @FXML private DashboardController dashboardController;
    @FXML private DiscoverController discoverController;
    @FXML private BookmarksController bookmarksController;
    @FXML private CategoriesController categoriesController;
    @FXML private SettingsController settingsViewController;

    private final Tooltip themeTooltip = new Tooltip();
    private final PauseTransition feedbackTimer = new PauseTransition(FEEDBACK_TIME);
    private final PauseTransition statusTimer = new PauseTransition(STATUS_TIME);
    private List<Button> navButtons;
    private UserSettingsManager settings;
    private Consumer<UserPreferences> settingsListener;
    private Destination activeDestination = Destination.HOME;
    private boolean suppressSearchListener;

    @FXML
    private void initialize() {
        navButtons = List.of(navHome, navDiscover, navBookmarks, navCategories, navSettings);
        footerVersion.setText("Version " + AppConfig.version());

        themeToggle.setTooltip(themeTooltip);
        refreshButton.setAccessibleText("Refresh news");
        searchField.setAccessibleText("Search news");
        searchField.setTooltip(new Tooltip("Search articles, topics and sources"));
        searchField.focusedProperty().addListener((observable, wasFocused, focused) ->
                searchBox.pseudoClassStateChanged(FOCUS_WITHIN, focused));
        // The magnifier and the padding around the text field are part of the visual search bar,
        // so clicking anywhere in the box should focus the field instead of swallowing the click.
        searchBox.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (!isWithinSearchField(event.getTarget())) {
                searchField.requestFocus();
                searchField.positionCaret(searchField.getText() == null ? 0 : searchField.getText().length());
            }
        });

        feedbackTimer.setOnFinished(event -> refreshButton.setDisable(false));
        statusTimer.setOnFinished(event -> {
            statusLabel.setVisible(false);
            statusLabel.setManaged(false);
        });
    }

    /**
     * Called by {@code Main} after FXML loading so settings and services are injected, not looked
     * up.
     */
    public void init(UserSettingsManager settings, NewsService newsService,
                     BookmarkService bookmarkService) {
        this.settings = Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(newsService, "newsService");
        Objects.requireNonNull(bookmarkService, "bookmarkService");

        syncThemePresentation(settings.preferences().theme());
        settingsListener = preferences -> syncThemePresentation(preferences.theme());
        settings.addListener(settingsListener);

        dashboardController.init(settings, newsService, bookmarkService,
                this::showStatus, searchField::clear);
        discoverController.init(this::openCategoryFromDiscover, this::openTopicFromDiscover);
        bookmarksController.init(bookmarkService, this::showStatus, this::navigateHome);
        categoriesController.init(settings, this::showStatus);
        settingsViewController.init(settings, this::showStatus);

        searchField.textProperty().addListener((observable, previous, text) -> {
            if (suppressSearchListener) {
                return;
            }
            boolean hasQuery = text != null && !text.isBlank();
            if (hasQuery && activeDestination != Destination.HOME) {
                selectDestination(Destination.HOME);
            }
            dashboardController.setSearchQuery(text);
        });

        // Dashboard is the landing surface; every other screen starts hidden.
        activeDestination = Destination.HOME;
        showOnly(dashboard);
    }

    /** Focuses the search field once the stage is actually showing. */
    public void focusSearch() {
        if (searchField != null) {
            searchField.requestFocus();
        }
    }

    /** Releases controller workers and listeners on application shutdown. */
    public void shutdown() {
        if (settings != null && settingsListener != null) {
            settings.removeListener(settingsListener);
            settingsListener = null;
        }
        if (dashboardController != null) {
            dashboardController.shutdown();
        }
        if (bookmarksController != null) {
            bookmarksController.shutdown();
        }
        if (categoriesController != null) {
            categoriesController.shutdown();
        }
        if (settingsViewController != null) {
            settingsViewController.shutdown();
        }
    }

    /** Lets {@code Main} surface a transient message in the shell status pill. */
    public void reportStatus(String message) {
        showStatus(message);
    }

    @FXML
    private void onToggleTheme() {
        if (settings == null) {
            return;
        }
        // The manager is the only write path; ThemeService reacts through its listener.
        settings.toggleTheme();
    }

    @FXML
    private void onNavigate(ActionEvent event) {
        if (!(event.getSource() instanceof Button selected) || !navButtons.contains(selected)) {
            return;
        }
        Destination destination = destinationFor(selected);
        if (destination != null) {
            selectDestination(destination);
        }
    }

    @FXML
    private void onSearchSubmit() {
        if (activeDestination != Destination.HOME) {
            selectDestination(Destination.HOME);
        }
        if (dashboardController != null) {
            dashboardController.submitSearch();
        }
    }

    @FXML
    private void onRefresh() {
        if (activeDestination == Destination.BOOKMARKS) {
            bookmarksController.refresh();
        } else {
            // The dashboard reports the outcome through the status pill once the load finishes.
            dashboardController.refresh();
        }

        // A short disabled state makes the action feel deliberate even when the source is local.
        refreshButton.setDisable(true);
        feedbackTimer.playFromStart();
    }

    private Destination destinationFor(Button button) {
        if (button == navHome) {
            return Destination.HOME;
        }
        if (button == navDiscover) {
            return Destination.DISCOVER;
        }
        if (button == navBookmarks) {
            return Destination.BOOKMARKS;
        }
        if (button == navCategories) {
            return Destination.CATEGORIES;
        }
        if (button == navSettings) {
            return Destination.SETTINGS;
        }
        return null;
    }

    private void selectDestination(Destination destination) {
        activeDestination = destination;
        for (Button button : navButtons) {
            button.getStyleClass().remove(NAV_ACTIVE);
        }
        activeButton(destination).getStyleClass().add(NAV_ACTIVE);

        showOnly(viewFor(destination));
        switch (destination) {
            case HOME -> {
                dashboardController.closeDetailView();
                dashboardController.refreshBookmarkedKeys();
            }
            case BOOKMARKS -> bookmarksController.onShown();
            case CATEGORIES -> categoriesController.onShown();
            case SETTINGS -> settingsViewController.onShown();
            case DISCOVER -> {
                // Discover's cards are static; nothing to refresh.
            }
        }
    }

    private Button activeButton(Destination destination) {
        return switch (destination) {
            case HOME -> navHome;
            case DISCOVER -> navDiscover;
            case BOOKMARKS -> navBookmarks;
            case CATEGORIES -> navCategories;
            case SETTINGS -> navSettings;
        };
    }

    private Node viewFor(Destination destination) {
        return switch (destination) {
            case HOME -> dashboard;
            case DISCOVER -> discover;
            case BOOKMARKS -> bookmarks;
            case CATEGORIES -> categories;
            case SETTINGS -> settingsView;
        };
    }

    private void showOnly(Node visible) {
        for (Node view : List.of(dashboard, discover, bookmarks, categories, settingsView)) {
            if (view != null) {
                show(view, view == visible);
            }
        }
    }

    private void openCategoryFromDiscover(NewsCategory category) {
        suppressSearchListener = true;
        try {
            searchField.clear();
        } finally {
            suppressSearchListener = false;
        }
        selectDestination(Destination.HOME);
        dashboardController.showCategory(category);
    }

    private void openTopicFromDiscover(DiscoverController.DiscoverTopic topic) {
        suppressSearchListener = true;
        try {
            searchField.clear();
        } finally {
            suppressSearchListener = false;
        }
        selectDestination(Destination.HOME);
        dashboardController.showTopic(topic.slug(), topic.title());
    }

    private void navigateHome() {
        selectDestination(Destination.HOME);
    }

    private boolean isWithinSearchField(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }
        for (Node current = node; current != null; current = current.getParent()) {
            if (current == searchField) {
                return true;
            }
        }
        return false;
    }

    private void showStatus(String message) {
        if (message == null || message.isBlank()) {
            return;
        }
        statusLabel.setText(message);
        statusLabel.setVisible(true);
        statusLabel.setManaged(true);
        statusTimer.stop();
        statusTimer.playFromStart();
    }

    private void syncThemePresentation(ThemeMode mode) {
        boolean dark = mode == ThemeMode.DARK;
        themeToggle.setSelected(dark);
        themeIcon.setContent(dark ? ICON_SUN : ICON_MOON);

        String action = dark ? "Switch to light theme" : "Switch to dark theme";
        themeTooltip.setText(action);
        themeToggle.setAccessibleText(action);
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
