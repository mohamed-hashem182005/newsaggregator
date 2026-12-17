package com.newsaggregator.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/**
 * Reads API credentials without ever letting them into the source tree.
 *
 * <p>Resolution order, highest first:</p>
 * <ol>
 *   <li>Environment variables — {@code GNEWS_API_KEY}, {@code GUARDIAN_API_KEY}.</li>
 *   <li>{@code ./config.local.properties} (git-ignored).</li>
 *   <li>{@code ~/.newsaggregator/config.local.properties}.</li>
 * </ol>
 *
 * <p>A missing key is not an error: it simply means "use sample data". Only the presence of a key
 * is ever logged — never the value, and never a URL containing it.</p>
 */
public final class ApiKeys {

    public static final String GNEWS_ENV = "GNEWS_API_KEY";
    public static final String GUARDIAN_ENV = "GUARDIAN_API_KEY";

    private static final String GNEWS_PROPERTY = "gnews.api.key";
    private static final String GUARDIAN_PROPERTY = "guardian.api.key";
    private static final String LOCAL_FILE = "config.local.properties";
    private static final Logger LOG = LoggerFactory.getLogger(ApiKeys.class);

    private static final ApiKeys NONE = new ApiKeys(null, null);

    private final String gnews;
    private final String guardian;

    private ApiKeys(String gnews, String guardian) {
        this.gnews = normalise(gnews);
        this.guardian = normalise(guardian);
    }

    public static ApiKeys none() {
        return NONE;
    }

    /** Explicit keys, mainly for tests. */
    public static ApiKeys of(String gnewsKey, String guardianKey) {
        return new ApiKeys(gnewsKey, guardianKey);
    }

    /** Keys from the environment, falling back to the local, git-ignored file. */
    public static ApiKeys fromEnvironment() {
        Properties local = readLocalProperties();
        return new ApiKeys(
                firstNonBlank(System.getenv(GNEWS_ENV), local.getProperty(GNEWS_PROPERTY)),
                firstNonBlank(System.getenv(GUARDIAN_ENV), local.getProperty(GUARDIAN_PROPERTY)));
    }

    /** Visible for tests: resolve against a supplied environment and property set. */
    static ApiKeys resolve(Map<String, String> environment, Properties local) {
        Map<String, String> env = environment == null ? Map.of() : environment;
        Properties properties = local == null ? new Properties() : local;
        return new ApiKeys(
                firstNonBlank(env.get(GNEWS_ENV), properties.getProperty(GNEWS_PROPERTY)),
                firstNonBlank(env.get(GUARDIAN_ENV), properties.getProperty(GUARDIAN_PROPERTY)));
    }

    public Optional<String> gnews() {
        return Optional.ofNullable(gnews);
    }

    public Optional<String> guardian() {
        return Optional.ofNullable(guardian);
    }

    public boolean hasGNews() {
        return gnews != null;
    }

    public boolean hasGuardian() {
        return guardian != null;
    }

    public boolean hasAny() {
        return hasGNews() || hasGuardian();
    }

    /** Names of the configured providers, safe to log and show in the UI. */
    public String describe() {
        StringBuilder text = new StringBuilder();
        if (hasGNews()) {
            text.append("GNews");
        }
        if (hasGuardian()) {
            text.append(text.isEmpty() ? "" : ", ").append("Guardian");
        }
        return text.isEmpty() ? "none (sample data)" : text.toString();
    }

    private static String firstNonBlank(String first, String second) {
        if (isUsable(first)) {
            return first;
        }
        return isUsable(second) ? second : null;
    }

    private static boolean isUsable(String value) {
        return value != null && !value.isBlank();
    }

    private static String normalise(String value) {
        return isUsable(value) ? value.trim() : null;
    }

    private static Properties readLocalProperties() {
        Properties properties = new Properties();
        readInto(properties, Path.of(LOCAL_FILE));
        readInto(properties, Path.of(System.getProperty("user.home", "."), ".newsaggregator", LOCAL_FILE));
        return properties;
    }

    private static void readInto(Properties properties, Path path) {
        if (!Files.isReadable(path)) {
            return;
        }
        try (InputStream in = Files.newInputStream(path)) {
            properties.load(in);
            LOG.info("Loaded API credentials from {}", path.toAbsolutePath());
        } catch (IOException ex) {
            LOG.warn("Could not read {} ({})", path.toAbsolutePath(), ex.getClass().getSimpleName());
        }
    }

    @Override
    public String toString() {
        // Deliberately hides the values so this object can never leak a key into a log line.
        return "ApiKeys[" + describe().toLowerCase(Locale.ROOT) + "]";
    }
}
