package com.newsaggregator.config;

import java.util.Objects;

/**
 * Available visual themes. Each constant owns the stylesheet that supplies the
 * design tokens (colors) consumed by {@code base.css}.
 */
public enum ThemeMode {

    LIGHT("/css/light.css", "Light"),
    DARK("/css/dark.css", "Dark");

    private final String stylesheet;
    private final String displayName;

    ThemeMode(String stylesheet, String displayName) {
        this.stylesheet = stylesheet;
        this.displayName = displayName;
    }

    public String stylesheet() {
        return stylesheet;
    }

    public String displayName() {
        return displayName;
    }

    public ThemeMode opposite() {
        return this == LIGHT ? DARK : LIGHT;
    }

    public static ThemeMode fromName(String name) {
        Objects.requireNonNull(name, "name");
        for (ThemeMode mode : values()) {
            if (mode.name().equalsIgnoreCase(name.trim())) {
                return mode;
            }
        }
        return LIGHT;
    }
}
