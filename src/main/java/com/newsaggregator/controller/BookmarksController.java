package com.newsaggregator.controller;

import com.newsaggregator.model.Bookmark;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.service.BookmarkService;
import com.newsaggregator.ui.component.ResponsiveGridSupport;
import com.newsaggregator.ui.util.ArticleLinks;
import com.newsaggregator.ui.util.Browser;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Controller for the Bookmarks surface.
 *
 * <p>Bookmarks live in SQLite and are loaded on a background worker, so opening this screen never
 * touches the database on the JavaFX Application Thread. Cards reuse the dashboard's article card
 * component; clicking a saved story opens the same detail surface with its own back wording.</p>
 */
public final class BookmarksController {

    private static final Logger LOG = LoggerFactory.getLogger(BookmarksController.class);

    @FXML private VBox listView;
    @FXML private ScrollPane bookmarkScroll;
    @FXML private Label countLabel;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private FlowPane grid;
    @FXML private Node emptyState;
    @FXML private EmptyStateController emptyStateController;
    @FXML private Node detail;
    @FXML private ArticleDetailController detailController;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "bookmarks-loader");
        thread.setDaemon(true);
        return thread;
    });

    private BookmarkService service;
    private Consumer<String> statusReporter;
    private Runnable onBrowse;
    private List<Bookmark> bookmarks = List.of();
    private Future<?> pendingRequest;
    private long requestId;

    @FXML
    private void initialize() {
        show(detail, false);
        show(grid, false);
        show(emptyState, false);
        setLoading(false);
        countLabel.setText("0 saved stories");

        ResponsiveGridSupport.bind(grid, bookmarkScroll, 64, 18, 280);
    }

    public void init(BookmarkService service, Consumer<String> statusReporter, Runnable onBrowse) {
        this.service = service;
        this.statusReporter = statusReporter;
        this.onBrowse = onBrowse;
    }

    /** Called by the shell every time this destination becomes visible. */
    public void onShown() {
        closeDetail();
        refresh();
    }

    /** Reloads saved stories from SQLite without blocking the UI. */
    public void refresh() {
        if (service == null) {
            return;
        }
        closeDetail();
        long id = ++requestId;
        if (pendingRequest != null) {
            pendingRequest.cancel(true);
        }
        setLoading(true);

        Task<List<Bookmark>> task = new Task<>() {
            @Override
            protected List<Bookmark> call() {
                return service.listAll();
            }
        };
        task.setOnSucceeded(event -> {
            if (id != requestId) {
                return;
            }
            pendingRequest = null;
            setLoading(false);
            render(task.getValue());
        });
        task.setOnFailed(event -> {
            if (id != requestId) {
                return;
            }
            pendingRequest = null;
            setLoading(false);
            handleFailure(task.getException());
        });
        pendingRequest = executor.submit(task);
    }

    public void shutdown() {
        requestId++;
        if (pendingRequest != null) {
            pendingRequest.cancel(true);
            pendingRequest = null;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(1, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void render(List<Bookmark> loaded) {
        bookmarks = loaded == null ? List.of() : List.copyOf(loaded);
        int count = bookmarks.size();
        countLabel.setText(count + (count == 1 ? " saved story" : " saved stories"));

        boolean hasBookmarks = count > 0;
        show(grid, hasBookmarks);
        show(emptyState, !hasBookmarks);
        if (!hasBookmarks) {
            grid.getChildren().clear();
            configureEmptyState();
            return;
        }

        Instant now = Instant.now();
        List<Node> cards = new ArrayList<>(count);
        for (Bookmark bookmark : bookmarks) {
            ArticleCardController.BuiltCard card = ArticleCardController.create(
                    bookmark.article(), now, this::openArticle, true, this::onRemoveBookmark);
            cards.add(card.node());
        }
        grid.getChildren().setAll(cards);
    }

    private void configureEmptyState() {
        emptyStateController.configure(
                "No bookmarks yet",
                "Save any story with the bookmark icon and it will appear here, even offline.",
                "Browse stories",
                onBrowse);
    }

    private void handleFailure(Throwable error) {
        bookmarks = List.of();
        countLabel.setText("\u2014");
        show(grid, false);
        show(emptyState, true);
        grid.getChildren().clear();
        LOG.warn("Could not load bookmarks", error);
        emptyStateController.configure(
                "Couldn't load bookmarks",
                "Your saved stories could not be read from the local database. Try again in a moment.",
                "Try again",
                this::refresh);
        report("Could not load bookmarks");
    }

    private void openArticle(NewsArticle article) {
        detailController.show(article, "Back to bookmarks", this::showList, this::openExternal,
                true, this::onRemoveBookmark);
        show(listView, false);
        show(detail, true);
    }

    private void showList() {
        show(detail, false);
        show(listView, true);
    }

    private void closeDetail() {
        if (detail != null && detail.isVisible()) {
            showList();
        }
    }

    private void onRemoveBookmark(NewsArticle article) {
        if (service == null || article == null) {
            return;
        }
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                return service.remove(article);
            }
        };
        task.setOnSucceeded(event -> {
            boolean removed = Boolean.TRUE.equals(task.getValue());
            report(removed ? "Removed from bookmarks" : "That bookmark was already removed");
            refresh();
        });
        task.setOnFailed(event -> {
            LOG.warn("Could not remove bookmark", task.getException());
            report("Could not remove that bookmark. Please try again.");
        });
        executor.submit(task);
    }

    private void openExternal(NewsArticle article) {
        if (ArticleLinks.isSampleLink(article.articleUrl())) {
            report("Sample story: connect an API key to open real articles");
            return;
        }
        if (Browser.open(article.articleUrl())) {
            report("Opened " + article.displaySource() + " in your browser");
        } else {
            report("Could not open that link in your browser");
        }
    }

    private void setLoading(boolean loading) {
        loadingIndicator.setVisible(loading);
        loadingIndicator.setManaged(loading);
        if (loading && bookmarks.isEmpty()) {
            countLabel.setText("Loading\u2026");
        }
    }

    private void report(String message) {
        if (statusReporter != null) {
            statusReporter.accept(message);
        }
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
