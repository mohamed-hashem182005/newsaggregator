package com.newsaggregator.testutil;

import com.fasterxml.jackson.databind.JsonNode;
import com.newsaggregator.util.Json;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** Loads checked-in provider payloads so mapping tests never touch the network. */
public final class Fixtures {

    private Fixtures() {
        // utility
    }

    public static JsonNode json(String name) {
        String resource = "/fixtures/" + name;
        try (InputStream in = Fixtures.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("Fixture not found: " + resource);
            }
            return Json.mapper().readTree(in);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read fixture " + resource, ex);
        }
    }
}
