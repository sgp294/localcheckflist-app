package com.checkflist.ui;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Film;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.service.ArtworkSortOption;
import com.checkflist.service.RatingFilter;
import com.checkflist.ui.AppPreferences.HistoryGrouping;
import com.checkflist.ui.AppPreferences.TypeTabDisplayMode;

/**
 * Spanish display-formatting utilities for partial dates, counts, artwork
 * types, review states, and book formats.
 */
public final class Formats {

    private static final String[] SHORT_MONTHS = {
        "ene", "feb", "mar", "abr", "may", "jun",
        "jul", "ago", "sep", "oct", "nov", "dic"
    };

    private static final String[] FULL_MONTHS = {
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    };

    private static final Pattern FULL_DATE = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})$");
    private static final Pattern YEAR_MONTH = Pattern.compile("^(\\d{4})-(\\d{2})$");
    private static final Pattern YEAR_ONLY = Pattern.compile("^(\\d{4})$");

    private Formats() {
    }

    /**
     * Formats a partial date ({@code YYYY-MM-DD}, {@code YYYY-MM},
     * {@code YYYY}, or empty) using compact Spanish style.
     */
    public static String formatPartialDate(String raw, String emptyFallback) {
        if (raw == null || raw.isBlank()) {
            return emptyFallback;
        }
        String value = raw.trim();

        Matcher fullMatcher = FULL_DATE.matcher(value);
        if (fullMatcher.matches()) {
            int year = Integer.parseInt(fullMatcher.group(1));
            int month = Integer.parseInt(fullMatcher.group(2));
            int day = Integer.parseInt(fullMatcher.group(3));
            if (month >= 1 && month <= 12 && day >= 1 && day <= 31) {
                return day + " " + SHORT_MONTHS[month - 1] + " " + year;
            }
        }

        Matcher monthMatcher = YEAR_MONTH.matcher(value);
        if (monthMatcher.matches()) {
            int year = Integer.parseInt(monthMatcher.group(1));
            int month = Integer.parseInt(monthMatcher.group(2));
            if (month >= 1 && month <= 12) {
                return SHORT_MONTHS[month - 1] + " " + year;
            }
        }

        Matcher yearMatcher = YEAR_ONLY.matcher(value);
        if (yearMatcher.matches()) {
            return yearMatcher.group(1);
        }

        return value;
    }

    /**
     * Formats the date/status shown on an artwork card for the active mode
     * ("Pendientes" or "Historial").
     */
    public static String formatCardDate(Optional<ReviewRecord> recordOpt, boolean pendingOnly) {
        if (pendingOnly) {
            if (recordOpt.isEmpty()) {
                return "";
            }
            ReviewRecord record = recordOpt.get();
            String start = formatPartialDate(record.beginDate(), "");
            if (start.isEmpty()) {
                return "";
            }
            return switch (record.state()) {
                case WATCHING -> "En curso desde: " + start;
                case PENDING -> "Estreno: " + start;
                case DONE -> "";
            };
        }

        if (recordOpt.isEmpty()) {
            return "Sin registros";
        }
        ReviewRecord record = recordOpt.get();
        if (record.state() == ReviewState.WATCHING) {
            String start = formatPartialDate(record.beginDate(), "");
            return start.isEmpty() ? "En curso" : "En curso · " + start;
        }
        return formatRecordDateRange(record);
    }

    /**
     * Formats the section header label used to group history records under the
     * selected mode ({@code MONTH}, {@code YEAR}, or {@code NONE}).
     */
    public static String formatHistorySectionLabel(
            ReviewRecord record,
            AppPreferences.HistoryGrouping grouping) {
        if (grouping == null || grouping == AppPreferences.HistoryGrouping.NONE) {
            return "";
        }
        if (record == null) {
            return "Sin fecha";
        }
        String preferred = !record.endDate().isEmpty() ? record.endDate() : record.beginDate();
        if (preferred == null || preferred.isBlank()) {
            return "Sin fecha";
        }
        String value = preferred.trim();

        Matcher fullMatcher = FULL_DATE.matcher(value);
        if (fullMatcher.matches()) {
            String year = fullMatcher.group(1);
            int month = Integer.parseInt(fullMatcher.group(2));
            if (grouping == AppPreferences.HistoryGrouping.YEAR) {
                return year;
            }
            if (month >= 1 && month <= 12) {
                return FULL_MONTHS[month - 1] + " " + year;
            }
            return year + " (sin mes)";
        }

        Matcher monthMatcher = YEAR_MONTH.matcher(value);
        if (monthMatcher.matches()) {
            String year = monthMatcher.group(1);
            int month = Integer.parseInt(monthMatcher.group(2));
            if (grouping == AppPreferences.HistoryGrouping.YEAR) {
                return year;
            }
            if (month >= 1 && month <= 12) {
                return FULL_MONTHS[month - 1] + " " + year;
            }
            return year + " (sin mes)";
        }

        Matcher yearMatcher = YEAR_ONLY.matcher(value);
        if (yearMatcher.matches()) {
            String year = yearMatcher.group(1);
            return grouping == AppPreferences.HistoryGrouping.YEAR
                    ? year
                    : year + " (sin mes)";
        }

        return "Sin fecha";
    }

    /** Formats a byte count into a compact Spanish human-readable string (B, KB, MB, GB). */
    public static String formatByteSize(long bytes) {
        long safe = Math.max(0L, bytes);
        Locale es = Locale.forLanguageTag("es");
        if (safe < 1024L) {
            return safe + " B";
        }
        double kb = safe / 1024.0;
        if (kb < 1024.0) {
            return String.format(es, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024.0) {
            return String.format(es, "%.1f MB", mb);
        }
        return String.format(es, "%.2f GB", mb / 1024.0);
    }

    /** Formats a completion count using singular or plural Spanish wording. */
    public static String formatTimes(int count) {
        return count == 1 ? "1 vez" : count + " veces";
    }

    /** Formats a completion count with a type-appropriate Spanish verb (Visto / Jugado / Leído). */
    public static String formatTimesForType(ArtworkType type, int count) {
        String verb = type == null ? "Completado" : switch (type) {
            case FILM, SERIE -> "Visto";
            case VIDEOGAME -> "Jugado";
            case BOOK -> "Leído";
        };
        return verb + " " + formatTimes(count);
    }

    /** Formats an average rating using Spanish locale (omitting trailing {@code ,0}). */
    public static String formatAverageRating(double average) {
        long rounded = Math.round(average);
        if (Math.abs(average - rounded) < 0.05) {
            return String.valueOf(rounded);
        }
        return String.format(Locale.forLanguageTag("es"), "%.1f", average);
    }

    /**
     * Builds a single line with type-specific artwork details separated by
     * " · ", omitting null or empty fields.
     */
    public static String formatArtworkDetails(Artwork artwork) {
        return formatArtworkDetails(artwork, FeatureVisibilityConfig.allEnabled());
    }

    /**
     * Builds a single line with type-specific artwork details separated by
     * " · ", omitting null, empty, or hidden fields according to {@code features}.
     */
    public static String formatArtworkDetails(Artwork artwork, FeatureVisibilityConfig features) {
        if (artwork == null) {
            return "";
        }
        FeatureVisibilityConfig effective = features == null ? FeatureVisibilityConfig.allEnabled() : features;
        List<String> parts = new ArrayList<>();
        switch (artwork) {
            case Film film -> {
                if (effective.showFilmDuration()) {
                    addMinutes(parts, film.getDuration());
                }
            }
            case Videogame game -> {
                if (effective.showVideogameDuration()) {
                    addHours(parts, game.getDuration());
                }
            }
            case Serie serie -> {
                if (effective.showFilmDuration()) {
                    addMinutes(parts, serie.getDuration());
                }
                if (effective.showSerieSeasonsEpisodes()) {
                    if (serie.getNumSeason() != null && serie.getNumSeason() > 0) {
                        int n = serie.getNumSeason();
                        parts.add(n == 1 ? "1 temporada" : n + " temporadas");
                    }
                    if (serie.getNumEpisodes() != null && serie.getNumEpisodes() > 0) {
                        int n = serie.getNumEpisodes();
                        parts.add(n == 1 ? "1 episodio" : n + " episodios");
                    }
                }
            }
            case Book book -> {
                if (effective.showBookPages() && book.getNumPages() != null && book.getNumPages() > 0) {
                    int n = book.getNumPages();
                    parts.add(n == 1 ? "1 página" : n + " páginas");
                }
                if (effective.showBookChapters() && book.getNumChapters() != null && book.getNumChapters() > 0) {
                    int n = book.getNumChapters();
                    parts.add(n == 1 ? "1 capítulo" : n + " capítulos");
                }
            }
            default -> {
            }
        }
        return String.join(" · ", parts);
    }

    /** Formats a record's date range for the artwork detail view and history cards. */
    public static String formatRecordDateRange(ReviewRecord record) {
        if (record == null) {
            return "Sin fecha";
        }
        String begin = formatPartialDate(record.beginDate(), "");
        String end = formatPartialDate(record.endDate(), "");

        if (record.state() == ReviewState.PENDING) {
            return begin.isEmpty() ? "Sin fecha" : "Estreno: " + begin;
        }
        if (record.state() == ReviewState.WATCHING) {
            return begin.isEmpty() ? "Sin fecha" : "Desde " + begin;
        }

        if (begin.isEmpty() && end.isEmpty()) {
            return "Sin fecha";
        }
        if (!begin.isEmpty() && !end.isEmpty()) {
            return begin.equals(end) ? begin : begin + " – " + end;
        }
        return !end.isEmpty() ? end : begin;
    }

    private static void addMinutes(List<String> parts, Float duration) {
        if (duration != null && duration > 0) {
            parts.add(Math.round(duration) + " min");
        }
    }

    private static void addHours(List<String> parts, Float hours) {
        if (hours != null && hours > 0) {
            int rounded = Math.round(hours);
            if (Math.abs(hours - rounded) < 0.001f) {
                parts.add(rounded + " h");
            } else {
                parts.add(String.format(Locale.forLanguageTag("es"), "%.1f h", hours));
            }
        }
    }

    /** Returns the Spanish display name for an artwork type. */
    public static String formatArtworkType(ArtworkType type) {
        if (type == null) {
            return "Obra";
        }
        return switch (type) {
            case FILM -> "Película";
            case SERIE -> "Serie";
            case VIDEOGAME -> "Videojuego";
            case BOOK -> "Libro";
        };
    }

    /** Returns the lowercase plural Spanish name for an artwork type. */
    public static String formatArtworkTypePluralLower(ArtworkType type) {
        if (type == null) {
            return "obras";
        }
        return switch (type) {
            case FILM -> "películas";
            case SERIE -> "series";
            case VIDEOGAME -> "videojuegos";
            case BOOK -> "libros";
        };
    }

    /** Returns the Spanish display name for a consumption state. */
    public static String formatReviewState(ReviewState state) {
        if (state == null) {
            return "";
        }
        return switch (state) {
            case PENDING -> "Pendiente";
            case WATCHING -> "En curso";
            case DONE -> "Terminado";
        };
    }

    /** Returns the Spanish display name for a book format. */
    public static String formatBookFormat(BookFormat format) {
        if (format == null) {
            return "";
        }
        return switch (format) {
            case PAPER -> "Físico";
            case DIGITAL -> "Digital";
            case AUDIOBOOK -> "Audiolibro";
        };
    }

    /** Returns the Spanish display name for a quick sort option. */
    public static String formatSortOption(ArtworkSortOption option) {
        if (option == null) {
            return "Por defecto";
        }
        return switch (option) {
            case DEFAULT -> "Por defecto";
            case DATE_DESC -> "Fecha ↓";
            case DATE_ASC -> "Fecha ↑";
            case RATING_DESC -> "Mejor nota";
            case TITLE_ASC -> "A–Z";
        };
    }

    /** Returns the Spanish display name for a rating filter. */
    public static String formatRatingFilter(RatingFilter filter) {
        if (filter == null) {
            return "Cualquiera";
        }
        return switch (filter) {
            case ANY -> "Cualquiera";
            case MIN_7 -> "★ 7+";
            case MIN_8 -> "★ 8+";
            case MIN_9 -> "★ 9+";
            case EXACT_10 -> "★ 10";
            case UNRATED -> "Sin valorar";
        };
    }

    /** Returns the Spanish display name for a tab display mode. */
    public static String formatTabDisplayMode(TypeTabDisplayMode mode) {
        if (mode == null) {
            return "Iconos y texto";
        }
        return switch (mode) {
            case ICONS_ONLY -> "Iconos";
            case ICONS_AND_TEXT -> "Iconos y texto";
            case TEXT_ONLY -> "Solo texto";
        };
    }

    /** Returns the Spanish full month name (1–12), or {@code "Todos los meses"} for {@code null}. */
    public static String formatMonthName(Integer month) {
        if (month == null || month < 1 || month > 12) {
            return "Todos los meses";
        }
        return FULL_MONTHS[month - 1];
    }

    /** Returns {@code true} if {@code sectionLabel} matches the current month/year for {@code grouping}. */
    public static boolean isCurrentHistorySection(String sectionLabel, HistoryGrouping grouping) {
        return isCurrentHistorySection(sectionLabel, grouping, LocalDate.now());
    }

    /** Returns {@code true} if {@code sectionLabel} matches {@code today}'s month/year for {@code grouping}. */
    public static boolean isCurrentHistorySection(
            String sectionLabel,
            HistoryGrouping grouping,
            LocalDate today) {
        if (sectionLabel == null || grouping == null || grouping == HistoryGrouping.NONE || today == null) {
            return false;
        }
        String current = switch (grouping) {
            case MONTH -> FULL_MONTHS[today.getMonthValue() - 1] + " " + today.getYear();
            case YEAR -> String.valueOf(today.getYear());
            case NONE -> "";
        };
        return current.equals(sectionLabel);
    }

    /** Hexadecimal color associated with each artwork type in the default palette. */
    public static String typeColorHex(ArtworkType type) {
        if (type == null) {
            return "#f5c518";
        }
        return switch (type) {
            case FILM -> "#7a4fa3";
            case SERIE -> "#2f6fa8";
            case VIDEOGAME -> "#b4552b";
            case BOOK -> "#4b7a35";
        };
    }

    /** CSS badge class corresponding to the given artwork type. */
    public static String typeChipStyleClass(ArtworkType type) {
        if (type == null) {
            return "type-badge-film";
        }
        return switch (type) {
            case FILM -> "type-badge-film";
            case SERIE -> "type-badge-serie";
            case VIDEOGAME -> "type-badge-videogame";
            case BOOK -> "type-badge-book";
        };
    }
}
