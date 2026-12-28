package com.checkflist.ui;

import java.nio.file.Path;
import java.util.prefs.Preferences;

import com.checkflist.model.ArtworkType;
import com.checkflist.ui.FeatureVisibilityConfig.Feature;

/**
 * Local persistence for UI preferences using standard JDK {@link Preferences}.
 */
public final class AppPreferences {

    /** Visual section grouping mode for the history list. */
    public enum HistoryGrouping {
        NONE,
        MONTH,
        YEAR
    }

    /** Display mode for the artwork-type tabs in the top bar. */
    public enum TypeTabDisplayMode {
        ICONS_ONLY,
        ICONS_AND_TEXT,
        TEXT_ONLY
    }

    private static final String KEY_DEFAULT_TAB = "default_tab";
    private static final String KEY_DEFAULT_PENDING = "default_pending";
    private static final String KEY_HISTORY_NEWEST = "history_newest_first";
    private static final String KEY_HISTORY_GROUPING = "history_grouping";
    private static final String KEY_TYPE_TAB_DISPLAY_MODE = "type_tab_display_mode";
    private static final String KEY_COLLAPSE_PENDING_DEFAULT = "collapse_pending_default";
    private static final String KEY_COLLAPSE_PAST_HISTORY_DEFAULT = "collapse_past_history_default";
    private static final String KEY_DATA_DIR = "data_dir";

    private static final String TAB_ALL = "ALL";

    private AppPreferences() {
    }

    /** Returns the initial tab artwork type ({@code null} represents "Todo"). */
    public static ArtworkType getDefaultTab() {
        try {
            String value = prefs().get(KEY_DEFAULT_TAB, TAB_ALL);
            if (TAB_ALL.equals(value)) {
                return null;
            }
            return ArtworkType.valueOf(value);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** Saves the initial tab artwork type ({@code null} represents "Todo"). */
    public static void setDefaultTab(ArtworkType type) {
        try {
            prefs().put(KEY_DEFAULT_TAB, type == null ? TAB_ALL : type.name());
        } catch (RuntimeException ignored) {
        }
    }

    /** Indicates whether the initial view on startup is "Pendientes" (defaults to {@code true}). */
    public static boolean isDefaultPending() {
        try {
            return prefs().getBoolean(KEY_DEFAULT_PENDING, true);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    /** Saves whether the initial view should be "Pendientes" or "Historial". */
    public static void setDefaultPending(boolean pending) {
        try {
            prefs().putBoolean(KEY_DEFAULT_PENDING, pending);
        } catch (RuntimeException ignored) {
        }
    }

    /** Indicates whether history sorts newest to oldest (defaults to {@code true}). */
    public static boolean isHistoryNewestFirst() {
        try {
            return prefs().getBoolean(KEY_HISTORY_NEWEST, true);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    /** Saves the chronological sort order of the history list. */
    public static void setHistoryNewestFirst(boolean newestFirst) {
        try {
            prefs().putBoolean(KEY_HISTORY_NEWEST, newestFirst);
        } catch (RuntimeException ignored) {
        }
    }

    /** Returns the history grouping mode (defaults to {@link HistoryGrouping#MONTH}). */
    public static HistoryGrouping getHistoryGrouping() {
        try {
            String value = prefs().get(KEY_HISTORY_GROUPING, HistoryGrouping.MONTH.name());
            return HistoryGrouping.valueOf(value);
        } catch (RuntimeException ex) {
            return HistoryGrouping.MONTH;
        }
    }

    /** Saves the history grouping mode. */
    public static void setHistoryGrouping(HistoryGrouping grouping) {
        try {
            HistoryGrouping safe = grouping == null ? HistoryGrouping.NONE : grouping;
            prefs().put(KEY_HISTORY_GROUPING, safe.name());
        } catch (RuntimeException ignored) {
        }
    }

    /** Returns the display mode for artwork-type tabs (defaults to {@link TypeTabDisplayMode#ICONS_AND_TEXT}). */
    public static TypeTabDisplayMode getTypeTabDisplayMode() {
        try {
            String value = prefs().get(KEY_TYPE_TAB_DISPLAY_MODE, TypeTabDisplayMode.ICONS_AND_TEXT.name());
            return TypeTabDisplayMode.valueOf(value);
        } catch (RuntimeException ex) {
            return TypeTabDisplayMode.ICONS_AND_TEXT;
        }
    }

    /** Saves the display mode for artwork-type tabs. */
    public static void setTypeTabDisplayMode(TypeTabDisplayMode mode) {
        try {
            TypeTabDisplayMode safe = mode == null ? TypeTabDisplayMode.ICONS_AND_TEXT : mode;
            prefs().put(KEY_TYPE_TAB_DISPLAY_MODE, safe.name());
        } catch (RuntimeException ignored) {
        }
    }

    /** Indicates whether the "Pendientes" section starts collapsed (keeping "En curso" open). */
    public static boolean isCollapsePendingDefault() {
        try {
            return prefs().getBoolean(KEY_COLLAPSE_PENDING_DEFAULT, false);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** Saves whether the "Pendientes" section starts collapsed. */
    public static void setCollapsePendingDefault(boolean collapsed) {
        try {
            prefs().putBoolean(KEY_COLLAPSE_PENDING_DEFAULT, collapsed);
        } catch (RuntimeException ignored) {
        }
    }

    /** Indicates whether past periods in History start collapsed (leaving only current month/year open). */
    public static boolean isCollapsePastHistoryDefault() {
        try {
            return prefs().getBoolean(KEY_COLLAPSE_PAST_HISTORY_DEFAULT, false);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** Saves whether past periods in History start collapsed. */
    public static void setCollapsePastHistoryDefault(boolean collapsed) {
        try {
            prefs().putBoolean(KEY_COLLAPSE_PAST_HISTORY_DEFAULT, collapsed);
        } catch (RuntimeException ignored) {
        }
    }

    /** Returns the persisted visibility configuration for all 13 optional features. */
    public static FeatureVisibilityConfig getFeatureVisibility() {
        return new FeatureVisibilityConfig(
                isFeatureEnabled(Feature.CATEGORIES),
                isFeatureEnabled(Feature.FRANCHISES),
                isFeatureEnabled(Feature.FILM_DURATION),
                isFeatureEnabled(Feature.VIDEOGAME_DURATION),
                isFeatureEnabled(Feature.SERIE_SEASONS_EPISODES),
                isFeatureEnabled(Feature.BOOK_PAGES),
                isFeatureEnabled(Feature.BOOK_CHAPTERS),
                isFeatureEnabled(Feature.REVIEW_PLATFORM),
                isFeatureEnabled(Feature.REVIEW_SERIE_SEASONS),
                isFeatureEnabled(Feature.REVIEW_GAME_DLC),
                isFeatureEnabled(Feature.REVIEW_RATING),
                isFeatureEnabled(Feature.REVIEW_NOTES),
                isFeatureEnabled(Feature.REVIEW_DATES));
    }

    /** Returns whether the given optional feature is enabled (defaults to {@code true}). */
    public static boolean isFeatureEnabled(Feature feature) {
        if (feature == null) {
            return true;
        }
        try {
            return prefs().getBoolean(feature.prefKey(), true);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    /** Persists whether the given optional feature is visible in the UI. */
    public static void setFeatureEnabled(Feature feature, boolean enabled) {
        if (feature == null) {
            return;
        }
        try {
            prefs().putBoolean(feature.prefKey(), enabled);
        } catch (RuntimeException ignored) {
        }
    }

    /** Re-enables all 13 optional features. */
    public static void resetFeatureVisibility() {
        for (Feature feature : Feature.values()) {
            setFeatureEnabled(feature, true);
        }
    }

    /**
     * Returns the custom data directory configured by the user, or {@code null}
     * when using the default directory ({@code ~/.localcheckflist}).
     */
    public static Path getCustomDataDir() {
        try {
            String value = prefs().get(KEY_DATA_DIR, "");
            if (value == null || value.isBlank()) {
                return null;
            }
            return Path.of(value).toAbsolutePath().normalize();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * Persists a custom data directory, or clears the setting to revert to the
     * default directory when {@code directory} is {@code null}.
     */
    public static void setCustomDataDir(Path directory) {
        try {
            if (directory == null) {
                prefs().remove(KEY_DATA_DIR);
            } else {
                prefs().put(KEY_DATA_DIR, directory.toAbsolutePath().normalize().toString());
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static Preferences prefs() {
        return Preferences.userNodeForPackage(AppPreferences.class);
    }
}
