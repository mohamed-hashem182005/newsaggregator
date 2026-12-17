package com.newsaggregator.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * The one Jackson mapper the application uses.
 *
 * <p>Configured once so every layer treats unknown provider fields the same way: ignore them
 * rather than fail. News APIs add fields without notice, and a new field must never break the
 * reader.</p>
 */
public final class Json {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private Json() {
        // utility
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    /** Parses a JSON document, letting the caller translate the checked exception. */
    public static JsonNode tree(String json) throws JsonProcessingException {
        return MAPPER.readTree(json);
    }
}
