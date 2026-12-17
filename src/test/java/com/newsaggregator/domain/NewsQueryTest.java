package com.newsaggregator.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NewsQueryTest {

    @Test
    @DisplayName("defaults ask for the first page of English/US news")
    void defaults() {
        NewsQuery query = NewsQuery.defaults();

        assertEquals("en", query.language());
        assertEquals("us", query.country());
        assertEquals(1, query.page());
        assertEquals(NewsQuery.DEFAULT_PAGE_SIZE, query.pageSize());
    }

    @Test
    @DisplayName("page numbers start at one")
    void rejectsPageZero() {
        assertThrows(IllegalArgumentException.class,
                () -> new NewsQuery("en", "us", 0, 20));
    }

    @Test
    @DisplayName("page size is bounded to a sane range")
    void boundsPageSize() {
        assertThrows(IllegalArgumentException.class, () -> new NewsQuery("en", "us", 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new NewsQuery("en", "us", 1, NewsQuery.MAX_PAGE_SIZE + 1));
        assertEquals(NewsQuery.MAX_PAGE_SIZE,
                new NewsQuery("en", "us", 1, NewsQuery.MAX_PAGE_SIZE).pageSize());
    }

    @Test
    @DisplayName("language and country are validated on construction")
    void validatesLocale() {
        assertThrows(IllegalArgumentException.class, () -> new NewsQuery("english", "us", 1, 20));
        assertThrows(IllegalArgumentException.class, () -> new NewsQuery("en", "usa", 1, 20));
    }

    @Test
    @DisplayName("locale codes are normalised to lower case")
    void normalisesLocale() {
        NewsQuery query = NewsQuery.of("EN", "GB");

        assertEquals("en", query.language());
        assertEquals("gb", query.country());
    }

    @Test
    @DisplayName("nextPage only advances the page")
    void nextPage() {
        NewsQuery query = NewsQuery.defaults().nextPage();

        assertEquals(2, query.page());
        assertEquals(NewsQuery.DEFAULT_PAGE_SIZE, query.pageSize());
    }

    @Test
    @DisplayName("cache keys differ when any paging input differs")
    void cacheKeys() {
        NewsQuery base = NewsQuery.defaults();

        assertNotEquals(base.cacheKey(), base.nextPage().cacheKey());
        assertNotEquals(base.cacheKey(), base.withPageSize(50).cacheKey());
        assertNotEquals(base.cacheKey(), base.withCountry("gb").cacheKey());
        assertEquals(base.cacheKey(), NewsQuery.defaults().cacheKey());
    }
}
