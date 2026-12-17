package com.newsaggregator.factory;

import com.newsaggregator.model.NewsArticle;
import com.newsaggregator.model.NewsContent;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Builds the detail-view payload for an article.
 *
 * <p>Providers give wildly different raw material: The Guardian returns HTML in {@code bodyText},
 * GNews truncates content to 250 characters, and some feeds give nothing but a headline. This
 * factory is the single place that turns any of those into a readable excerpt, an honest reading
 * time and a consistent attribution line — so no controller ever slices strings.</p>
 */
public final class NewsContentFactory {

    /** Long enough for two lines on a card, short enough to stay a summary. */
    public static final int EXCERPT_LIMIT = 200;

    private static final int WORDS_PER_MINUTE = 200;
    private static final Pattern TAGS = Pattern.compile("<[^>]+>");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);
    private static final String ELLIPSIS = "\u2026";
    private static final String DANGLING_PUNCTUATION = ",;:-";

    private NewsContentFactory() {
        // static factory
    }

    /** Content from a summary-only provider (GNews, NewsAPI, mock). */
    public static NewsContent create(NewsArticle article) {
        return create(article, null);
    }

    /** Content with the full body when the provider supplies it (The Guardian). */
    public static NewsContent create(NewsArticle article, String bodyText) {
        if (article == null) {
            throw new IllegalArgumentException("article must not be null");
        }
        String source = article.hasDescription() ? article.description() : article.title();
        return new NewsContent(
                article,
                bodyText,
                excerpt(source, EXCERPT_LIMIT),
                readingMinutes(bodyText),
                attribution(article));
    }

    /** Attribution line shown in the detail view; never blank. */
    public static String attribution(NewsArticle article) {
        return attribution(article, ZoneId.systemDefault());
    }

    public static String attribution(NewsArticle article, ZoneId zone) {
        String source = article.displaySource();
        return article.publishedTime()
                .map(published -> source + " \u00b7 " + formatPublished(published, zone))
                .orElse(source);
    }

    public static String formatPublished(Instant publishedAt, ZoneId zone) {
        if (publishedAt == null) {
            throw new IllegalArgumentException("publishedAt must not be null");
        }
        ZoneId resolved = zone == null ? ZoneId.systemDefault() : zone;
        return ZonedDateTime.ofInstant(publishedAt, resolved).format(DATE);
    }

    /**
     * Shortens text to at most {@code limit} characters on a word boundary.
     * Returns an empty string for blank input — callers can render it unconditionally.
     */
    public static String excerpt(String text, int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive, was " + limit);
        }
        String clean = plainText(text);
        if (clean.isEmpty() || clean.length() <= limit) {
            return clean;
        }
        int cut = clean.lastIndexOf(' ', limit);
        if (cut <= 0) {
            cut = limit;
        }
        String slice = stripDanglingPunctuation(clean.substring(0, cut));
        return slice.isEmpty() ? "" : slice + ELLIPSIS;
    }

    /** Reading time in whole minutes, rounded up; {@code 0} when there is no body text. */
    public static int readingMinutes(String text) {
        String clean = plainText(text);
        if (clean.isEmpty()) {
            return 0;
        }
        int words = clean.split(" ").length;
        return Math.max(1, (int) Math.ceil(words / (double) WORDS_PER_MINUTE));
    }

    /** Strips HTML tags and entities and collapses whitespace. */
    public static String plainText(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String withoutTags = TAGS.matcher(text).replaceAll(" ");
        String decoded = withoutTags
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'");
        return WHITESPACE.matcher(decoded).replaceAll(" ").trim();
    }

    private static String stripDanglingPunctuation(String value) {
        String result = value.trim();
        while (!result.isEmpty()
                && (DANGLING_PUNCTUATION.indexOf(result.charAt(result.length() - 1)) >= 0
                || result.endsWith(ELLIPSIS))) {
            result = result.substring(0, result.length() - 1).trim();
        }
        return result;
    }
}
