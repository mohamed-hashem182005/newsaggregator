package com.newsaggregator.controller;

import com.newsaggregator.factory.NewsContentFactory;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.ui.component.CardSupport;
import com.newsaggregator.ui.util.TimeAgo;
import javafx.event.Event;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.Instant;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Controller for the lead-story card at the top of the dashboard.
 *
 * <p>Same article, same metadata and the same open behaviour as the grid card, but a horizontal
 * layout that gives the newest story the space its position implies. The structure is deliberately
 * separate from the compact card: a shared FXML file forced to look like two things is harder to
 * maintain than two small, honest components.</p>
 */
public final class FeaturedArticleController {

    private static final int EXCERPT_LIMIT = 260;

    @FXML private HBox card;
    @FXML private StackPane media;
    @FXML private ImageView imageView;
    @FXML private VBox placeholder;
    @FXML private Label placeholderLabel;
    @FXML private Label typeBadge;
    @FXML private Button bookmarkButton;
    @FXML private Label categoryLabel;
    @FXML private Label timeLabel;
    @FXML private Label titleLabel;
    @FXML private Label excerptLabel;
    @FXML private Label sourceLabel;
    @FXML private Label authorLabel;

    private final Tooltip bookmarkTooltip = new Tooltip();
    private NewsArticle article;
    private Consumer<NewsArticle> onToggleBookmark;

    @FXML
    private void initialize() {
        imageView.fitWidthProperty().bind(media.widthProperty());
        imageView.fitHeightProperty().bind(media.heightProperty());
        CardSupport.clipToRoundedCorners(media);

        bookmarkButton.setTooltip(bookmarkTooltip);
        bookmarkButton.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume);
    }

    void apply(NewsArticle article, Instant now, Consumer<NewsArticle> onOpen,
               boolean bookmarked, Consumer<NewsArticle> onToggleBookmark) {
        this.article = article;
        this.onToggleBookmark = onToggleBookmark;

        categoryLabel.setText(article.category().displayName().toUpperCase(Locale.ENGLISH));
        timeLabel.setText(TimeAgo.format(article.publishedAt(), now));
        titleLabel.setText(article.title());
        sourceLabel.setText(article.displaySource());
        placeholderLabel.setText(article.category().displayName());

        String excerpt = NewsContentFactory.excerpt(article.description(), EXCERPT_LIMIT);
        excerptLabel.setText(excerpt);
        show(excerptLabel, !excerpt.isBlank());

        boolean hasAuthor = article.hasAuthor();
        authorLabel.setText(hasAuthor ? "By " + article.author() : "");
        show(authorLabel, hasAuthor);

        CardSupport.bindBadge(typeBadge, article.contentType());
        CardSupport.bindImage(imageView, placeholder, article.imageUrl());
        CardSupport.makeOpenable(card, article, onOpen);
        setBookmarked(bookmarked);
    }

    void setBookmarked(boolean bookmarked) {
        bookmarkButton.getStyleClass().remove("bookmark-button-active");
        if (bookmarked) {
            bookmarkButton.getStyleClass().add("bookmark-button-active");
        }
        String action = bookmarked ? "Remove from bookmarks" : "Save article";
        bookmarkButton.setAccessibleText(action);
        bookmarkTooltip.setText(bookmarked ? "Saved \u2014 click to remove" : "Save article");
    }

    @FXML
    private void onToggleBookmark() {
        if (article != null && onToggleBookmark != null) {
            onToggleBookmark.accept(article);
        }
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
