package com.newsaggregator.domain;

/**
 * The failure modes the UI actually has to distinguish.
 *
 * <p>"Something went wrong" is not actionable: a rate limit should offer a retry in a minute, a
 * missing key should offer settings, and a bad response should offer nothing but a quiet log.
 * {@link #isRetryable()} encodes that decision once.</p>
 */
public class NewsProviderException extends RuntimeException {

    public enum Reason {
        NETWORK,
        TIMEOUT,
        SERVER_ERROR,
        RATE_LIMITED,
        QUOTA_EXCEEDED,
        UNAUTHORIZED,
        BAD_RESPONSE,
        NOT_CONFIGURED,
        UNKNOWN
    }

    private final String providerName;
    private final Reason reason;

    public NewsProviderException(String providerName, Reason reason, String message) {
        this(providerName, reason, message, null);
    }

    public NewsProviderException(String providerName, Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.providerName = providerName == null ? "unknown" : providerName;
        this.reason = reason == null ? Reason.UNKNOWN : reason;
    }

    public static NewsProviderException notConfigured(String providerName) {
        return new NewsProviderException(providerName, Reason.NOT_CONFIGURED,
                providerName + " is not configured");
    }

    public String providerName() {
        return providerName;
    }

    public Reason reason() {
        return reason;
    }

    /** Only transient conditions are worth another request; auth and payload errors are not. */
    public boolean isRetryable() {
        return reason == Reason.NETWORK
                || reason == Reason.TIMEOUT
                || reason == Reason.RATE_LIMITED
                || reason == Reason.SERVER_ERROR;
    }

    /** Message suitable for a status bar — no URLs, no keys, no stack traces. */
    public String userMessage() {
        return switch (reason) {
            case NETWORK, TIMEOUT -> "Network problem while contacting " + providerName + ".";
            case SERVER_ERROR -> providerName + " is having server trouble. Try again shortly.";
            case RATE_LIMITED -> providerName + " is receiving too many requests. Try again shortly.";
            case QUOTA_EXCEEDED -> "The daily request limit for " + providerName + " is used up.";
            case UNAUTHORIZED -> providerName + " rejected the API key.";
            case NOT_CONFIGURED -> providerName + " is not configured.";
            case BAD_RESPONSE -> providerName + " returned something the app could not read.";
            case UNKNOWN -> "Something went wrong while contacting " + providerName + ".";
        };
    }
}
