package com.newsaggregator.repository;

import com.newsaggregator.model.Bookmark;

import java.util.List;
import java.util.Set;

/**
 * Persists, removes and queries bookmarked articles.
 */
public interface BookmarkRepository {

    /** Saves {@code bookmark}; updates the existing row when the canonical key already exists. */
    void save(Bookmark bookmark);

    /** Removes the bookmark matching {@code canonicalKey}; returns {@code true} if one existed. */
    boolean removeByKey(String canonicalKey);

    /** Returns {@code true} when {@code canonicalKey} is bookmarked. */
    boolean exists(String canonicalKey);

    /** Returns all bookmarked canonical keys for fast feed lookup. */
    Set<String> findAllKeys();

    /** Returns all bookmarks, newest saved first. */
    List<Bookmark> findAll();

    /** Returns the total number of saved bookmarks. */
    int count();
}
