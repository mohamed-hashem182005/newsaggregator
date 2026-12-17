package com.newsaggregator.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IsoCodesTest {

    @ParameterizedTest
    @ValueSource(strings = {"en", "EN", " eN "})
    @DisplayName("language codes are lower-cased and trimmed")
    void languageIsNormalised(String raw) {
        assertEquals("en", IsoCodes.language(raw));
    }

    @ParameterizedTest
    @ValueSource(strings = {"gb", "GB", " us "})
    @DisplayName("country codes are lower-cased and trimmed")
    void countryIsNormalised(String raw) {
        String normalised = IsoCodes.country(raw);
        assertEquals(2, normalised.length());
        assertEquals(normalised.toLowerCase(), normalised);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "eng", "e", "english", "e1"})
    @DisplayName("anything that is not two letters is rejected")
    void rejectsInvalidCodes(String raw) {
        assertThrows(IllegalArgumentException.class, () -> IsoCodes.language(raw));
    }

    @Test
    @DisplayName("null is rejected rather than silently defaulted")
    void rejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> IsoCodes.language(null));
        assertThrows(IllegalArgumentException.class, () -> IsoCodes.country(null));
    }

    @Test
    @DisplayName("validators agree with the normalisers")
    void validatorsMatchNormalisers() {
        assertTrue(IsoCodes.isValidLanguage("FR"));
        assertTrue(IsoCodes.isValidCountry("de"));
        assertFalse(IsoCodes.isValidLanguage("fra"));
        assertFalse(IsoCodes.isValidCountry(null));
    }
}
