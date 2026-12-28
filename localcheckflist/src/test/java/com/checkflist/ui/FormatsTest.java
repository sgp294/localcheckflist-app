package com.checkflist.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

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

/** Unit tests for {@link Formats}. */
class FormatsTest {

    @Test
    void formatPartialDateHandlesFullMonthYearBlankAndUnknown() {
        assertEquals("18 mar 2024", Formats.formatPartialDate("2024-03-18", "Sin fecha"));
        assertEquals("mar 2024", Formats.formatPartialDate("2024-03", "Sin fecha"));
        assertEquals("2024", Formats.formatPartialDate("2024", "Sin fecha"));
        assertEquals("Sin fecha", Formats.formatPartialDate("", "Sin fecha"));
        assertEquals("Sin fecha", Formats.formatPartialDate("   ", "Sin fecha"));
        assertEquals("Sin fecha", Formats.formatPartialDate(null, "Sin fecha"));
        assertEquals("texto-raro", Formats.formatPartialDate("texto-raro", "Sin fecha"));
    }

    @Test
    void formatRecordDateRangeHandlesAllCombinations() {
        assertEquals("Sin fecha", Formats.formatRecordDateRange(null));
        assertEquals("Sin fecha", Formats.formatRecordDateRange(record(ReviewState.PENDING, "", "")));
        assertEquals("Estreno: 15 nov 2026",
                Formats.formatRecordDateRange(record(ReviewState.PENDING, "2026-11-15", "")));
        assertEquals("18 mar 2024", Formats.formatRecordDateRange(record(ReviewState.DONE, "2024-03-18", "2024-03-18")));
        assertEquals("10 mar 2024 – 18 mar 2024",
                Formats.formatRecordDateRange(record(ReviewState.DONE, "2024-03-10", "2024-03-18")));
        assertEquals("mar 2024", Formats.formatRecordDateRange(record(ReviewState.DONE, "", "2024-03")));
        assertEquals("Desde 10 nov 2026", Formats.formatRecordDateRange(record(ReviewState.WATCHING, "2026-11-10", "")));
        assertEquals("2021", Formats.formatRecordDateRange(record(ReviewState.DONE, "2021", "")));
    }

    @Test
    void formatCardDateHandlesPendingAndHistoryModes() {
        assertEquals("", Formats.formatCardDate(Optional.empty(), true));
        assertEquals("", Formats.formatCardDate(Optional.of(record(ReviewState.PENDING, "", "")), true));
        assertEquals("Estreno: 20 dic 2026",
                Formats.formatCardDate(Optional.of(record(ReviewState.PENDING, "2026-12-20", "")), true));
        assertEquals("En curso desde: nov 2026",
                Formats.formatCardDate(Optional.of(record(ReviewState.WATCHING, "2026-11", "")), true));

        assertEquals("Sin registros", Formats.formatCardDate(Optional.empty(), false));
        assertEquals("En curso", Formats.formatCardDate(Optional.of(record(ReviewState.WATCHING, "", "")), false));
        assertEquals("En curso · nov 2026",
                Formats.formatCardDate(Optional.of(record(ReviewState.WATCHING, "2026-11", "")), false));
        assertEquals("ene 2024 – 18 mar 2024",
                Formats.formatCardDate(Optional.of(record(ReviewState.DONE, "2024-01", "2024-03-18")), false));
        assertEquals("18 mar 2024",
                Formats.formatCardDate(Optional.of(record(ReviewState.DONE, "2024-03-18", "2024-03-18")), false));
        assertEquals("Sin fecha",
                Formats.formatCardDate(Optional.of(record(ReviewState.DONE, "", "")), false));
    }

    @Test
    void formatHistorySectionLabelHandlesMonthYearAndNone() {
        ReviewRecord full = record(ReviewState.DONE, "", "2024-03-18");
        ReviewRecord month = record(ReviewState.DONE, "2024-02", "");
        ReviewRecord year = record(ReviewState.DONE, "", "2021");
        ReviewRecord empty = record(ReviewState.DONE, "", "");

        assertEquals("", Formats.formatHistorySectionLabel(full, HistoryGrouping.NONE));
        assertEquals("Marzo 2024", Formats.formatHistorySectionLabel(full, HistoryGrouping.MONTH));
        assertEquals("Febrero 2024", Formats.formatHistorySectionLabel(month, HistoryGrouping.MONTH));
        assertEquals("2021 (sin mes)", Formats.formatHistorySectionLabel(year, HistoryGrouping.MONTH));
        assertEquals("Sin fecha", Formats.formatHistorySectionLabel(empty, HistoryGrouping.MONTH));

        assertEquals("2024", Formats.formatHistorySectionLabel(full, HistoryGrouping.YEAR));
        assertEquals("2024", Formats.formatHistorySectionLabel(month, HistoryGrouping.YEAR));
        assertEquals("2021", Formats.formatHistorySectionLabel(year, HistoryGrouping.YEAR));
        assertEquals("Sin fecha", Formats.formatHistorySectionLabel(null, HistoryGrouping.YEAR));
    }

    @Test
    void formatTimesUsesSingularAndPlural() {
        assertEquals("0 veces", Formats.formatTimes(0));
        assertEquals("1 vez", Formats.formatTimes(1));
        assertEquals("3 veces", Formats.formatTimes(3));
    }

    @Test
    void formatArtworkDetailsHandlesAllFourTypesAndSingularPlural() {
        assertEquals("", Formats.formatArtworkDetails(null));
        assertEquals("125 min",
                Formats.formatArtworkDetails(new Film(1, "F", null, List.of(), List.of(), 125f)));
        assertEquals("40 h",
                Formats.formatArtworkDetails(new Videogame(2, "G", null, List.of(), List.of(), 40f)));
        assertEquals("12,5 h",
                Formats.formatArtworkDetails(new Videogame(2, "G2", null, List.of(), List.of(), 12.5f)));
        assertEquals("50 min · 1 temporada · 1 episodio",
                Formats.formatArtworkDetails(new Serie(3, "S1", null, List.of(), List.of(), 50f, 1, 1)));
        assertEquals("48 min · 2 temporadas · 24 episodios",
                Formats.formatArtworkDetails(new Serie(4, "S2", null, List.of(), List.of(), 48f, 2, 24)));
        assertEquals("1 página · 1 capítulo",
                Formats.formatArtworkDetails(new Book(5, "B1", null, List.of(), List.of(), 1, 1)));
        assertEquals("704 páginas · 48 capítulos",
                Formats.formatArtworkDetails(new Book(6, "B2", null, List.of(), List.of(), 704, 48)));
    }

    @Test
    void formatEnumsAndTypeHelpers() {
        assertEquals("Obra", Formats.formatArtworkType(null));
        assertEquals("Película", Formats.formatArtworkType(ArtworkType.FILM));
        assertEquals("Serie", Formats.formatArtworkType(ArtworkType.SERIE));
        assertEquals("Videojuego", Formats.formatArtworkType(ArtworkType.VIDEOGAME));
        assertEquals("Libro", Formats.formatArtworkType(ArtworkType.BOOK));

        assertEquals("obras", Formats.formatArtworkTypePluralLower(null));
        assertEquals("películas", Formats.formatArtworkTypePluralLower(ArtworkType.FILM));
        assertEquals("series", Formats.formatArtworkTypePluralLower(ArtworkType.SERIE));
        assertEquals("videojuegos", Formats.formatArtworkTypePluralLower(ArtworkType.VIDEOGAME));
        assertEquals("libros", Formats.formatArtworkTypePluralLower(ArtworkType.BOOK));

        assertEquals("", Formats.formatReviewState(null));
        assertEquals("Pendiente", Formats.formatReviewState(ReviewState.PENDING));
        assertEquals("En curso", Formats.formatReviewState(ReviewState.WATCHING));
        assertEquals("Terminado", Formats.formatReviewState(ReviewState.DONE));

        assertEquals("", Formats.formatBookFormat(null));
        assertEquals("Físico", Formats.formatBookFormat(BookFormat.PAPER));
        assertEquals("Digital", Formats.formatBookFormat(BookFormat.DIGITAL));
        assertEquals("Audiolibro", Formats.formatBookFormat(BookFormat.AUDIOBOOK));

        assertEquals("#f5c518", Formats.typeColorHex(null));
        assertEquals("#7a4fa3", Formats.typeColorHex(ArtworkType.FILM));
        assertEquals("#2f6fa8", Formats.typeColorHex(ArtworkType.SERIE));
        assertEquals("#b4552b", Formats.typeColorHex(ArtworkType.VIDEOGAME));
        assertEquals("#4b7a35", Formats.typeColorHex(ArtworkType.BOOK));

        assertEquals("type-badge-film", Formats.typeChipStyleClass(null));
        assertEquals("type-badge-film", Formats.typeChipStyleClass(ArtworkType.FILM));
        assertEquals("type-badge-serie", Formats.typeChipStyleClass(ArtworkType.SERIE));
        assertEquals("type-badge-videogame", Formats.typeChipStyleClass(ArtworkType.VIDEOGAME));
        assertEquals("type-badge-book", Formats.typeChipStyleClass(ArtworkType.BOOK));

        assertEquals("Por defecto", Formats.formatSortOption(null));
        assertEquals("Por defecto", Formats.formatSortOption(ArtworkSortOption.DEFAULT));
        assertEquals("Fecha ↓", Formats.formatSortOption(ArtworkSortOption.DATE_DESC));
        assertEquals("Fecha ↑", Formats.formatSortOption(ArtworkSortOption.DATE_ASC));
        assertEquals("Mejor nota", Formats.formatSortOption(ArtworkSortOption.RATING_DESC));
        assertEquals("A–Z", Formats.formatSortOption(ArtworkSortOption.TITLE_ASC));

        assertEquals("Cualquiera", Formats.formatRatingFilter(null));
        assertEquals("Cualquiera", Formats.formatRatingFilter(RatingFilter.ANY));
        assertEquals("★ 7+", Formats.formatRatingFilter(RatingFilter.MIN_7));
        assertEquals("★ 8+", Formats.formatRatingFilter(RatingFilter.MIN_8));
        assertEquals("★ 9+", Formats.formatRatingFilter(RatingFilter.MIN_9));
        assertEquals("★ 10", Formats.formatRatingFilter(RatingFilter.EXACT_10));
        assertEquals("Sin valorar", Formats.formatRatingFilter(RatingFilter.UNRATED));

        assertEquals("Iconos y texto", Formats.formatTabDisplayMode(null));
        assertEquals("Iconos", Formats.formatTabDisplayMode(TypeTabDisplayMode.ICONS_ONLY));
        assertEquals("Iconos y texto", Formats.formatTabDisplayMode(TypeTabDisplayMode.ICONS_AND_TEXT));
        assertEquals("Solo texto", Formats.formatTabDisplayMode(TypeTabDisplayMode.TEXT_ONLY));

        assertEquals("Todos los meses", Formats.formatMonthName(null));
        assertEquals("Enero", Formats.formatMonthName(1));
        assertEquals("Diciembre", Formats.formatMonthName(12));
    }

    @Test
    void formatsTimesForTypeAndAverageRating() {
        assertEquals("Visto 0 veces", Formats.formatTimesForType(ArtworkType.FILM, 0));
        assertEquals("Visto 1 vez", Formats.formatTimesForType(ArtworkType.FILM, 1));
        assertEquals("Visto 3 veces", Formats.formatTimesForType(ArtworkType.SERIE, 3));
        assertEquals("Jugado 2 veces", Formats.formatTimesForType(ArtworkType.VIDEOGAME, 2));
        assertEquals("Leído 1 vez", Formats.formatTimesForType(ArtworkType.BOOK, 1));
        assertEquals("Completado 4 veces", Formats.formatTimesForType(null, 4));

        assertEquals("8", Formats.formatAverageRating(8.0));
        assertEquals("8", Formats.formatAverageRating(8.02));
        assertEquals("8,5", Formats.formatAverageRating(8.5));
        assertEquals("7,3", Formats.formatAverageRating(22.0 / 3.0));
    }

    @Test
    void formatsByteSizesInSpanish() {
        assertEquals("0 B", Formats.formatByteSize(-10));
        assertEquals("512 B", Formats.formatByteSize(512));
        assertEquals("1,5 KB", Formats.formatByteSize(1536));
        assertEquals("2,0 MB", Formats.formatByteSize(2L * 1024L * 1024L));
        assertEquals("1,50 GB", Formats.formatByteSize(1610612736L));
    }

    @Test
    void isCurrentHistorySectionMatchesCurrentMonthAndYear() {
        LocalDate today = LocalDate.of(2026, 12, 28);
        assertEquals(true, Formats.isCurrentHistorySection("Diciembre 2026", HistoryGrouping.MONTH, today));
        assertEquals(false, Formats.isCurrentHistorySection("Noviembre 2026", HistoryGrouping.MONTH, today));
        assertEquals(true, Formats.isCurrentHistorySection("2026", HistoryGrouping.YEAR, today));
        assertEquals(false, Formats.isCurrentHistorySection("2025", HistoryGrouping.YEAR, today));
        assertEquals(false, Formats.isCurrentHistorySection("2026", HistoryGrouping.NONE, today));
        assertEquals(false, Formats.isCurrentHistorySection("Sin fecha", HistoryGrouping.MONTH, today));
    }

    private static ReviewRecord record(ReviewState state, String beginDate, String endDate) {
        return new ReviewRecord(1, 1, state, beginDate, endDate, null, "", null, null, null, null, 1);
    }
}
