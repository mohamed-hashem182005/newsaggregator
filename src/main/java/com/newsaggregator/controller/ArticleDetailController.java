package com.newsaggregator.controller;

import com.newsaggregator.factory.NewsContentFactory;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsContent;
import com.newsaggregator.ui.component.CardSupport;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Controller for the in-app article detail view.
 *
 * <p>Shows everything the publisher supplied about one story — headline, section, byline, date,
 * summary and image — and sends the reader to the publisher for the complete article. It never
 * downloads or reproduces full copyrighted text; {@code NewsContentFactory} supplies only the
 * excerpt and the attribution line.</p>
 *
 * <p>Navigation is injected: {@link #show} receives the back action and the open action, so the
 * component has no knowledge of the dashboard, the browser or the status bar.</p>
 */
public final class ArticleDetailController {

    @FXML private StackPane root;
    @FXML private ScrollPane detailScroll;
    @FXML private Button backButton;
    @FXML private Label typeBadge;
    @FXML private Label categoryLabel;
    @FXML private Button bookmarkButton;
    @FXML private Label titleLabel;
    @FXML private Label metaLabel;
    @FXML private StackPane media;
    @FXML private VBox placeholder;
    @FXML private Label placeholderLabel;
    @FXML private ImageView imageView;
    @FXML private Label excerptLabel;
    @FXML private Label noteTitleLabel;
    @FXML private Label attributionLabel;
    @FXML private Button openButton;

    private final Tooltip bookmarkTooltip = new Tooltip();
    private final PauseTransition initialScrollGuard = new PauseTransition(Duration.millis(900));
    private NewsArticle article;
    private Runnable onBack;
    private Consumer<NewsArticle> onOpen;
    private Consumer<NewsArticle> onToggleBookmark;
    private boolean resetScrollOnLayout;

    @FXML
    private void initialize() {
        imageView.fitWidthProperty().bind(media.widthProperty());
        imageView.fitHeightProperty().bind(media.heightProperty());
        // Keep the hero image at a roughly 16:9 editorial ratio as the window resizes, without
        // letting it swallow the whole detail page on tall windows.
        media.setMinHeight(Region.USE_PREF_SIZE);
        media.setMaxHeight(Region.USE_PREF_SIZE);
        media.prefHeightProperty().bind(Bindings.createDoubleBinding(() -> {
            double width = media.getWidth();
            if (width <= 0) {
                return 360.0;
            }
            return Math.max(200.0, Math.min(440.0, width * 9.0 / 16.0));
        }, media.widthProperty()));
        CardSupport.clipToRoundedCorners(media, 18);
        bookmarkButton.setTooltip(bookmarkTooltip);

        // When the detail is first shown, the hero's 16:9 height binding and focus request can
        // land in different layout pulses. If the content grows after the focus request, the
        // ScrollPane can jump to the bottom unless we hold it at the top briefly. Any real user
        // scroll, click or key press cancels the guard immediately.
        initialScrollGuard.setOnFinished(event -> resetScrollOnLayout = false);
        detailScroll.vvalueProperty().addListener((observable, oldValue, newValue) -> {
            if (resetScrollOnLayout && newValue.doubleValue() != 0.0) {
                Platform.runLater(() -> {
                    if (resetScrollOnLayout) {
                        detailScroll.setVvalue(0);
                    }
                });
            }
        });
        detailScroll.addEventFilter(ScrollEvent.SCROLL, event -> resetScrollOnLayout = false);
        detailScroll.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> resetScrollOnLayout = false);
        detailScroll.addEventFilter(KeyEvent.KEY_PRESSED, event -> resetScrollOnLayout = false);

        root.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE && onBack != null) {
                onBack.run();
                event.consume();
            }
        });
    }

    /**
     * Renders one article.
     *
     * @param article        the story to show
     * @param backLabel      wording for the back action, e.g. "Back to feed"
     * @param onBack         returns to the previous list
     * @param onOpen         opens the publisher's page for this article
     * @param bookmarked     whether the story is currently saved
     * @param onToggleBookmark saves or removes the story
     */
    void show(NewsArticle article, String backLabel, Runnable onBack, Consumer<NewsArticle> onOpen,
              boolean bookmarked, Consumer<NewsArticle> onToggleBookmark) {
        this.article = article;
        this.onBack = onBack;
        this.onOpen = onOpen;
        this.onToggleBookmark = onToggleBookmark;

        NewsContent content = NewsContentFactory.create(article);

        backButton.setText(backLabel == null || backLabel.isBlank() ? "Back" : backLabel);
        backButton.setAccessibleText(this.backButton.getText());
        categoryLabel.setText(article.category().displayName().toUpperCase(Locale.ENGLISH));
        titleLabel.setText(article.title());
        metaLabel.setText(metaLine(article));
        placeholderLabel.setText(article.category().displayName());
        CardSupport.bindBadge(typeBadge, article.contentType());

        String excerpt = content.excerpt();
        excerptLabel.setText(excerpt);
        show(excerptLabel, !excerpt.isBlank());

        boolean hasImage = article.hasImage();
        show(media, hasImage);
        if (hasImage) {
            CardSupport.bindImage(imageView, placeholder, article.imageUrl());
        } else {
            CardSupport.clearImage(imageView);
        }

        String source = article.displaySource();
        noteTitleLabel.setText("Full story at " + source);
        attributionLabel.setText("Summary supplied by " + source
                + ". The complete article remains on the publisher's site.");
        openButton.setAccessibleText("Read the full story at " + source);

        setBookmarked(bookmarked);
        resetScrollOnLayout = true;
        initialScrollGuard.playFromStart();
        detailScroll.setVvalue(0);
        detailScroll.setHvalue(0);
        Platform.runLater(() -> {
            detailScroll.setVvalue(0);
            backButton.requestFocus();
            if (resetScrollOnLayout) {
                detailScroll.setVvalue(0);
            }
        });
    }

    /** Updates the save button after another surface changed the bookmark state. */
    void setBookmarked(boolean bookmarked) {
        bookmarkButton.getStyleClass().remove("bookmark-saved");
        if (bookmarked) {
            bookmarkButton.getStyleClass().add("bookmark-saved");
        }
        bookmarkButton.setText(bookmarked ? "Saved" : "Save");
        bookmarkButton.setAccessibleText(bookmarked
                ? "Remove from bookmarks"
                : "Save article to bookmarks");
        bookmarkTooltip.setText(bookmarked ? "Saved \u2014 click to remove" : "Save article");
    }

    @FXML
    private void onBack() {
        if (onBack != null) {
            onBack.run();
        }
    }

    @FXML
    private void onOpen() {
        if (article != null && onOpen != null) {
            onOpen.accept(article);
        }
    }

    @FXML
    private void onToggleBookmark() {
        if (article != null && onToggleBookmark != null) {
            onToggleBookmark.accept(article);
        }
    }

    private static String metaLine(NewsArticle article) {
        List<String> parts = new ArrayList<>();
        parts.add(article.displaySource());
        if (article.hasAuthor()) {
            parts.add("By " + article.author());
        }
        article.publishedTime().ifPresent(published ->
                parts.add(NewsContentFactory.formatPublished(published, ZoneId.systemDefault())));
        return String.join(" \u00b7 ", parts);
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
