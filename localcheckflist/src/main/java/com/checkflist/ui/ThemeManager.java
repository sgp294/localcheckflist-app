package com.checkflist.ui;

import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.prefs.Preferences;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/**
 * Manages centralized loading of {@code styles.css}, application icon wiring,
 * theme selection (system, light, or dark), and persistent color customization
 * for both modes across all open windows and dialogs.
 */
public final class ThemeManager {

    /** Appearance mode chosen by the user. */
    public enum ThemeMode {
        SYSTEM,
        LIGHT,
        DARK
    }

    /** Primary editable colors for a theme mode (light or dark). */
    public record PaletteColors(
            String accent,
            String background,
            String surface,
            String stars,
            String partTag) {
    }

    /** Built-in quick color presets with light and dark variants. */
    public enum ColorPreset {
        YELLOW(
                "Amarillo",
                new PaletteColors("#e0a800", "#f4f5f7", "#ffffff", "#c98a00", "#7c3aed"),
                new PaletteColors("#eab308", "#111317", "#191d24", "#facc15", "#a78bfa")),
        BLUE(
                "Azul",
                new PaletteColors("#2563eb", "#f2f5fa", "#ffffff", "#c98a00", "#7c3aed"),
                new PaletteColors("#60a5fa", "#0f141e", "#171f2e", "#fbbf24", "#a78bfa")),
        GREEN(
                "Verde",
                new PaletteColors("#0f766e", "#f2f6f5", "#ffffff", "#c98a00", "#7c3aed"),
                new PaletteColors("#2dd4bf", "#101819", "#182325", "#fbbf24", "#a78bfa")),
        PURPLE(
                "Morado",
                new PaletteColors("#7c3aed", "#f5f3fa", "#ffffff", "#c98a00", "#0d9488"),
                new PaletteColors("#a78bfa", "#13111c", "#1c1929", "#fbbf24", "#2dd4bf"));

        private final String label;
        private final PaletteColors light;
        private final PaletteColors dark;

        ColorPreset(String label, PaletteColors light, PaletteColors dark) {
            this.label = label;
            this.light = light;
            this.dark = dark;
        }

        public String getLabel() {
            return label;
        }

        public PaletteColors getLight() {
            return light;
        }

        public PaletteColors getDark() {
            return dark;
        }
    }

    private static final String STYLESHEET_PATH = "/ui/styles.css";
    private static final String APP_ICON_PATH = "/ui/app-icon.png";
    private static final String DARK_THEME_CLASS = "dark-theme";
    private static final String KEY_MODE = "theme_mode";

    private static final String KEY_LIGHT_ACCENT = "light_accent_color";
    private static final String KEY_LIGHT_BG = "light_background_color";
    private static final String KEY_LIGHT_SURFACE = "light_surface_color";
    private static final String KEY_LIGHT_STARS = "light_stars_color";
    private static final String KEY_LIGHT_PART_TAG = "light_part_tag_color";

    private static final String KEY_DARK_ACCENT = "dark_accent_color";
    private static final String KEY_DARK_BG = "dark_background_color";
    private static final String KEY_DARK_SURFACE = "dark_surface_color";
    private static final String KEY_DARK_STARS = "dark_stars_color";
    private static final String KEY_DARK_PART_TAG = "dark_part_tag_color";

    private static final String KEY_CUSTOM_SAVED = "custom_preset_saved";
    private static final String KEY_CUSTOM_LIGHT_ACCENT = "custom_light_accent_color";
    private static final String KEY_CUSTOM_LIGHT_BG = "custom_light_background_color";
    private static final String KEY_CUSTOM_LIGHT_SURFACE = "custom_light_surface_color";
    private static final String KEY_CUSTOM_LIGHT_STARS = "custom_light_stars_color";
    private static final String KEY_CUSTOM_LIGHT_PART_TAG = "custom_light_part_tag_color";

    private static final String KEY_CUSTOM_DARK_ACCENT = "custom_dark_accent_color";
    private static final String KEY_CUSTOM_DARK_BG = "custom_dark_background_color";
    private static final String KEY_CUSTOM_DARK_SURFACE = "custom_dark_surface_color";
    private static final String KEY_CUSTOM_DARK_STARS = "custom_dark_stars_color";
    private static final String KEY_CUSTOM_DARK_PART_TAG = "custom_dark_part_tag_color";

    private record ResolvedTheme(boolean darkSurface, Color surface, Color text, String css) {
    }

    private static final Map<Scene, Stage> ACTIVE_SCENES = new LinkedHashMap<>();
    private static ThemeMode currentMode = loadMode();
    private static PaletteColors lightColors = loadPalette(
            KEY_LIGHT_ACCENT, KEY_LIGHT_BG, KEY_LIGHT_SURFACE, KEY_LIGHT_STARS, KEY_LIGHT_PART_TAG,
            ColorPreset.YELLOW.getLight(),
            new PaletteColors("#f5c518", "#ececef", "#ffffff", "#c99700", "#7c3aed"),
            new PaletteColors("#e5b324", "#f1f1f3", "#ffffff", "#c79200", "#7c3aed"));
    private static PaletteColors darkColors = loadPalette(
            KEY_DARK_ACCENT, KEY_DARK_BG, KEY_DARK_SURFACE, KEY_DARK_STARS, KEY_DARK_PART_TAG,
            ColorPreset.YELLOW.getDark(),
            new PaletteColors("#f5c518", "#121214", "#1a1b1e", "#f5c518", "#a78bfa"),
            new PaletteColors("#e5b324", "#141619", "#1d2025", "#f0be35", "#a78bfa"));
    private static boolean customPresetSaved = loadCustomPresetSaved();
    private static PaletteColors customLightColors = loadPalette(
            KEY_CUSTOM_LIGHT_ACCENT, KEY_CUSTOM_LIGHT_BG, KEY_CUSTOM_LIGHT_SURFACE,
            KEY_CUSTOM_LIGHT_STARS, KEY_CUSTOM_LIGHT_PART_TAG,
            ColorPreset.YELLOW.getLight(), null);
    private static PaletteColors customDarkColors = loadPalette(
            KEY_CUSTOM_DARK_ACCENT, KEY_CUSTOM_DARK_BG, KEY_CUSTOM_DARK_SURFACE,
            KEY_CUSTOM_DARK_STARS, KEY_CUSTOM_DARK_PART_TAG,
            ColorPreset.YELLOW.getDark(), null);
    private static boolean systemListenerRegistered;
    private static Image appIcon;
    private static boolean appIconLoaded;

    private static final ChangeListener<ColorScheme> SYSTEM_LISTENER = (obs, previous, current) -> {
        if (currentMode == ThemeMode.SYSTEM) {
            applyToAll();
        }
    };

    private ThemeManager() {
    }

    /** Returns the currently active theme mode. */
    public static ThemeMode getMode() {
        return currentMode;
    }

    /**
     * Changes the theme mode, persists it, and applies it immediately to all
     * open windows and dialogs.
     */
    public static void setMode(ThemeMode mode) {
        currentMode = mode == null ? ThemeMode.SYSTEM : mode;
        saveKey(KEY_MODE, currentMode.name());
        applyToAll();
    }

    /** Returns the configured light mode palette. */
    public static PaletteColors getLightColors() {
        return lightColors;
    }

    /** Updates and persists the light mode palette, refreshing all active scenes. */
    public static void setLightColors(PaletteColors colors) {
        lightColors = normalizePalette(colors, ColorPreset.YELLOW.getLight());
        savePalette(
                KEY_LIGHT_ACCENT, KEY_LIGHT_BG, KEY_LIGHT_SURFACE, KEY_LIGHT_STARS, KEY_LIGHT_PART_TAG,
                lightColors);
        applyToAll();
    }

    /** Returns the configured dark mode palette. */
    public static PaletteColors getDarkColors() {
        return darkColors;
    }

    /** Updates and persists the dark mode palette, refreshing all active scenes. */
    public static void setDarkColors(PaletteColors colors) {
        darkColors = normalizePalette(colors, ColorPreset.YELLOW.getDark());
        savePalette(
                KEY_DARK_ACCENT, KEY_DARK_BG, KEY_DARK_SURFACE, KEY_DARK_STARS, KEY_DARK_PART_TAG,
                darkColors);
        applyToAll();
    }

    /** Applies one of the built-in presets to both light and dark modes. */
    public static void applyPreset(ColorPreset preset) {
        Objects.requireNonNull(preset, "Color preset is required");
        lightColors = preset.getLight();
        darkColors = preset.getDark();
        savePalette(
                KEY_LIGHT_ACCENT, KEY_LIGHT_BG, KEY_LIGHT_SURFACE, KEY_LIGHT_STARS, KEY_LIGHT_PART_TAG,
                lightColors);
        savePalette(
                KEY_DARK_ACCENT, KEY_DARK_BG, KEY_DARK_SURFACE, KEY_DARK_STARS, KEY_DARK_PART_TAG,
                darkColors);
        applyToAll();
    }

    /** Resets both modes to the default palette (IMDb yellow). */
    public static void resetColors() {
        applyPreset(ColorPreset.YELLOW);
    }

    /** Indicates whether the user has saved a custom theme preset. */
    public static boolean hasCustomPreset() {
        return customPresetSaved;
    }

    /** Returns the saved custom dark-mode palette (for preview swatches), or {@code null} if none is saved. */
    public static PaletteColors getCustomDarkColors() {
        return customPresetSaved ? customDarkColors : null;
    }

    /** Saves the current light and dark palettes into the persistent custom theme slot. */
    public static void saveCurrentAsCustomPreset() {
        customLightColors = lightColors;
        customDarkColors = darkColors;
        customPresetSaved = true;
        savePalette(
                KEY_CUSTOM_LIGHT_ACCENT, KEY_CUSTOM_LIGHT_BG, KEY_CUSTOM_LIGHT_SURFACE,
                KEY_CUSTOM_LIGHT_STARS, KEY_CUSTOM_LIGHT_PART_TAG,
                customLightColors);
        savePalette(
                KEY_CUSTOM_DARK_ACCENT, KEY_CUSTOM_DARK_BG, KEY_CUSTOM_DARK_SURFACE,
                KEY_CUSTOM_DARK_STARS, KEY_CUSTOM_DARK_PART_TAG,
                customDarkColors);
        saveKey(KEY_CUSTOM_SAVED, Boolean.TRUE.toString());
    }

    /** Applies the saved custom theme preset if available. */
    public static boolean applyCustomPreset() {
        if (!customPresetSaved) {
            return false;
        }
        lightColors = customLightColors;
        darkColors = customDarkColors;
        savePalette(
                KEY_LIGHT_ACCENT, KEY_LIGHT_BG, KEY_LIGHT_SURFACE, KEY_LIGHT_STARS, KEY_LIGHT_PART_TAG,
                lightColors);
        savePalette(
                KEY_DARK_ACCENT, KEY_DARK_BG, KEY_DARK_SURFACE, KEY_DARK_STARS, KEY_DARK_PART_TAG,
                darkColors);
        applyToAll();
        return true;
    }

    /** Converts a JavaFX {@link Color} into {@code #rrggbb} hexadecimal format. */
    public static String toHex(Color color) {
        if (color == null) {
            return "#000000";
        }
        int r = (int) Math.round(clamp01(color.getRed()) * 255);
        int g = (int) Math.round(clamp01(color.getGreen()) * 255);
        int b = (int) Math.round(clamp01(color.getBlue()) * 255);
        return String.format(Locale.ROOT, "#%02x%02x%02x", r, g, b);
    }

    /** Parses a hexadecimal color string, returning {@code fallback} if invalid. */
    public static Color parseColor(String hex, Color fallback) {
        if (hex == null || hex.isBlank()) {
            return fallback;
        }
        try {
            return Color.web(hex.trim());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    /**
     * Applies the stylesheet, app icon, theme class, and custom color variables
     * to the given scene and stage.
     */
    public static void apply(Scene scene, Stage stage) {
        ensureSystemListener();

        URL stylesheetUrl = ThemeManager.class.getResource(STYLESHEET_PATH);
        if (stylesheetUrl == null) {
            throw new IllegalStateException("Stylesheet not found: " + STYLESHEET_PATH);
        }
        String stylesheet = stylesheetUrl.toExternalForm();
        if (!scene.getStylesheets().contains(stylesheet)) {
            scene.getStylesheets().add(stylesheet);
        }

        ACTIVE_SCENES.put(scene, stage);
        applyToScene(scene, stage);

        if (stage != null) {
            applyIcon(stage);
            stage.addEventHandler(WindowEvent.WINDOW_SHOWN,
                    event -> Platform.runLater(() -> applyToScene(scene, stage)));
            stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> ACTIVE_SCENES.remove(scene));
        }
    }

    private static void applyIcon(Stage stage) {
        Image icon = getAppIcon();
        if (icon != null && !stage.getIcons().contains(icon)) {
            stage.getIcons().add(icon);
        }
    }

    private static Image getAppIcon() {
        if (!appIconLoaded) {
            appIconLoaded = true;
            URL iconUrl = ThemeManager.class.getResource(APP_ICON_PATH);
            if (iconUrl != null) {
                Image image = new Image(iconUrl.toExternalForm());
                if (!image.isError()) {
                    appIcon = image;
                }
            }
        }
        return appIcon;
    }

    private static void ensureSystemListener() {
        if (!systemListenerRegistered) {
            Platform.getPreferences().colorSchemeProperty().addListener(SYSTEM_LISTENER);
            systemListenerRegistered = true;
        }
    }

    private static void applyToAll() {
        for (Map.Entry<Scene, Stage> entry : ACTIVE_SCENES.entrySet()) {
            applyToScene(entry.getKey(), entry.getValue());
        }
    }

    private static void applyToScene(Scene scene, Stage stage) {
        Parent root = scene.getRoot();
        if (root == null) {
            return;
        }
        boolean dark = switch (currentMode) {
            case DARK -> true;
            case LIGHT -> false;
            case SYSTEM -> Platform.getPreferences().getColorScheme() == ColorScheme.DARK;
        };

        if (dark) {
            if (!root.getStyleClass().contains(DARK_THEME_CLASS)) {
                root.getStyleClass().add(DARK_THEME_CLASS);
            }
        } else {
            root.getStyleClass().remove(DARK_THEME_CLASS);
        }

        PaletteColors palette = dark ? darkColors : lightColors;
        ResolvedTheme resolved = buildCssVariables(palette, dark);
        root.setStyle(resolved.css());

        if (stage != null && stage.isShowing()) {
            WindowTitleBarTheme.apply(stage, resolved.darkSurface(), resolved.surface(), resolved.text());
        }
    }

    private static ResolvedTheme buildCssVariables(PaletteColors palette, boolean darkMode) {
        Color accent = parseColor(palette.accent(), Color.web(darkMode ? "#eab308" : "#e0a800"));
        Color background = parseColor(palette.background(), Color.web(darkMode ? "#111317" : "#f4f5f7"));
        Color surface = parseColor(palette.surface(), Color.web(darkMode ? "#191d24" : "#ffffff"));
        Color stars = parseColor(palette.stars(), Color.web(darkMode ? "#facc15" : "#c98a00"));
        Color partTag = parseColor(palette.partTag(), Color.web(darkMode ? "#a78bfa" : "#7c3aed"));

        boolean darkSurface = luminance(surface) < 0.5;
        Color text = darkSurface ? Color.web("#f1f5f9") : Color.web("#111827");
        Color mutedText = darkSurface
                ? surface.interpolate(Color.web("#e2e8f0"), 0.58)
                : surface.interpolate(Color.web("#111827"), 0.56);
        Color subtleSurface = darkSurface
                ? surface.interpolate(Color.WHITE, 0.05)
                : surface.interpolate(Color.BLACK, 0.035);
        Color hoverSurface = darkSurface
                ? surface.interpolate(Color.WHITE, 0.08)
                : surface.interpolate(Color.BLACK, 0.025);
        Color border = darkSurface
                ? surface.interpolate(Color.WHITE, 0.10)
                : surface.interpolate(Color.BLACK, 0.10);

        Color accentHover = darkMode
                ? accent.interpolate(Color.WHITE, 0.14)
                : accent.interpolate(Color.BLACK, 0.08);
        Color accentText = luminance(accent) > 0.42
                ? Color.web("#111317")
                : Color.web("#ffffff");
        Color accentSoftBg = surface.interpolate(accent, darkSurface ? 0.17 : 0.12);
        Color partTagSoftBg = surface.interpolate(partTag, darkSurface ? 0.18 : 0.11);

        // Ensure readable contrast when the accent color is used as text or border on surface.
        Color accentLink = accent;
        if (!darkSurface && luminance(accent) > 0.52) {
            accentLink = accent.interpolate(Color.BLACK, 0.42);
        } else if (darkSurface && luminance(accent) < 0.25) {
            accentLink = accent.interpolate(Color.WHITE, 0.40);
        }

        Color danger = darkSurface ? Color.web("#f87171") : Color.web("#dc2626");
        Color dangerHover = darkSurface ? Color.web("#fca5a5") : Color.web("#b91c1c");
        Color dangerText = darkSurface ? Color.web("#111317") : Color.web("#ffffff");
        Color dangerSoftBg = surface.interpolate(danger, darkSurface ? 0.17 : 0.10);
        String shadowColor = darkSurface ? "rgba(0, 0, 0, 0.36)" : "rgba(15, 23, 42, 0.08)";

        String css = "-fx-bg-color: " + toHex(background) + "; "
                + "-fx-surface-color: " + toHex(surface) + "; "
                + "-fx-surface-subtle-color: " + toHex(subtleSurface) + "; "
                + "-fx-surface-hover-color: " + toHex(hoverSurface) + "; "
                + "-fx-text-color: " + toHex(text) + "; "
                + "-fx-text-muted-color: " + toHex(mutedText) + "; "
                + "-fx-border-line-color: " + toHex(border) + "; "
                + "-fx-accent-color: " + toHex(accent) + "; "
                + "-fx-accent-hover-color: " + toHex(accentHover) + "; "
                + "-fx-accent-text-color: " + toHex(accentText) + "; "
                + "-fx-accent-link-color: " + toHex(accentLink) + "; "
                + "-fx-accent-soft-bg: " + toHex(accentSoftBg) + "; "
                + "-fx-stars-color: " + toHex(stars) + "; "
                + "-fx-part-tag-color: " + toHex(partTag) + "; "
                + "-fx-part-tag-soft-bg: " + toHex(partTagSoftBg) + "; "
                + "-fx-danger-color: " + toHex(danger) + "; "
                + "-fx-danger-hover-color: " + toHex(dangerHover) + "; "
                + "-fx-danger-text-color: " + toHex(dangerText) + "; "
                + "-fx-danger-soft-bg: " + toHex(dangerSoftBg) + "; "
                + "-fx-shadow-color: " + shadowColor + ";";
        return new ResolvedTheme(darkSurface, surface, text, css);
    }

    private static double luminance(Color color) {
        return 0.299 * color.getRed() + 0.587 * color.getGreen() + 0.114 * color.getBlue();
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static PaletteColors normalizePalette(PaletteColors colors, PaletteColors fallback) {
        if (colors == null) {
            return fallback;
        }
        return new PaletteColors(
                toHex(parseColor(colors.accent(), Color.web(fallback.accent()))),
                toHex(parseColor(colors.background(), Color.web(fallback.background()))),
                toHex(parseColor(colors.surface(), Color.web(fallback.surface()))),
                toHex(parseColor(colors.stars(), Color.web(fallback.stars()))),
                toHex(parseColor(colors.partTag(), Color.web(fallback.partTag()))));
    }

    private static ThemeMode loadMode() {
        try {
            Preferences prefs = Preferences.userNodeForPackage(ThemeManager.class);
            return ThemeMode.valueOf(prefs.get(KEY_MODE, ThemeMode.SYSTEM.name()));
        } catch (RuntimeException ex) {
            return ThemeMode.SYSTEM;
        }
    }

    private static boolean loadCustomPresetSaved() {
        try {
            Preferences prefs = Preferences.userNodeForPackage(ThemeManager.class);
            return Boolean.parseBoolean(prefs.get(KEY_CUSTOM_SAVED, "false"));
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static PaletteColors loadPalette(
            String accentKey,
            String bgKey,
            String surfaceKey,
            String starsKey,
            String partTagKey,
            PaletteColors fallback,
            PaletteColors... legacyPalettes) {
        try {
            Preferences prefs = Preferences.userNodeForPackage(ThemeManager.class);
            PaletteColors loaded = new PaletteColors(
                    prefs.get(accentKey, fallback.accent()),
                    prefs.get(bgKey, fallback.background()),
                    prefs.get(surfaceKey, fallback.surface()),
                    prefs.get(starsKey, fallback.stars()),
                    prefs.get(partTagKey, fallback.partTag()));
            if (legacyPalettes != null) {
                for (PaletteColors legacy : legacyPalettes) {
                    if (legacy != null && loaded.equals(legacy)) {
                        savePalette(accentKey, bgKey, surfaceKey, starsKey, partTagKey, fallback);
                        return fallback;
                    }
                }
            }
            return loaded;
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static void savePalette(
            String accentKey,
            String bgKey,
            String surfaceKey,
            String starsKey,
            String partTagKey,
            PaletteColors colors) {
        saveKey(accentKey, colors.accent());
        saveKey(bgKey, colors.background());
        saveKey(surfaceKey, colors.surface());
        saveKey(starsKey, colors.stars());
        saveKey(partTagKey, colors.partTag());
    }

    private static void saveKey(String key, String value) {
        try {
            Preferences.userNodeForPackage(ThemeManager.class).put(key, value);
        } catch (RuntimeException ignored) {
            // If the environment blocks persisting preferences, the change stays active in memory.
        }
    }
}
