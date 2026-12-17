package com.newsaggregator.controller;

import com.newsaggregator.domain.NewsProviderException;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.service.BookmarkService;
import com.newsaggregator.service.NewsService;
import com.newsaggregator.singleton.UserSettingsManager;
import com.newsaggregator.ui.component.ResponsiveGridSupport;
import com.newsaggregator.ui.util.ArticleLinks;
import com.newsaggregator.ui.util.Browser;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Controller for the dashboard surface: the lead story, the category chips and the article grid.
 *
 * <p>All data comes from {@link NewsService}; nothing here touches a provider, a request or a
 * cache. Every call runs on a single background worker via {@link Task}, so the JavaFX Application
 * Thread is never blocked, and a monotonically increasing request id discards responses that a
 * newer interaction has already superseded. Bookmark reads and writes use their own background
 * worker for the same reason.</p>
 *
 * <p>Search and category browsing are two explicit modes. Typing a keyword searches across all
 * sections and resets the chips to "All"; choosing a category clears the keyword. Providers do not
 * offer a uniform category-plus-keyword query, so pretending otherwise would produce misleading
 * results.</p>
 */
public final class DashboardController {

    private static final Logger LOG = LoggerFactory.getLogger(DashboardController.class);

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH);
    private static final Duration SEARCH_DELAY = Duration.millis(400);

    /** The chips the dashboard offers, in editorial order. */
    private static final List<NewsCategory> CHIP_CATEGORIES = List.of(
            NewsCategory.WORLD,
            NewsCategory.POLITICS,
            NewsCategory.BUSINESS,
            NewsCategory.TECHNOLOGY,
            NewsCategory.SCIENCE,
            NewsCategory.HEALTH,
            NewsCategory.SPORTS,
            NewsCategory.ENTERTAINMENT);

    @FXML private Node feedView;
    @FXML private ScrollPane feedScroll;
    @FXML private Label pageTitle;
    @FXML private Label pageSubtitle;
    @FXML private Label resultCount;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private FlowPane chipRow;
    @FXML private Node featured;
    @FXML private FeaturedArticleController featuredController;
    @FXML private HBox latestHeader;
    @FXML private FlowPane grid;
    @FXML private Node emptyState;
    @FXML private EmptyStateController emptyStateController;
    @FXML private Label feedHint;
    @FXML private Node detail;
    @FXML private ArticleDetailController detailController;

    private final ExecutorService newsExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "news-loader");
        thread.setDaemon(true);
        return thread;
    });
    private final ExecutorService bookmarkExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "bookmark-worker");
        thread.setDaemon(true);
        return thread;
    });
    private final PauseTransition searchDelay = new PauseTransition(SEARCH_DELAY);
    private boolean searchPending;
    private final String dateLabel = LocalDate.now().format(DATE);
    private final Map<NewsCategory, ToggleButton> categoryChips = new LinkedHashMap<>();
    private final List<BookmarkCard> bookmarkCards = new ArrayList<>();

    private NewsService service;
    private BookmarkService bookmarkService;
    private UserSettingsManager settings;
    private Consumer<UserPreferences> preferencesListener;
    private Consumer<String> statusReporter;
    private Runnable clearSearch;
    private List<NewsArticle> articles = List.of();
    private Set<String> bookmarkedKeys = Set.of();
    private NewsCategory category;
    private String topic;
    private String topicTitle;
    private String keyword = "";
    private ToggleButton allChip;
    private Future<?> pendingRequest;
    private long requestId;
    private long bookmarkReloadId;
    private String featuredKey;
    private NewsArticle detailArticle;
    private FeedPreferences lastFeedPreferences;
    private boolean suspendListeners;

    private record BookmarkCard(String key, ArticleCardController controller) {
    }

    /** Only the preference values that change what the feed requests or shows. */
    private record FeedPreferences(String language, String country,
                                   Set<NewsCategory> categories, Set<String> sources) {
        static FeedPreferences of(UserPreferences preferences) {
            return new FeedPreferences(
                    preferences.language(),
                    preferences.country(),
                    Set.copyOf(preferences.preferredCategories()),
                    Set.copyOf(preferences.preferredSources()));
        }
    }

    @FXML
    private void initialize() {
        searchDelay.setOnFinished(event -> {
            searchPending = false;
            loadCurrent(false);
        });
        buildChips();

        // Stretch the card grid across the full viewport instead of leaving a gap on the right
        // when the window is maximised; cards keep a comfortable minimum width and reflow down
        // to two columns at the minimum window size.
        ResponsiveGridSupport.bind(grid, feedScroll, 64, 18, 280);
        // The chips also report their single-row width; without this cap a narrow window
        // would widen the whole scroll content instead of wrapping the chips.
        feedScroll.viewportBoundsProperty().addListener((observable, previous, bounds) -> {
            if (bounds != null) {
                chipRow.setPrefWidth(Math.max(0, bounds.getWidth() - 64));
            }
        });

        // Nothing is known until the first response arrives; avoid showing empty card chrome.
        show(detail, false);
        show(featured, false);
        show(latestHeader, false);
        show(grid, false);
        show(emptyState, false);
        setLoading(false);
        pageTitle.setText("Top stories");
        pageSubtitle.setText(dateLabel);
    }

    /**
     * Supplies the dashboard and renders the first feed.
     *
     * @param settings       the preference manager that drives queries and filters
     * @param service        the application's news entry point
     * @param bookmarkService persisted bookmarks
     * @param statusReporter receives short feedback messages for the shell's status pill
     * @param clearSearch    clears the shell's search field when the user clears filters
     */
    public void init(UserSettingsManager settings, NewsService service,
                     BookmarkService bookmarkService, Consumer<String> statusReporter,
                     Runnable clearSearch) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.service = Objects.requireNonNull(service, "service");
        this.bookmarkService = Objects.requireNonNull(bookmarkService, "bookmarkService");
        this.statusReporter = statusReporter;
        this.clearSearch = clearSearch;
        this.lastFeedPreferences = FeedPreferences.of(settings.preferences());
        this.preferencesListener = this::onPreferencesChanged;
        settings.addListener(preferencesListener);

        feedHint.setText(service.sourceLabel());
        updateHeading();
        loadBookmarkedKeysThenLoadFeed();
    }

    /** Bypasses the service cache and reloads the active view. */
    public void refresh() {
        if (service == null) {
            return;
        }
        closeDetail();
        searchDelay.stop();
        searchPending = false;
        cancelPending();
        service.refresh();
        loadCurrent(true);
    }

    /** Called by the shell as the user types; a short delay avoids a request per keystroke. */
    public void setSearchQuery(String text) {
        if (suspendListeners || service == null) {
            return;
        }
        String next = text == null ? "" : text.trim();
        if (next.equals(keyword)) {
            return;
        }

        closeDetail();
        boolean hadKeyword = !keyword.isBlank();
        keyword = next;
        searchDelay.stop();
        searchPending = false;

        if (next.isBlank()) {
            cancelPending();
            if (hadKeyword) {
                loadCurrent(false);
            } else {
                updateHeading();
            }
            return;
        }

        if (category != null) {
            category = null;
            selectAllSilently();
        }
        topic = null;
        topicTitle = null;
        cancelPending();
        updateHeading();
        searchPending = true;
        searchDelay.playFromStart();
    }

    /**
     * Runs a pending debounced search immediately, used when the user presses Enter in the
     * search field. If the debounce timer already fired there is nothing left to do.
     */
    public void submitSearch() {
        if (service == null || keyword.isBlank() || !searchPending) {
            return;
        }
        searchDelay.stop();
        searchPending = false;
        loadCurrent(false);
    }

    /** Clears any detail view so navigating Home always lands on the feed. */
    public void closeDetailView() {
        closeDetail();
    }

    /** Opens the feed filtered to {@code selected}, used by the Discover screen. */
    public void showCategory(NewsCategory selected) {
        if (service == null) {
            return;
        }
        closeDetail();
        searchDelay.stop();
        searchPending = false;
        cancelPending();

        category = selected == null || selected.isGeneral() ? null : selected;
        topic = null;
        topicTitle = null;
        keyword = "";
        selectCategorySilently(category);
        if (clearSearch != null) {
            boolean wasSuspended = suspendListeners;
            suspendListeners = true;
            clearSearch.run();
            suspendListeners = wasSuspended;
        }
        updateHeading();
        loadCurrent(false);
    }

    /** Opens a provider-curated topic feed, such as Middle East, used by Discover. */
    public void showTopic(String slug, String title) {
        if (service == null || slug == null || slug.isBlank()) {
            return;
        }
        closeDetail();
        searchDelay.stop();
        searchPending = false;
        cancelPending();

        category = null;
        selectAllSilently();
        keyword = "";
        topic = slug.trim();
        topicTitle = title == null || title.isBlank() ? slug.trim() : title.trim();
        if (clearSearch != null) {
            boolean wasSuspended = suspendListeners;
            suspendListeners = true;
            clearSearch.run();
            suspendListeners = wasSuspended;
        }
        updateHeading();
        loadCurrent(false);
    }

    /**
     * Re-reads which stories are bookmarked so changes made on another screen are reflected on the
     * already rendered cards when the reader returns Home.
     */
    public void refreshBookmarkedKeys() {
        if (bookmarkService == null) {
            return;
        }
        long id = ++bookmarkReloadId;
        Task<Set<String>> task = new Task<>() {
            @Override
            protected Set<String> call() {
                return bookmarkService.bookmarkedKeys();
            }
        };
        task.setOnSucceeded(event -> {
            if (id != bookmarkReloadId) {
                return;
            }
            bookmarkedKeys = Set.copyOf(task.getValue() == null ? Set.of() : task.getValue());
            syncBookmarkIndicators();
        });
        task.setOnFailed(event -> LOG.warn("Could not refresh bookmark state", task.getException()));
        bookmarkExecutor.submit(task);
    }

    /** Releases background workers and stops listening for settings changes. */
    public void shutdown() {
        searchDelay.stop();
        if (settings != null && preferencesListener != null) {
            settings.removeListener(preferencesListener);
        }
        shutdownExecutor(newsExecutor);
        shutdownExecutor(bookmarkExecutor);
    }

    private void loadBookmarkedKeysThenLoadFeed() {
        long id = ++bookmarkReloadId;
        Task<Set<String>> task = new Task<>() {
            @Override
            protected Set<String> call() {
                return bookmarkService.bookmarkedKeys();
            }
        };
        task.setOnSucceeded(event -> {
            if (id == bookmarkReloadId) {
                bookmarkedKeys = Set.copyOf(task.getValue() == null ? Set.of() : task.getValue());
                syncBookmarkIndicators();
            }
            loadCurrent(false);
        });
        task.setOnFailed(event -> {
            LOG.warn("Could not load bookmarks", task.getException());
            report("Bookmarks could not be loaded");
            loadCurrent(false);
        });
        bookmarkExecutor.submit(task);
    }

    private void onPreferencesChanged(UserPreferences preferences) {
        if (service == null) {
            return;
        }
        FeedPreferences next = FeedPreferences.of(preferences);
        if (next.equals(lastFeedPreferences)) {
            return;
        }
        lastFeedPreferences = next;
        Runnable reload = () -> {
            closeDetail();
            searchDelay.stop();
            searchPending = false;
            cancelPending();
            loadCurrent(false);
        };
        if (Platform.isFxApplicationThread()) {
            reload.run();
        } else {
            Platform.runLater(reload);
        }
    }

    private void buildChips() {
        ToggleGroup group = new ToggleGroup();

        allChip = chip("All", null, group);
        allChip.setSelected(true);
        chipRow.getChildren().add(allChip);

        for (NewsCategory candidate : CHIP_CATEGORIES) {
            ToggleButton button = chip(candidate.displayName(), candidate, group);
            categoryChips.put(candidate, button);
            chipRow.getChildren().add(button);
        }

        group.selectedToggleProperty().addListener((observable, previous, selected) -> {
            if (suspendListeners) {
                return;
            }
            if (selected == null) {
                // A toggle group lets the active chip be clicked off; keep one selected instead.
                if (previous != null) {
                    boolean wasSuspended = suspendListeners;
                    suspendListeners = true;
                    previous.setSelected(true);
                    suspendListeners = wasSuspended;
                }
                return;
            }
            onCategorySelected((NewsCategory) selected.getUserData());
        });
    }

    private static ToggleButton chip(String text, NewsCategory value, ToggleGroup group) {
        ToggleButton button = new ToggleButton(text);
        button.getStyleClass().add("chip");
        button.setToggleGroup(group);
        button.setUserData(value);
        button.setAccessibleText("Filter by " + text);
        return button;
    }

    private void onCategorySelected(NewsCategory selected) {
        if (service == null) {
            return;
        }
        closeDetail();
        searchDelay.stop();
        searchPending = false;
        cancelPending();

        category = selected;
        topic = null;
        topicTitle = null;
        keyword = "";
        if (clearSearch != null) {
            boolean wasSuspended = suspendListeners;
            suspendListeners = true;
            clearSearch.run();
            suspendListeners = wasSuspended;
        }
        updateHeading();
        loadCurrent(false);
    }

    private void loadCurrent(boolean announce) {
        if (service == null) {
            return;
        }
        String activeKeyword = keyword;
        NewsCategory activeCategory = category;
        String activeTopic = topic;

        Callable<List<NewsArticle>> request;
        String description;
        if (!activeKeyword.isBlank()) {
            request = () -> service.search(activeKeyword);
            description = "search \"" + activeKeyword + "\"";
        } else if (activeTopic != null) {
            request = () -> service.newsByTopic(activeTopic);
            description = "topic " + activeTopic;
        } else if (activeCategory != null) {
            request = () -> service.newsByCategory(activeCategory);
            description = "category " + activeCategory.slug();
        } else {
            request = service::topHeadlines;
            description = "top headlines";
        }
        load(description, request, announce);
    }

    private void load(String description, Callable<List<NewsArticle>> request, boolean announce) {
        long id = ++requestId;
        if (pendingRequest != null) {
            pendingRequest.cancel(true);
        }
        setLoading(true);
        LOG.info("Loading {} from {}", description, service.sourceLabel());

        Task<List<NewsArticle>> task = new Task<>() {
            @Override
            protected List<NewsArticle> call() throws Exception {
                return request.call();
            }
        };

        task.setOnSucceeded(event -> {
            if (id != requestId) {
                return;
            }
            pendingRequest = null;
            setLoading(false);
            List<NewsArticle> loaded = task.getValue() == null ? List.of() : task.getValue();
            render(loaded);
            if (announce) {
                report(loaded.isEmpty()
                        ? "No stories were returned"
                        : "Refreshed " + storyCount(loaded.size()) + " from " + service.sourceLabel());
            }
        });

        task.setOnFailed(event -> {
            if (id != requestId) {
                return;
            }
            pendingRequest = null;
            setLoading(false);
            handleFailure(task.getException());
        });

        pendingRequest = newsExecutor.submit(task);
    }

    private void render(List<NewsArticle> loaded) {
        articles = List.copyOf(loaded);
        int size = articles.size();
        resultCount.setText(storyCount(size));
        bookmarkCards.clear();

        boolean hasResults = size > 0;
        show(featured, hasResults);
        show(latestHeader, size > 1);
        show(grid, size > 1);
        show(emptyState, !hasResults);
        updateHeading();

        if (!hasResults) {
            featuredKey = null;
            grid.getChildren().clear();
            configureEmptyState();
            return;
        }

        Instant now = Instant.now();
        NewsArticle lead = articles.get(0);
        featuredKey = lead.canonicalKey();
        featuredController.apply(lead, now, this::openArticle, isBookmarked(lead),
                this::onToggleBookmark);

        List<Node> cards = new ArrayList<>(Math.max(0, size - 1));
        for (NewsArticle article : articles.subList(1, size)) {
            ArticleCardController.BuiltCard built = ArticleCardController.create(
                    article, now, this::openArticle, isBookmarked(article), this::onToggleBookmark);
            bookmarkCards.add(new BookmarkCard(article.canonicalKey(), built.controller()));
            cards.add(built.node());
        }
        grid.getChildren().setAll(cards);
    }

    private void handleFailure(Throwable error) {
        articles = List.of();
        featuredKey = null;
        bookmarkCards.clear();
        resultCount.setText("\u2014");
        show(featured, false);
        show(latestHeader, false);
        show(grid, false);
        show(emptyState, true);
        grid.getChildren().clear();

        String message = error instanceof NewsProviderException providerError
                ? providerError.userMessage()
                : "The app could not load stories. Check your connection and try again.";
        boolean retryable = !(error instanceof NewsProviderException providerError)
                || providerError.isRetryable();

        LOG.warn("Could not load stories: {}", message);
        emptyStateController.configure("Couldn't load stories", message,
                retryable ? "Try again" : null, this::retry);
        report(message);
    }

    private void configureEmptyState() {
        if (!keyword.isBlank()) {
            emptyStateController.configure(
                    "No stories found",
                    "Nothing matched \u201c" + keyword + "\u201d. Try a different keyword.",
                    "Clear search",
                    this::clearFilters);
        } else if (topic != null) {
            String label = topicTitle == null ? topic : topicTitle;
            emptyStateController.configure(
                    "No stories in " + label,
                    "This topic returned no articles from the current sources. Try another section or refresh.",
                    "Show all stories",
                    this::clearFilters);
        } else if (category != null) {
            emptyStateController.configure(
                    "No stories in " + category.displayName(),
                    "This section returned no articles. Try another category or refresh.",
                    "Show all stories",
                    this::clearFilters);
        } else {
            emptyStateController.configure(
                    "No stories yet",
                    "The feed returned no articles. Refresh to try again.",
                    "Refresh",
                    this::refresh);
        }
    }

    private void clearFilters() {
        searchDelay.stop();
        searchPending = false;
        cancelPending();

        keyword = "";
        category = null;
        topic = null;
        topicTitle = null;
        selectAllSilently();
        if (clearSearch != null) {
            boolean wasSuspended = suspendListeners;
            suspendListeners = true;
            clearSearch.run();
            suspendListeners = wasSuspended;
        }
        updateHeading();
        loadCurrent(false);
    }

    private void retry() {
        loadCurrent(false);
    }

    private void updateHeading() {
        if (!keyword.isBlank()) {
            pageTitle.setText("Search");
            pageSubtitle.setText("Results for \u201c" + keyword + "\u201d");
        } else if (topic != null) {
            pageTitle.setText(topicTitle == null ? topic : topicTitle);
            pageSubtitle.setText("Curated topic \u00b7 " + dateLabel);
        } else if (category != null) {
            pageTitle.setText(category.displayName());
            pageSubtitle.setText(dateLabel);
        } else {
            pageTitle.setText("Top stories");
            pageSubtitle.setText(dateLabel);
        }
    }

    private void selectAllSilently() {
        if (allChip == null || allChip.isSelected()) {
            return;
        }
        boolean wasSuspended = suspendListeners;
        suspendListeners = true;
        allChip.setSelected(true);
        suspendListeners = wasSuspended;
    }

    private void selectCategorySilently(NewsCategory target) {
        if (target == null) {
            selectAllSilently();
            return;
        }
        ToggleButton button = categoryChips.get(target);
        if (button == null) {
            selectAllSilently();
            return;
        }
        if (button.isSelected()) {
            return;
        }
        boolean wasSuspended = suspendListeners;
        suspendListeners = true;
        button.setSelected(true);
        suspendListeners = wasSuspended;
    }

    private void cancelPending() {
        requestId++;
        if (pendingRequest != null) {
            pendingRequest.cancel(true);
            pendingRequest = null;
        }
        setLoading(false);
    }

    private void setLoading(boolean loading) {
        loadingIndicator.setVisible(loading);
        loadingIndicator.setManaged(loading);
        if (loading && articles.isEmpty()) {
            resultCount.setText("Loading\u2026");
        }
    }

    private void openArticle(NewsArticle article) {
        detailArticle = article;
        detailController.show(article, "Back to feed", this::showFeed, this::openExternal,
                isBookmarked(article), this::onToggleBookmark);
        show(feedView, false);
        show(detail, true);
    }

    private void showFeed() {
        detailArticle = null;
        show(detail, false);
        show(feedView, true);
    }

    private void closeDetail() {
        if (detail != null && detail.isVisible()) {
            showFeed();
        }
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

    private void onToggleBookmark(NewsArticle article) {
        if (bookmarkService == null || article == null) {
            return;
        }
        // Any key refresh already scheduled is older than this explicit user action.
        bookmarkReloadId++;
        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() {
                return bookmarkService.toggle(article);
            }
        };
        task.setOnSucceeded(event -> {
            boolean saved = Boolean.TRUE.equals(task.getValue());
            Set<String> updated = new LinkedHashSet<>(bookmarkedKeys);
            if (saved) {
                updated.add(article.canonicalKey());
            } else {
                updated.remove(article.canonicalKey());
            }
            bookmarkedKeys = Set.copyOf(updated);
            syncBookmarkIndicators();
            report(saved ? "Saved to bookmarks" : "Removed from bookmarks");
        });
        task.setOnFailed(event -> {
            LOG.warn("Could not update bookmark", task.getException());
            report("Could not update bookmarks. Please try again.");
        });
        bookmarkExecutor.submit(task);
    }

    private boolean isBookmarked(NewsArticle article) {
        return article != null && bookmarkedKeys.contains(article.canonicalKey());
    }

    private void syncBookmarkIndicators() {
        if (featuredKey != null) {
            featuredController.setBookmarked(bookmarkedKeys.contains(featuredKey));
        }
        for (BookmarkCard card : bookmarkCards) {
            card.controller().setBookmarked(bookmarkedKeys.contains(card.key()));
        }
        if (detailArticle != null) {
            detailController.setBookmarked(isBookmarked(detailArticle));
        }
    }

    private void report(String message) {
        if (statusReporter != null) {
            statusReporter.accept(message);
        }
    }

    private static String storyCount(int count) {
        return count + (count == 1 ? " story" : " stories");
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static void shutdownExecutor(ExecutorService executor) {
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
}
