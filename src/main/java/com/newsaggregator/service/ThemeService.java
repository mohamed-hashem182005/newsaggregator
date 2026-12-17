package com.newsaggregator.service;

import com.newsaggregator.config.ThemeMode;

import java.net.URL;
import java.util.List;
import java.util.Objects;

import javafx.collections.ObservableList;
import javafx.scene.Scene;

/**
 * Applies a theme to a scene by managing its stylesheets.
 *
 * <p>Controllers never call {@code setStyle} to change appearance, and they do not choose the
 * theme either — that choice belongs to {@code UserSettingsManager}. This service only knows how
 * to render a given {@link ThemeMode}: it swaps the token stylesheet ({@code light.css} /
 * {@code dark.css}) while leaving {@code base.css}, the structural layer, in place.</p>
 */
public final class ThemeService {

    private static final String BASE_SHEET = "/css/base.css";
    private static final List<String> MANAGED_SHEETS = List.of(
            BASE_SHEET, ThemeMode.LIGHT.stylesheet(), ThemeMode.DARK.stylesheet());

    private Scene scene;
    private ThemeMode current = ThemeMode.LIGHT;

    /** Binds the service to a scene and applies the initial theme. */
    public void attach(Scene scene, ThemeMode initial) {
        if (this.scene != null) {
            throw new IllegalStateException("ThemeService is already attached to a scene");
        }
        this.scene = Objects.requireNonNull(scene, "scene");
        this.current = Objects.requireNonNull(initial, "initial");
        applySheets();
    }

    public ThemeMode current() {
        return current;
    }

    /** Applies the given theme. No-op when it is already active. */
    public void apply(ThemeMode mode) {
        Objects.requireNonNull(mode, "mode");
        if (mode == current) {
            return;
        }
        current = mode;
        applySheets();
    }

    private void applySheets() {
        if (scene == null) {
            throw new IllegalStateException("ThemeService is not attached to a scene");
        }
        ObservableList<String> sheets = scene.getStylesheets();
        sheets.removeIf(ThemeService::isManagedSheet);
        sheets.add(0, resolve(BASE_SHEET));
        sheets.add(resolve(current.stylesheet()));
    }

    private static boolean isManagedSheet(String url) {
        return MANAGED_SHEETS.stream().anyMatch(url::endsWith);
    }

    private static String resolve(String path) {
        URL url = ThemeService.class.getResource(path);
        if (url == null) {
            throw new IllegalStateException("Stylesheet not found on the classpath: " + path);
        }
        return url.toExternalForm();
    }
}
