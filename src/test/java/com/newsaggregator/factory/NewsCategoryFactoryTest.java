package com.newsaggregator.factory;

import com.newsaggregator.model.NewsCategory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewsCategoryFactoryTest {

    @Test
    @DisplayName("the catalogue is ordered for navigation and starts with General")
    void catalogue() {
        List<NewsCategory> all = NewsCategoryFactory.all();

        assertEquals(9, all.size());
        assertEquals(NewsCategory.GENERAL, all.get(0));
        assertTrue(all.contains(NewsCategory.TECHNOLOGY));
    }

    @Test
    @DisplayName("the catalogue cannot be modified by callers")
    void catalogueIsImmutable() {
        assertThrows(UnsupportedOperationException.class,
                () -> NewsCategoryFactory.all().add(NewsCategory.SPORTS));
    }

    @ParameterizedTest(name = "\"{0}\" -> {1}")
    @MethodSource("aliasCases")
    @DisplayName("provider vocabulary and aliases resolve to canonical instances")
    void resolvesAliases(String raw, NewsCategory expected) {
        assertSame(expected, NewsCategoryFactory.resolve(raw));
    }

    static Stream<Arguments> aliasCases() {
        return Stream.of(
                Arguments.of("technology", NewsCategory.TECHNOLOGY),
                Arguments.of("TECHNOLOGY", NewsCategory.TECHNOLOGY),
                Arguments.of("  Tech  ", NewsCategory.TECHNOLOGY),
                Arguments.of("science-and-tech", NewsCategory.SCIENCE),
                Arguments.of("uk-news", NewsCategory.WORLD),
                Arguments.of("finance", NewsCategory.BUSINESS),
                Arguments.of("Culture", NewsCategory.ENTERTAINMENT),
                Arguments.of("football", NewsCategory.SPORTS),
                Arguments.of("medical", NewsCategory.HEALTH),
                Arguments.of("us-news", NewsCategory.WORLD));
    }

    @Test
    @DisplayName("unknown sections fall back to General rather than dropping the article")
    void unknownFallsBackToGeneral() {
        assertSame(NewsCategory.GENERAL, NewsCategoryFactory.resolve("quantum-gardening"));
        assertSame(NewsCategory.GENERAL, NewsCategoryFactory.resolve("!!!"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @DisplayName("null and blank resolve to General")
    void blankFallsBackToGeneral(String raw) {
        assertSame(NewsCategory.GENERAL, NewsCategoryFactory.resolve(raw));
    }

    @Test
    @DisplayName("a caller can choose its own fallback")
    void customFallback() {
        assertSame(NewsCategory.BUSINESS, NewsCategoryFactory.resolve("nonsense", NewsCategory.BUSINESS));
        assertSame(NewsCategory.GENERAL, NewsCategoryFactory.resolve("nonsense", null));
    }

    @Test
    @DisplayName("find reports unknown categories without a fallback")
    void findIsOptional() {
        assertTrue(NewsCategoryFactory.find("health").isPresent());
        assertFalse(NewsCategoryFactory.find("astrology").isPresent());
        assertTrue(NewsCategoryFactory.find(null).isEmpty());
    }

    @Test
    @DisplayName("a new provider section becomes a real category")
    void createsCustomCategory() {
        NewsCategory climate = NewsCategoryFactory.custom("Climate");

        assertEquals("climate", climate.slug());
        assertEquals("Climate", climate.displayName());
        assertEquals("climate", climate.id());
        assertEquals("climate", NewsCategoryFactory.slugify(climate.displayName()));
        assertTrue(NewsCategoryFactory.find("climate").isEmpty(),
                "custom categories do not leak into the immutable catalogue");
    }

    @Test
    @DisplayName("creating a category that already exists returns the canonical instance")
    void customReusesCatalogue() {
        assertSame(NewsCategory.TECHNOLOGY, NewsCategoryFactory.custom("Technology"));
        assertSame(NewsCategory.TECHNOLOGY, NewsCategoryFactory.custom("tech"));
    }

    @Test
    @DisplayName("blank or symbol-only names are rejected")
    void customRejectsUnusableNames() {
        assertThrows(IllegalArgumentException.class, () -> NewsCategoryFactory.custom(null));
        assertThrows(IllegalArgumentException.class, () -> NewsCategoryFactory.custom("   "));
        assertThrows(IllegalArgumentException.class, () -> NewsCategoryFactory.custom("!!!"));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "Science & Tech!, science-tech",
            "  Top Stories  , top-stories",
            "already-slugged, already-slugged",
            "MULTI   space, multi-space"
    })
    @DisplayName("slugify produces lower-case hyphenated ids")
    void slugify(String raw, String expected) {
        assertEquals(expected, NewsCategoryFactory.slugify(raw));
    }

    @Test
    @DisplayName("slugify tolerates null and punctuation-only input")
    void slugifyEdgeCases() {
        assertEquals("", NewsCategoryFactory.slugify(null));
        assertEquals("", NewsCategoryFactory.slugify("---"));
    }
}
