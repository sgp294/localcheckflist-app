package com.checkflist.ui;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.checkflist.model.ArtworkType;
import com.checkflist.model.BookFormat;
import com.checkflist.model.ReviewState;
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
            String date = !record.beginDate().isEmpty() ? record.beginDate() : record.endDate();
            return date.isEmpty() ? "Pendiente" : formatPartialDate(date, "Pendiente");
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

    /** Formatea un número de veces en singular o plural. */
    public static String formatTimes(int count) {
        return count == 1 ? "1 vez" : count + " veces";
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
            return "#1d6b66";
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
