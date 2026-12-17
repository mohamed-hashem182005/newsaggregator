package com.newsaggregator.ui.component;

import com.newsaggregator.model.ContentType;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.ui.util.ImageSupport;
import javafx.scene.AccessibleRole;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Behaviour shared by the article card and the featured card.
 *
 * <p>Both components present the same article differently, but the rules for a missing image, a
 * content-type badge and "this whole card opens the story" must not drift apart. Keeping them here
 * also means the FXML files stay structure-only.</p>
 */
public final class CardSupport {

    private CardSupport() {
        // utility
    }

    /**
     * Shows a badge only when the publisher supplied a meaningful type.
     *
     * <p>"Article" and "Story" are the default and add no information, so they are omitted. Live
     * coverage gets the brand colour because it is genuinely time-sensitive.</p>
     */
    public static void bindBadge(Label badge, ContentType type) {
        ContentType resolved = type == null ? ContentType.UNKNOWN : type;
        boolean show = resolved != ContentType.NEWS && resolved != ContentType.UNKNOWN;

        badge.setVisible(show);
        badge.setManaged(show);
        if (!show) {
            return;
        }
        badge.setText(resolved.label().toUpperCase(Locale.ENGLISH));
        badge.getStyleClass().setAll("badge", resolved == ContentType.LIVE ? "badge-live" : "badge-type");
    }

    /**
     * Loads a remote image, keeping the designed placeholder until it is genuinely available.
     *
     * <p>A dead URL, a missing URL and a slow connection all leave the placeholder in place, so a
     * card never shows an empty frame or blocks the JavaFX thread.</p>
     */
    public static void bindImage(ImageView view, Node placeholder, String url) {
        ImageSupport.cancel(view);
        view.setVisible(false);
        placeholder.setVisible(true);
        placeholder.setManaged(true);

        if (url == null || url.isBlank()) {
            return;
        }

        ImageSupport.load(view, url,
                () -> {
                    view.setVisible(true);
                    placeholder.setVisible(false);
                    placeholder.setManaged(false);
                },
                () -> {
                    ImageSupport.cancel(view);
                    view.setVisible(false);
                    placeholder.setVisible(true);
                    placeholder.setManaged(true);
                });
    }

    /**
     * Makes the whole card the link: mouse, keyboard and accessibility all agree.
     *
     * <p>The card is focus-traversable and reports itself as a link to screen readers, so the
     * primary action is reachable without a mouse.</p>
     */
    public static void makeOpenable(Region card, NewsArticle article, Consumer<NewsArticle> onOpen) {
        card.setCursor(Cursor.HAND);
        card.setFocusTraversable(true);
        card.setAccessibleRole(AccessibleRole.HYPERLINK);
        card.setAccessibleText(article.title() + ", " + article.displaySource());

        card.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                open(article, onOpen);
            }
        });
        card.setOnKeyPressed(event -> {
            // Only the card itself opens the story on Enter/Space; a focused child such as the
            // bookmark button must keep its own keyboard behaviour.
            if (event.getTarget() == card
                    && (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE)) {
                open(article, onOpen);
                event.consume();
            }
        });
    }

    public static void clearImage(ImageView view) {
        ImageSupport.cancel(view);
    }

    /** Rounds the media corners so images never square off a rounded card. */
    public static void clipToRoundedCorners(Region region) {
        clipToRoundedCorners(region, 14);
    }

    /** Rounds the media corners with an explicit corner radius in pixels. */
    public static void clipToRoundedCorners(Region region, double radius) {
        Rectangle clip = new Rectangle();
        clip.setArcWidth(radius * 2);
        clip.setArcHeight(radius * 2);
        clip.widthProperty().bind(region.widthProperty());
        clip.heightProperty().bind(region.heightProperty());
        region.setClip(clip);
    }

    private static void open(NewsArticle article, Consumer<NewsArticle> onOpen) {
        if (onOpen != null) {
            onOpen.accept(article);
        }
    }
}
