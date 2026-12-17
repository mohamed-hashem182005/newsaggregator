package com.newsaggregator.repository.impl;

import com.newsaggregator.database.SqliteDatabase;
import com.newsaggregator.factory.NewsCategoryFactory;
import com.newsaggregator.model.Bookmark;
import com.newsaggregator.model.ContentType;
import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.repository.BookmarkRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * SQLite implementation of {@link BookmarkRepository}.
 *
 * <p>Stores the full normalised article fields alongside {@code saved_at} so saved stories remain
 * readable offline even after they leave a provider's feed window.</p>
 */
public final class SqliteBookmarkRepository implements BookmarkRepository {

    private final SqliteDatabase database;

    public SqliteBookmarkRepository(SqliteDatabase database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public void save(Bookmark bookmark) {
        Objects.requireNonNull(bookmark, "bookmark");
        NewsArticle article = bookmark.article();
        database.inTransaction(conn -> {
            String sql = """
                    INSERT INTO bookmarks (
                        article_key, provider_article_id, title, description, image_url,
                        article_url, source_name, author, published_at, category_id,
                        language, content_type, saved_at
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(article_key) DO UPDATE SET
                        provider_article_id = excluded.provider_article_id,
                        title = excluded.title,
                        description = excluded.description,
                        image_url = excluded.image_url,
                        article_url = excluded.article_url,
                        source_name = excluded.source_name,
                        author = excluded.author,
                        published_at = excluded.published_at,
                        category_id = excluded.category_id,
                        language = excluded.language,
                        content_type = excluded.content_type,
                        saved_at = excluded.saved_at
                    """;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, bookmark.key());
                setNullableString(ps, 2, article.id());
                ps.setString(3, article.title());
                setNullableString(ps, 4, article.description());
                setNullableString(ps, 5, article.imageUrl());
                ps.setString(6, article.articleUrl());
                setNullableString(ps, 7, article.sourceName());
                setNullableString(ps, 8, article.author());
                setNullableString(ps, 9, article.publishedAt() == null ? null : article.publishedAt().toString());
                ps.setString(10, article.category().slug());
                setNullableString(ps, 11, article.language());
                ps.setString(12, article.contentType().name());
                ps.setString(13, bookmark.savedAt().toString());
                ps.executeUpdate();
            }
        });
    }

    @Override
    public boolean removeByKey(String canonicalKey) {
        if (canonicalKey == null || canonicalKey.isBlank()) {
            return false;
        }
        return database.inTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM bookmarks WHERE article_key = ?")) {
                ps.setString(1, canonicalKey);
                return ps.executeUpdate() > 0;
            }
        });
    }

    @Override
    public boolean exists(String canonicalKey) {
        if (canonicalKey == null || canonicalKey.isBlank()) {
            return false;
        }
        return database.query(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM bookmarks WHERE article_key = ?")) {
                ps.setString(1, canonicalKey);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    @Override
    public Set<String> findAllKeys() {
        return database.query(conn -> {
            Set<String> keys = new LinkedHashSet<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT article_key FROM bookmarks ORDER BY saved_at DESC, id DESC");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    keys.add(rs.getString("article_key"));
                }
            }
            return Set.copyOf(keys);
        });
    }

    @Override
    public List<Bookmark> findAll() {
        return database.query(conn -> {
            String sql = """
                    SELECT provider_article_id, title, description, image_url, article_url,
                           source_name, author, published_at, category_id, language,
                           content_type, saved_at
                    FROM bookmarks
                    ORDER BY saved_at DESC, id DESC
                    """;
            List<Bookmark> bookmarks = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    bookmarks.add(readBookmark(rs));
                }
            }
            return List.copyOf(bookmarks);
        });
    }

    @Override
    public int count() {
        return database.query(conn -> {
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM bookmarks");
                 ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        });
    }

    private static Bookmark readBookmark(ResultSet rs) throws SQLException {
        NewsArticle.Builder builder = NewsArticle.builder()
                .id(rs.getString("provider_article_id"))
                .title(rs.getString("title"))
                .description(rs.getString("description"))
                .imageUrl(rs.getString("image_url"))
                .articleUrl(rs.getString("article_url"))
                .sourceName(rs.getString("source_name"))
                .author(rs.getString("author"))
                .category(readCategory(rs.getString("category_id")))
                .language(rs.getString("language"))
                .contentType(readContentType(rs.getString("content_type")));

        String publishedAt = rs.getString("published_at");
        if (publishedAt != null && !publishedAt.isBlank()) {
            builder.publishedAt(Instant.parse(publishedAt));
        }

        Instant savedAt = Instant.parse(rs.getString("saved_at"));
        return Bookmark.of(builder.build(), savedAt);
    }

    private static NewsCategory readCategory(String slug) {
        return slug == null || slug.isBlank() ? NewsCategory.GENERAL : NewsCategoryFactory.resolve(slug);
    }

    private static ContentType readContentType(String name) {
        if (name == null || name.isBlank()) {
            return ContentType.UNKNOWN;
        }
        try {
            return ContentType.valueOf(name);
        } catch (IllegalArgumentException ex) {
            return ContentType.UNKNOWN;
        }
    }

    private static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }
}
