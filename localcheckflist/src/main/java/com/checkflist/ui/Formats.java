package com.checkflist.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Film;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.service.ReviewRecord;

/**
 * Utilidades de formateo en español para fechas parciales, recuentos, tipos,
 * estados y formatos de libro.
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
     * Formatea una fecha parcial ({@code YYYY-MM-DD}, {@code YYYY-MM},
     * {@code YYYY} o vacía) al estilo español compacto.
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
     * Formatea la fecha/estado que se muestra en una tarjeta según el modo
     * activo ({@code Pendientes} o {@code Historial}).
     */
    public static String formatCardDate(Optional<ReviewRecord> recordOpt, boolean pendingOnly) {
        if (pendingOnly) {
            if (recordOpt.isEmpty()) {
                return "Pendiente";
            }
            ReviewRecord record = recordOpt.get();
            if (record.state() == ReviewState.WATCHING) {
                String start = formatPartialDate(record.beginDate(), "");
                return start.isEmpty() ? "En curso" : "En curso · " + start;
            }
            String date = !record.beginDate().isEmpty() ? record.beginDate() : record.endDate();
            String formatted = formatPartialDate(date, "");
            return formatted.isEmpty() ? "Pendiente" : "Pendiente · " + formatted;
        }

        if (recordOpt.isEmpty()) {
            return "Sin registros";
        }
        ReviewRecord record = recordOpt.get();
        if (record.state() == ReviewState.WATCHING) {
            String start = formatPartialDate(record.beginDate(), "");
            return start.isEmpty() ? "En curso" : "En curso · " + start;
        }
        String preferred = !record.endDate().isEmpty() ? record.endDate() : record.beginDate();
        return formatPartialDate(preferred, "Sin fecha");
    }

    /**
     * Formatea la etiqueta de sección para agrupar registros en el historial
     * según el modo elegido ({@code MONTH}, {@code YEAR} o {@code NONE}).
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

    /** Formatea un número de veces en singular o plural. */
    public static String formatTimes(int count) {
        return count == 1 ? "1 vez" : count + " veces";
    }

    /**
     * Construye una línea con los datos propios del tipo de obra separados por
     * « · », omitiendo los campos nulos o vacíos.
     */
    public static String formatArtworkDetails(Artwork artwork) {
        if (artwork == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        switch (artwork) {
            case Film film -> {
                addMinutes(parts, film.getDuration());
            }
            case Videogame game -> {
                addMinutes(parts, game.getDuration());
            }
            case Serie serie -> {
                addMinutes(parts, serie.getDuration());
                if (serie.getNumSeason() != null && serie.getNumSeason() > 0) {
                    int n = serie.getNumSeason();
                    parts.add(n == 1 ? "1 temporada" : n + " temporadas");
                }
                if (serie.getNumEpisodes() != null && serie.getNumEpisodes() > 0) {
                    int n = serie.getNumEpisodes();
                    parts.add(n == 1 ? "1 episodio" : n + " episodios");
                }
            }
            case Book book -> {
                if (book.getNumPages() != null && book.getNumPages() > 0) {
                    int n = book.getNumPages();
                    parts.add(n == 1 ? "1 página" : n + " páginas");
                }
                if (book.getNumChapters() != null && book.getNumChapters() > 0) {
                    int n = book.getNumChapters();
                    parts.add(n == 1 ? "1 capítulo" : n + " capítulos");
                }
                if (book.getFormats() != null && !book.getFormats().isEmpty()) {
                    String formatsText = book.getFormats().stream()
                            .map(Formats::formatBookFormat)
                            .filter(s -> !s.isEmpty())
                            .collect(Collectors.joining(", "));
                    if (!formatsText.isEmpty()) {
                        parts.add(formatsText);
                    }
                }
            }
            default -> {
            }
        }
        return String.join(" · ", parts);
    }

    /**
     * Formatea el rango de fechas de un registro para la lista de la ficha de
     * obra.
     */
    public static String formatRecordDateRange(ReviewRecord record) {
        if (record == null) {
            return "Sin fechas (no lo recuerdo)";
        }
        String begin = formatPartialDate(record.beginDate(), "");
        String end = formatPartialDate(record.endDate(), "");

        if (begin.isEmpty() && end.isEmpty()) {
            return "Sin fechas (no lo recuerdo)";
        }
        if (!begin.isEmpty() && !end.isEmpty()) {
            return begin.equals(end) ? begin : begin + " – " + end;
        }
        if (!end.isEmpty()) {
            return end;
        }
        return record.state() == ReviewState.WATCHING ? "Desde " + begin : begin;
    }

    private static void addMinutes(List<String> parts, Float duration) {
        if (duration != null && duration > 0) {
            parts.add(Math.round(duration) + " min");
        }
    }

    /** Devuelve el nombre en español de un tipo de obra. */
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

    /** Devuelve el nombre plural en minúscula de un tipo de obra. */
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

    /** Devuelve el nombre en español de un estado de consumo. */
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

    /** Devuelve el nombre en español de un formato de libro. */
    public static String formatBookFormat(BookFormat format) {
        if (format == null) {
            return "";
        }
        return switch (format) {
            case PAPER -> "Papel";
            case DIGITAL -> "Digital";
            case AUDIOBOOK -> "Audiolibro";
        };
    }

    /** Color hexadecimal asociado a cada tipo de obra según la paleta. */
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

    /** Clase CSS de etiqueta rellena correspondiente al tipo de obra. */
    public static String typeChipStyleClass(ArtworkType type) {
        if (type == null) {
            return "etiqueta-tipo-pelicula";
        }
        return switch (type) {
            case FILM -> "etiqueta-tipo-pelicula";
            case SERIE -> "etiqueta-tipo-serie";
            case VIDEOGAME -> "etiqueta-tipo-videojuego";
            case BOOK -> "etiqueta-tipo-libro";
        };
    }
}
