package com.newsaggregator.controller;

import com.newsaggregator.config.ThemeMode;
import com.newsaggregator.factory.NewsCategoryFactory;
import com.newsaggregator.model.NewsCategory;
import com.newsaggregator.model.UserPreferences;
import com.newsaggregator.singleton.UserSettingsManager;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.shape.SVGPath;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Controller for the Settings surface.
 *
 * <p>Every change goes through {@link UserSettingsManager}, so {@code PreferencesService} persists
 * it asynchronously and {@code ThemeService} reacts through the same notification. The screen
 * itself performs no SQL and no file IO.</p>
 */
public final class SettingsController {

    private static final String ICON_CLOSE = "M6 6l12 12 M18 6L6 18";

    private static final List<RegionOption> LANGUAGES = List.of(
            new RegionOption("en", "English (en)"),
            new RegionOption("es", "Spanish (es)"),
            new RegionOption("fr", "French (fr)"),
            new RegionOption("de", "German (de)"),
            new RegionOption("it", "Italian (it)"),
            new RegionOption("pt", "Portuguese (pt)"),
            new RegionOption("nl", "Dutch (nl)"),
            new RegionOption("sv", "Swedish (sv)"),
            new RegionOption("pl", "Polish (pl)"),
            new RegionOption("tr", "Turkish (tr)"),
            new RegionOption("ru", "Russian (ru)"),
            new RegionOption("ar", "Arabic (ar)"),
            new RegionOption("hi", "Hindi (hi)"),
            new RegionOption("ja", "Japanese (ja)"),
            new RegionOption("zh", "Chinese (zh)"));

    private static final List<RegionOption> COUNTRIES = List.of(
            new RegionOption("us", "United States (us)"),
            new RegionOption("gb", "United Kingdom (gb)"),
            new RegionOption("ca", "Canada (ca)"),
            new RegionOption("au", "Australia (au)"),
            new RegionOption("in", "India (in)"),
            new RegionOption("de", "Germany (de)"),
            new RegionOption("fr", "France (fr)"),
            new RegionOption("es", "Spain (es)"),
            new RegionOption("it", "Italy (it)"),
            new RegionOption("nl", "Netherlands (nl)"),
            new RegionOption("br", "Brazil (br)"),
            new RegionOption("mx", "Mexico (mx)"),
            new RegionOption("jp", "Japan (jp)"),
            new RegionOption("sg", "Singapore (sg)"),
            new RegionOption("za", "South Africa (za)"));

    @FXML private ToggleButton themeLight;
    @FXML private ToggleButton themeDark;
    @FXML private ComboBox<RegionOption> languageCombo;
    @FXML private ComboBox<RegionOption> countryCombo;
    @FXML private FlowPane categoryChips;
    @FXML private Label categorySummary;
    @FXML private TextField sourceField;
    @FXML private FlowPane sourceList;
    @FXML private Label sourceEmptyHint;

    private final ToggleGroup themeGroup = new ToggleGroup();
    private final Map<NewsCategory, ToggleButton> categoryButtons = new LinkedHashMap<>();
    private UserSettingsManager settings;
    private Consumer<String> statusReporter;
    private Consumer<UserPreferences> preferencesListener;
    private boolean syncing;

    /** A language or country option shown with its human label. */
    private record RegionOption(String code, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    @FXML
    private void initialize() {
        themeLight.setToggleGroup(themeGroup);
        themeLight.setUserData(ThemeMode.LIGHT);
        themeDark.setToggleGroup(themeGroup);
        themeDark.setUserData(ThemeMode.DARK);
        themeGroup.selectedToggleProperty().addListener((observable, previous, selected) ->
                onThemeChanged(selected));

        languageCombo.getItems().setAll(LANGUAGES);
        countryCombo.getItems().setAll(COUNTRIES);
        languageCombo.valueProperty().addListener((observable, previous, value) -> {
            if (!syncing && settings != null && value != null) {
                applyLanguage(value);
            }
        });
        countryCombo.valueProperty().addListener((observable, previous, value) -> {
            if (!syncing && settings != null && value != null) {
                applyCountry(value);
            }
        });

        for (NewsCategory category : NewsCategoryFactory.all()) {
            ToggleButton chip = new ToggleButton(category.displayName());
            chip.getStyleClass().add("chip");
            chip.setAccessibleText("Prefer " + category.displayName());
            chip.setOnAction(event -> onToggleCategory(category));
            categoryButtons.put(category, chip);
            categoryChips.getChildren().add(chip);
        }
    }

    public void init(UserSettingsManager settings, Consumer<String> statusReporter) {
        this.settings = settings;
        this.statusReporter = statusReporter;
        preferencesListener = this::onPreferencesChanged;
        settings.addListener(preferencesListener);
        sync(settings.preferences());
    }

    public void onShown() {
        if (settings != null) {
            sync(settings.preferences());
        }
    }

    public void shutdown() {
        if (settings != null && preferencesListener != null) {
            settings.removeListener(preferencesListener);
        }
    }

    @FXML
    private void onAddSource() {
        if (settings == null) {
            return;
        }
        String value = sourceField.getText() == null ? "" : sourceField.getText().trim();
        if (value.isEmpty()) {
            report("Enter a publisher name to add");
            return;
        }
        if (settings.preferences().prefersSource(value)) {
            report("That publisher is already in your preferred sources");
            return;
        }
        settings.addSource(value);
        sourceField.clear();
        report("Added " + value + " to preferred sources");
    }

    @FXML
    private void onReset() {
        if (settings == null) {
            return;
        }
        settings.resetToDefaults();
        sourceField.clear();
        sync(settings.preferences());
        report("Preferences reset to defaults");
    }

    private void onThemeChanged(Toggle selected) {
        if (syncing || settings == null) {
            return;
        }
        if (selected == null) {
            // Clicking the active button off must not leave the group without a theme.
            selectThemeSilently(settings.preferences().theme());
            return;
        }
        if (!(selected.getUserData() instanceof ThemeMode mode)) {
            return;
        }
        if (mode != settings.preferences().theme()) {
            settings.setTheme(mode);
            report("Theme set to " + mode.displayName());
        }
    }

    private void applyLanguage(RegionOption option) {
        if (option.code().equals(settings.preferences().language())) {
            return;
        }
        try {
            settings.setLanguage(option.code());
            report("Language set to " + option.label());
        } catch (IllegalArgumentException ex) {
            report("That language code isn't supported");
            sync(settings.preferences());
        }
    }

    private void applyCountry(RegionOption option) {
        if (option.code().equals(settings.preferences().country())) {
            return;
        }
        try {
            settings.setCountry(option.code());
            report("Country set to " + option.label());
        } catch (IllegalArgumentException ex) {
            report("That country code isn't supported");
            sync(settings.preferences());
        }
    }

    private void onToggleCategory(NewsCategory category) {
        if (settings == null) {
            return;
        }
        settings.toggleCategory(category);
        boolean preferred = settings.preferences().prefers(category);
        report(preferred
                ? "Home now includes " + category.displayName()
                : "Home no longer filtered to " + category.displayName());
        sync(settings.preferences());
    }

    private void onPreferencesChanged(UserPreferences preferences) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> sync(preferences));
            return;
        }
        sync(preferences);
    }

    private void sync(UserPreferences preferences) {
        syncing = true;
        try {
            selectThemeSilently(preferences.theme());
            selectRegionSilently(languageCombo, preferences.language());
            selectRegionSilently(countryCombo, preferences.country());

            int selectedCategories = 0;
            for (Map.Entry<NewsCategory, ToggleButton> entry : categoryButtons.entrySet()) {
                boolean selected = preferences.prefers(entry.getKey());
                entry.getValue().setSelected(selected);
                if (selected) {
                    selectedCategories++;
                }
            }
            boolean anyCategories = selectedCategories > 0;
            categorySummary.setText(anyCategories
                    ? "Home shows " + selectedCategories
                        + (selectedCategories == 1 ? " selected section." : " selected sections.")
                    : "No categories selected \u2014 the Home feed shows every section.");

            rebuildSourceList(preferences.preferredSources());
        } finally {
            syncing = false;
        }
    }

    private void selectThemeSilently(ThemeMode mode) {
        ToggleButton target = mode == ThemeMode.DARK ? themeDark : themeLight;
        if (!target.isSelected()) {
            themeGroup.selectToggle(target);
        }
    }

    private static void selectRegionSilently(ComboBox<RegionOption> combo, String code) {
        RegionOption match = combo.getItems().stream()
                .filter(option -> option.code().equals(code))
                .findFirst()
                .orElse(null);
        if (match == null) {
            match = new RegionOption(code, code.toUpperCase(Locale.ENGLISH) + " (" + code + ")");
            combo.getItems().add(match);
        }
        if (!match.equals(combo.getValue())) {
            combo.setValue(match);
        }
    }

    private void rebuildSourceList(Set<String> sources) {
        sourceList.getChildren().clear();
        if (sources.isEmpty()) {
            show(sourceEmptyHint, true);
            return;
        }
        show(sourceEmptyHint, false);
        for (String source : sources) {
            Label name = new Label(source);
            name.getStyleClass().add("source-pill-text");

            Button remove = new Button();
            remove.getStyleClass().add("source-pill-remove");
            SVGPath icon = new SVGPath();
            icon.setContent(ICON_CLOSE);
            icon.getStyleClass().add("icon");
            remove.setGraphic(icon);
            remove.setTooltip(new Tooltip("Remove source"));
            remove.setAccessibleText("Remove " + source + " from preferred sources");
            remove.setOnAction(event -> {
                if (settings == null) {
                    return;
                }
                settings.removeSource(source);
                report("Removed " + source + " from preferred sources");
            });

            HBox pill = new HBox(6, name, remove);
            pill.getStyleClass().add("source-pill");
            pill.setAlignment(Pos.CENTER_LEFT);
            sourceList.getChildren().add(pill);
        }
    }

    private void report(String message) {
        if (statusReporter != null) {
            statusReporter.accept(message);
        }
    }

    private static void show(javafx.scene.Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
