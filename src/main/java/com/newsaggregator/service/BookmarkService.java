package com.newsaggregator.service;

import com.newsaggregator.model.Bookmark;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.repository.BookmarkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Application service for saved articles.
 *
 * <p>Keeps SQL and repository details out of JavaFX controllers. Methods are synchronous and free
 * of JavaFX types so controllers run them inside background {@code Task}s and unit tests exercise
 * them directly.</p>
 */
public final class BookmarkService {

    private static final Logger LOG = LoggerFactory.getLogger(BookmarkService.class);

    private final BookmarkRepository repository;
    private final Clock clock;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    public BookmarkService(BookmarkRepository repository) {
        this(repository, Clock.systemUTC());
    }

    public BookmarkService(BookmarkRepository repository, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public List<Bookmark> listAll() {
        return repository.findAll();
    }

    public Set<String> bookmarkedKeys() {
        return repository.findAllKeys();
    }

    public boolean isBookmarked(NewsArticle article) {
        if (article == null) {
            return false;
        }
        return repository.exists(article.canonicalKey());
    }

    public int count() {
        return repository.count();
    }

    /**
     * Saves {@code article} if not yet bookmarked, or removes it if already saved.
     *
     * @return {@code true} if the article is now bookmarked, {@code false} if it was removed
     */
    public synchronized boolean toggle(NewsArticle article) {
        Objects.requireNonNull(article, "article");
        String key = article.canonicalKey();
        boolean saved;
        if (repository.exists(key)) {
            repository.removeByKey(key);
            saved = false;
        } else {
            repository.save(Bookmark.of(article, clock.instant()));
            saved = true;
        }
        notifyListeners();
        return saved;
    }

    public synchronized void save(NewsArticle article) {
        Objects.requireNonNull(article, "article");
        repository.save(Bookmark.of(article, clock.instant()));
        notifyListeners();
    }

    public synchronized boolean remove(NewsArticle article) {
        Objects.requireNonNull(article, "article");
        boolean removed = repository.removeByKey(article.canonicalKey());
        if (removed) {
            notifyListeners();
        }
        return removed;
    }

    public void addListener(Runnable listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    private void notifyListeners() {
        for (Runnable listener : listeners) {
            try {
                listener.run();
            } catch (RuntimeException ex) {
                LOG.warn("Bookmark listener failed", ex);
            }
        }
    }
}
