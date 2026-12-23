package com.checkflist.ui;

import java.util.prefs.Preferences;

import com.checkflist.model.ArtworkType;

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

    private static final String KEY_DEFAULT_TAB = "default_tab";
    private static final String KEY_DEFAULT_PENDING = "default_pending";
    private static final String KEY_HISTORY_NEWEST = "history_newest_first";
    private static final String KEY_HISTORY_GROUPING = "history_grouping";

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

    private static Preferences prefs() {
        return Preferences.userNodeForPackage(AppPreferences.class);
    }
}
