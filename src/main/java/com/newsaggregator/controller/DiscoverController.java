package com.newsaggregator.controller;

import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.ui.component.ResponsiveGridSupport;
import com.newsaggregator.ui.util.CategoryCatalog;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

/**
 * Controller for the Discover surface: every focused section as a browsable card, plus curated
 * regional topics that providers expose by tag rather than by section.
 *
 * <p>Choosing a section or topic hands it back to the shell, which navigates Home and asks the
 * dashboard to show that feed. Cards are generated from the canonical catalogue, so a new category
 * needs no FXML change.</p>
 */
public final class DiscoverController {

    /** A provider-defined topic card, e.g. Guardian's {@code world/middleeast} tag. */
    public record DiscoverTopic(String slug, String title, String description) {
    }

    private static final List<DiscoverTopic> TOPICS = List.of(
            new DiscoverTopic("middle-east", "Middle East",
                    "Diplomacy, conflict and daily life across the region."));

    @FXML private ScrollPane contentScroll;
    @FXML private FlowPane categoryGrid;

    private Consumer<NewsCategory> onBrowse;
    private Consumer<DiscoverTopic> onBrowseTopic;

    @FXML
    private void initialize() {
        ResponsiveGridSupport.bind(categoryGrid, contentScroll, 64, 18, 280);
    }

    public void init(Consumer<NewsCategory> onBrowse, Consumer<DiscoverTopic> onBrowseTopic) {
        this.onBrowse = onBrowse;
        this.onBrowseTopic = onBrowseTopic;
        categoryGrid.getChildren().clear();
        for (NewsCategory category : CategoryCatalog.discoverSections()) {
            categoryGrid.getChildren().add(card(
                    category.displayName(),
                    CategoryCatalog.description(category),
                    "Browse section",
                    "Browse " + category.displayName(),
                    () -> {
                        if (this.onBrowse != null) {
                            this.onBrowse.accept(category);
                        }
                    }));
        }
        for (DiscoverTopic topic : TOPICS) {
            categoryGrid.getChildren().add(card(
                    topic.title(),
                    topic.description(),
                    "Browse topic",
                    "Browse " + topic.title(),
                    () -> {
                        if (this.onBrowseTopic != null) {
                            this.onBrowseTopic.accept(topic);
                        }
                    }));
        }
    }

    private Button card(String heading, String bodyText, String linkText,
                        String accessibleText, Runnable action) {
        Label title = new Label(heading);
        title.getStyleClass().add("category-card-title");

        Label body = new Label(bodyText);
        body.getStyleClass().add("category-card-body");
        body.setWrapText(true);
        body.setMaxWidth(236);

        Label link = new Label(linkText);
        link.getStyleClass().add("category-card-link");

        VBox content = new VBox(8, title, body, link);
        content.setAlignment(Pos.TOP_LEFT);
        content.setMaxWidth(Double.MAX_VALUE);

        Button card = new Button();
        card.getStyleClass().add("discover-card");
        card.setGraphic(content);
        card.setAlignment(Pos.TOP_LEFT);
        card.setPrefWidth(300);
        card.setMinWidth(300);
        card.setMaxWidth(300);
        card.setPrefHeight(140);
        card.setMinHeight(140);
        card.setMaxHeight(140);
        card.setAccessibleText(accessibleText);
        card.setOnAction(event -> action.run());
        return card;
    }
}
