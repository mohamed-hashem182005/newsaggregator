package com.newsaggregator.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Read-only access to the packaged application descriptor ({@code /config/app.properties}).
 *
 * <p>This file holds non-sensitive application metadata only. API credentials are never
 * stored here: they come from environment variables or a git-ignored local file, which is
 * introduced together with the GNews provider in a later phase.</p>
 */
public final class AppConfig {

    private static final Logger LOG = LoggerFactory.getLogger(AppConfig.class);
    private static final String RESOURCE = "/config/app.properties";

    private static final Properties PROPERTIES = load();

    private AppConfig() {
        // static holder
    }

    public static String get(String key, String fallback) {
        String value = PROPERTIES.getProperty(key);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    public static int getInt(String key, int fallback) {
        String value = PROPERTIES.getProperty(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            LOG.warn("Property '{}' is not a valid integer ({}), using {}", key, value, fallback);
            return fallback;
        }
    }

    public static String version() {
        return get("app.version", "1.0.0");
    }

    private static Properties load() {
        Properties properties = new Properties();
        try (InputStream in = AppConfig.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                LOG.warn("{} is missing from the classpath, falling back to defaults", RESOURCE);
                return properties;
            }
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } catch (IOException ex) {
            LOG.warn("Unable to read {}, falling back to defaults", RESOURCE, ex);
        }
        return properties;
    }
}
