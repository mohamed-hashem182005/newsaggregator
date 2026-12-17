package com.newsaggregator.controller;

import com.newsaggregator.factory.NewsCategoryFactory;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.singleton.UserSettingsManager;
import com.newsaggregator.ui.component.ResponsiveGridSupport;
import com.newsaggregator.ui.util.CategoryCatalog;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Controller for the Categories surface: follow or unfollow sections that shape the Home feed.
 *
 * <p>Every control writes through {@link UserSettingsManager}, whose listener re-synchronises the
 * tiles. That keeps this screen, the Settings screen and the persisted preferences from ever
 * disagreeing.</p>
 */
public final class CategoriesController {

    @FXML private ScrollPane contentScroll;
    @FXML private FlowPane categoryGrid;
    @FXML private Label summaryLabel;

    private final Map<NewsCategory, ToggleButton> toggles = new LinkedHashMap<>();
    private UserSettingsManager settings;
    private Consumer<String> statusReporter;
    private Consumer<UserPreferences> preferencesListener;

    @FXML
    private void initialize() {
        ResponsiveGridSupport.bind(categoryGrid, contentScroll, 64, 18, 280);
        for (NewsCategory category : NewsCategoryFactory.all()) {
            ToggleButton tile = categoryTile(category);
            toggles.put(category, tile);
            categoryGrid.getChildren().add(tile);
        }
    }

    public void init(UserSettingsManager settings, Consumer<String> statusReporter) {
        this.settings = settings;
        this.statusReporter = statusReporter;
        preferencesListener = this::onPreferencesChanged;
        settings.addListener(preferencesListener);
        sync(settings.preferences());
    }

    public void onShown() {
        if (settings != null) {
            sync(settings.preferences());
        }
    }

    public void shutdown() {
        if (settings != null && preferencesListener != null) {
            settings.removeListener(preferencesListener);
        }
    }

    private ToggleButton categoryTile(NewsCategory category) {
        Label title = new Label(category.displayName());
        title.getStyleClass().add("category-card-title");

        Label body = new Label(CategoryCatalog.description(category));
        body.getStyleClass().add("category-card-body");
        body.setWrapText(true);
        body.setMaxWidth(236);

        VBox content = new VBox(6, title, body);
        content.setAlignment(Pos.TOP_LEFT);
        content.setMaxWidth(Double.MAX_VALUE);

        ToggleButton tile = new ToggleButton();
        tile.getStyleClass().add("category-toggle-card");
        tile.setGraphic(content);
        tile.setAlignment(Pos.TOP_LEFT);
        tile.setPrefWidth(300);
        tile.setMinWidth(300);
        tile.setMaxWidth(300);
        tile.setPrefHeight(116);
        tile.setMinHeight(116);
        tile.setMaxHeight(116);
        tile.setAccessibleText("Follow " + category.displayName());
        tile.setOnAction(event -> onToggleCategory(category));
        return tile;
    }

    private void onToggleCategory(NewsCategory category) {
        if (settings == null) {
            return;
        }
        settings.toggleCategory(category);
        boolean following = settings.preferences().prefers(category);
        report(following
                ? "Following " + category.displayName()
                : "Stopped following " + category.displayName());
        sync(settings.preferences());
    }

    private void onPreferencesChanged(UserPreferences preferences) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> sync(preferences));
            return;
        }
        sync(preferences);
    }

    private void sync(UserPreferences preferences) {
        int followed = 0;
        for (Map.Entry<NewsCategory, ToggleButton> entry : toggles.entrySet()) {
            boolean selected = preferences.prefers(entry.getKey());
            entry.getValue().setSelected(selected);
            if (selected) {
                followed++;
            }
        }
        if (followed == 0) {
            summaryLabel.setText("No sections followed \u2014 Home shows every section.");
        } else {
            summaryLabel.setText("Following " + followed
                    + (followed == 1 ? " section" : " sections") + " on Home.");
        }
    }

    private void report(String message) {
        if (statusReporter != null) {
            statusReporter.accept(message);
        }
    }
}
