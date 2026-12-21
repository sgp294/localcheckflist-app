package com.checkflist.ui;

import java.util.prefs.Preferences;

import com.checkflist.model.ArtworkType;

/**
 * Persistencia local de preferencias de interfaz usando
 * {@link Preferences} del JDK estándar.
 */
public final class AppPreferences {

    /** Modo de separación visual en la lista de historial. */
    public enum HistoryGrouping {
        NONE,
        MONTH,
        YEAR
    }

    private static final String KEY_DEFAULT_TAB = "pestana_inicial";
    private static final String KEY_DEFAULT_PENDING = "vista_inicial_pendientes";
    private static final String KEY_HISTORY_NEWEST = "historial_mas_recientes";
    private static final String KEY_HISTORY_GROUPING = "historial_agrupacion";

    private static final String TAB_ALL = "ALL";

    private AppPreferences() {
    }

    /** Devuelve el tipo de pestaña inicial ({@code null} representa «Todo»). */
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

    /** Guarda el tipo de pestaña inicial ({@code null} representa «Todo»). */
    public static void setDefaultTab(ArtworkType type) {
        try {
            prefs().put(KEY_DEFAULT_TAB, type == null ? TAB_ALL : type.name());
        } catch (RuntimeException ignored) {
        }
    }

    /** Indica si la vista inicial al abrir la app es «Pendientes» (por defecto sí). */
    public static boolean isDefaultPending() {
        try {
            return prefs().getBoolean(KEY_DEFAULT_PENDING, true);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    /** Guarda si la vista inicial debe ser «Pendientes» o «Historial». */
    public static void setDefaultPending(boolean pending) {
        try {
            prefs().putBoolean(KEY_DEFAULT_PENDING, pending);
        } catch (RuntimeException ignored) {
        }
    }

    /** Indica si el historial ordena de más reciente a más antiguo (por defecto sí). */
    public static boolean isHistoryNewestFirst() {
        try {
            return prefs().getBoolean(KEY_HISTORY_NEWEST, true);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    /** Guarda el orden cronológico del historial. */
    public static void setHistoryNewestFirst(boolean newestFirst) {
        try {
            prefs().putBoolean(KEY_HISTORY_NEWEST, newestFirst);
        } catch (RuntimeException ignored) {
        }
    }

    /** Devuelve el modo de separadores del historial (por defecto por mes). */
    public static HistoryGrouping getHistoryGrouping() {
        try {
            String value = prefs().get(KEY_HISTORY_GROUPING, HistoryGrouping.MONTH.name());
            return HistoryGrouping.valueOf(value);
        } catch (RuntimeException ex) {
            return HistoryGrouping.MONTH;
        }
    }

    /** Guarda el modo de separadores del historial. */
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
