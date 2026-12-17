package com.newsaggregator.controller;

import com.newsaggregator.factory.NewsContentFactory;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.ui.component.CardSupport;
import com.newsaggregator.ui.util.TimeAgo;
import javafx.event.Event;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.time.Instant;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Controller for the reusable article card.
 *
 * <p>Instances are created by {@link #view(NewsArticle, Instant, Consumer)} or {@link #create};
 * the tile pane never needs to know how a card is built. The component is presentation only: it
 * receives a normalised {@link NewsArticle}, a callback and its current bookmark state, and owns
 * no data or navigation state.</p>
 */
public final class ArticleCardController {

    private static final int EXCERPT_LIMIT = 150;

    /** A built card node paired with its controller so the owner can update bookmark state. */
    public record BuiltCard(Node node, ArticleCardController controller) {
    }

    @FXML private VBox card;
    @FXML private StackPane media;
    @FXML private VBox placeholder;
    @FXML private Label placeholderLabel;
    @FXML private ImageView imageView;
    @FXML private Label typeBadge;
    @FXML private Button bookmarkButton;
    @FXML private Label categoryLabel;
    @FXML private Label timeLabel;
    @FXML private Label titleLabel;
    @FXML private Label excerptLabel;
    @FXML private Label sourceLabel;

    private final Tooltip bookmarkTooltip = new Tooltip();
    private NewsArticle article;
    private Consumer<NewsArticle> onToggleBookmark;

    /**
     * Builds one card node from an article.
     *
     * @param article the story to display
     * @param now     reference time for the relative label
     * @param onOpen  called when the card is clicked or activated from the keyboard
     */
    public static Node view(NewsArticle article, Instant now, Consumer<NewsArticle> onOpen) {
        return create(article, now, onOpen, false, null).node();
    }

    /**
     * Builds one card node and returns its controller so the owner can keep the bookmark indicator
     * in sync without rebuilding the grid.
     */
    public static BuiltCard create(NewsArticle article, Instant now, Consumer<NewsArticle> onOpen,
                                   boolean bookmarked, Consumer<NewsArticle> onToggleBookmark) {
        FXMLLoader loader = new FXMLLoader(
                ArticleCardController.class.getResource("/fxml/components/article-card.fxml"));
        try {
            Node node = loader.load();
            ArticleCardController controller = loader.getController();
            controller.apply(article, now, onOpen, bookmarked, onToggleBookmark);
            return new BuiltCard(node, controller);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not load the article card", ex);
        }
    }

    @FXML
    private void initialize() {
        imageView.fitWidthProperty().bind(media.widthProperty());
        imageView.fitHeightProperty().bind(media.heightProperty());
        CardSupport.clipToRoundedCorners(media);

        bookmarkButton.setTooltip(bookmarkTooltip);
        // Consume the click so it never bubbles up to the card and opens the story as well.
        bookmarkButton.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume);
    }

    private void apply(NewsArticle article, Instant now, Consumer<NewsArticle> onOpen,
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
        excerptLabel.setVisible(!excerpt.isBlank());
        excerptLabel.setManaged(!excerpt.isBlank());

        CardSupport.bindBadge(typeBadge, article.contentType());
        CardSupport.bindImage(imageView, placeholder, article.imageUrl());
        CardSupport.makeOpenable(card, article, onOpen);
        setBookmarked(bookmarked);
    }

    /** Updates the bookmark indicator without rebuilding the card or reloading its image. */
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
}
