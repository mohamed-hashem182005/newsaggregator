package com.newsaggregator.ui.util;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

/**
 * Opens an article in the user's default browser.
 *
 * <p>Only absolute http(s) URLs are accepted, so a malformed or hostile provider value can never
 * be handed to the desktop. Failures are reported as {@code false}; the caller decides what to say.
 * </p>
 */
public final class Browser {

    private Browser() {
        // utility
    }

    public static boolean isBrowsable(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            return uri.getHost() != null
                    && scheme != null
                    && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** @return true when the browse request was handed to the desktop successfully */
    public static boolean open(String url) {
        if (!isBrowsable(url)) {
            return false;
        }
        try {
            if (!Desktop.isDesktopSupported()) {
                return false;
            }
            Desktop desktop = Desktop.getDesktop();
            if (!desktop.isSupported(Desktop.Action.BROWSE)) {
                return false;
            }
            desktop.browse(URI.create(url.trim()));
            return true;
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }
}
