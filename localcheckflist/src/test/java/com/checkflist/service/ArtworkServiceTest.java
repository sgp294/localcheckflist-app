package com.checkflist.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.db.Database;
import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.Book;
import com.checkflist.model.BookFormat;
import com.checkflist.model.Film;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;

/**
 * Integration tests for {@link ArtworkService} backed by a temporary SQLite
 * database.
 */
class ArtworkServiceTest {

    private ArtworkService artworkService;
    private ReviewService reviewService;
    private Path previousDataDir;
    private Path previousDb;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        previousDataDir = Database.getDataDir();
        previousDb = Database.getDatabaseFile();
        Database.setDataDir(tempDir);
        Database.init();
        artworkService = new ArtworkService();
        reviewService = new ReviewService();
    }

    @AfterEach
    void tearDown() {
        Database.setDataDir(previousDataDir);
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void listEntriesFiltersByTypeSearchCategoryFranchiseReviewOriginYearAndMonth() {
        Artwork film = artworkService.save(new Film(
                null, "Dune: Parte dos", null,
                artworkService.resolveCategories("Ciencia ficción, Aventura"),
                artworkService.resolveFranchises("Dune"),
                166f));
        reviewService.create(film.getArtworkId(), ReviewState.DONE, "", "2024-03-18", 9, "", null,
                new WhereToSee(0, "Max"), null, null);
        reviewService.create(film.getArtworkId(), ReviewState.DONE, "", "2025-01", 10, "", null,
                new WhereToSee(0, "Netflix"), null, null);

        Artwork serie = artworkService.save(new Serie(
                null, "Andor", null,
                artworkService.resolveCategories("Ciencia ficción"),
                artworkService.resolveFranchises("Star Wars"),
                48f, 2, 24));
        reviewService.create(serie.getArtworkId(), ReviewState.WATCHING, "2026-10-01", "", null, "", "T1",
                new WhereToSee(0, "Disney+"), null, null);

        Artwork game = artworkService.save(new Videogame(
                null, "Hollow Knight", null,
                artworkService.resolveCategories("Acción"),
                artworkService.resolveFranchises("Hollow Knight"),
                40f));
        reviewService.create(game.getArtworkId(), ReviewState.PENDING, "", "", null, "", "Juego base",
                null, new GamePlatform(0, "Nintendo Switch"), null);

        Artwork book = artworkService.save(new Book(
                null, "Dune", null,
                artworkService.resolveCategories("Ciencia ficción"),
                artworkService.resolveFranchises("Dune"),
                704, 48));
        reviewService.create(book.getArtworkId(), ReviewState.DONE, "", "2021", 9, "", null,
                null, null, BookFormat.PAPER);

        // History returns each DONE record as its own entry.
        assertEquals(3, artworkService.listEntries(
                null, "", "Todas las categorías", "Todas las franquicias",
                "Todas las plataformas", null, null, false, true).size());

        // Filter by type.
        assertEquals(2, artworkService.listEntries(
                ArtworkType.FILM, null, null, null, null, null, null, false, true).size());

        // Case-insensitive search + "Todas ..." ignored.
        assertEquals(3, artworkService.listEntries(
                null, "dune", "Todas las categorías", null, null, null, null, false, true).size());

        // Filter by category and franchise.
        assertEquals(3, artworkService.listEntries(
                null, null, "ciencia ficción", "dune", null, null, null, false, true).size());

        // Origin filter evaluates each individual review record.
        assertEquals(1, artworkService.listEntries(
                null, null, null, null, "max", null, null, false, true).size());
        assertEquals(1, artworkService.listEntries(
                null, null, null, null, "netflix", null, null, false, true).size());
        assertEquals(1, artworkService.listEntries(
                null, null, null, null, "nintendo switch", null, null, true, true).size());
        assertEquals(1, artworkService.listEntries(
                ArtworkType.BOOK, null, null, null, "Físico", null, null, false, true).size());
        assertTrue(artworkService.listEntries(
                ArtworkType.BOOK, null, null, null, "Max", null, null, false, true).isEmpty());

        // listPlatforms reads from records.
        assertEquals(List.of("Disney+", "Max", "Netflix", "Nintendo Switch"), artworkService.listPlatforms(null));
        assertEquals(List.of("Max", "Netflix"), artworkService.listPlatforms(ArtworkType.FILM));
        assertEquals(List.of("Nintendo Switch"), artworkService.listPlatforms(ArtworkType.VIDEOGAME));

        // Filter by year and month.
        assertEquals(1, artworkService.listEntries(
                null, null, null, null, null, 2024, 3, false, true).size());
        assertTrue(artworkService.listEntries(
                null, null, null, null, null, 2021, 3, false, true).isEmpty());

        // Pending mode orders WATCHING before PENDING.
        List<CatalogEntry> pending = artworkService.listEntries(
                null, null, null, null, null, null, null, true, true);
        assertEquals(List.of("Andor", "Hollow Knight"),
                pending.stream().map(e -> e.artwork().getTitle()).toList());
    }

    @Test
    void listEntriesSortsChronologicallyNewestFirstAndOldestFirst() {
        Artwork a = artworkService.save(new Film(null, "Film A", null, List.of(), List.of(), null));
        Artwork b = artworkService.save(new Film(null, "Film B", null, List.of(), List.of(), null));
        Artwork c = artworkService.save(new Film(null, "Film C", null, List.of(), List.of(), null));
        Artwork d = artworkService.save(new Film(null, "Film D", null, List.of(), List.of(), null));

        reviewService.create(a.getArtworkId(), ReviewState.DONE, "", "2024-03-18", null, "", null, null, null, null);
        reviewService.create(b.getArtworkId(), ReviewState.DONE, "", "2024-03", null, "", null, null, null, null);
        reviewService.create(c.getArtworkId(), ReviewState.DONE, "", "2021", null, "", null, null, null, null);
        reviewService.create(d.getArtworkId(), ReviewState.DONE, "", "", null, "", null, null, null, null);

        List<String> newest = artworkService.listEntries(
                null, null, null, null, null, null, null, false, true)
                .stream().map(e -> e.artwork().getTitle()).toList();
        assertEquals(List.of("Film A", "Film B", "Film C", "Film D"), newest);

        List<String> oldest = artworkService.listEntries(
                null, null, null, null, null, null, null, false, false)
                .stream().map(e -> e.artwork().getTitle()).toList();
        assertEquals(List.of("Film C", "Film B", "Film A", "Film D"), oldest);
    }

    @Test
    void listAllUsesSpanishCollationAndListYearsReturnsNewestFirst() {
        Artwork arbol = artworkService.save(new Film(null, "Árbol", null, List.of(), List.of(), null));
        artworkService.save(new Film(null, "Duna", null, List.of(), List.of(), null));
        artworkService.save(new Film(null, "Barco", null, List.of(), List.of(), null));
        Artwork epica = artworkService.save(new Book(null, "Épica", null, List.of(), List.of(), 200, null));

        assertEquals(List.of("Árbol", "Barco", "Duna", "Épica"),
                artworkService.listAll().stream().map(Artwork::getTitle).toList());

        reviewService.create(arbol.getArtworkId(), ReviewState.DONE, "2019", "2024-05-01", null, "", null, null, null, null);
        reviewService.create(epica.getArtworkId(), ReviewState.DONE, "", "2022", null, "", null, null, null, null);

        assertEquals(List.of(2024, 2023, 2022, 2021, 2020, 2019), artworkService.listYears(null));
        assertEquals(List.of(2024, 2023, 2022, 2021, 2020, 2019), artworkService.listYears(ArtworkType.FILM));
    }

    @Test
    void overlapsPeriodCoversIntermediateMonthsAndYearsAndCapsAt30Years() {
        Artwork span = artworkService.save(new Film(null, "Span Film", null, List.of(), List.of(), null));
        reviewService.create(span.getArtworkId(), ReviewState.DONE, "2024-12", "2025-02", 8, "",
                null, null, null, null);

        Artwork yearSpan = artworkService.save(new Book(null, "Year Span Book", null, List.of(), List.of(), 300, null));
        reviewService.create(yearSpan.getArtworkId(), ReviewState.DONE, "2022", "2025", 9, "",
                null, null, null, BookFormat.DIGITAL);

        Artwork typoSpan = artworkService.save(new Film(null, "Typo Span", null, List.of(), List.of(), null));
        reviewService.create(typoSpan.getArtworkId(), ReviewState.DONE, "1980", "2025", null, "",
                null, null, null, null);

        // 2024-12..2025-02 overlaps Jan 2025, Dec 2024, Feb 2025, and month=1 with null year.
        assertTrue(titlesFor(ArtworkType.FILM, null, null, 2025, 1, false).contains("Span Film"));
        assertTrue(titlesFor(ArtworkType.FILM, null, null, null, 1, false).contains("Span Film"));
        assertTrue(titlesFor(ArtworkType.FILM, null, null, 2024, 12, false).contains("Span Film"));
        assertTrue(titlesFor(ArtworkType.FILM, null, null, 2025, 2, false).contains("Span Film"));
        assertFalse(titlesFor(ArtworkType.FILM, null, null, 2024, 11, false).contains("Span Film"));
        assertFalse(titlesFor(ArtworkType.FILM, null, null, 2025, 3, false).contains("Span Film"));

        // Year-only interval 2022..2025 covers 2023 (and months inside 2023), not months in boundary 2022.
        assertTrue(titlesFor(ArtworkType.BOOK, null, null, 2023, null, false).contains("Year Span Book"));
        assertTrue(titlesFor(ArtworkType.BOOK, null, null, 2023, 6, false).contains("Year Span Book"));
        assertFalse(titlesFor(ArtworkType.BOOK, null, null, 2022, 6, false).contains("Year Span Book"));

        // Anomalous >30 year span only exposes its endpoints and does not match intermediate year 2000.
        assertFalse(artworkService.listYears(ArtworkType.FILM).contains(2000));
        assertTrue(artworkService.listYears(ArtworkType.FILM).contains(1980));
        assertTrue(artworkService.listYears(ArtworkType.FILM).contains(2025));
        assertFalse(titlesFor(ArtworkType.FILM, null, null, 2000, null, false).contains("Typo Span"));
        assertTrue(titlesFor(ArtworkType.FILM, null, null, 1980, null, false).contains("Typo Span"));
    }

    @Test
    void filtersByRatingFilterAndBookFormat() {
        Artwork fUnrated = artworkService.save(new Film(null, "Unrated", null, List.of(), List.of(), null));
        Artwork f6 = artworkService.save(new Film(null, "Six", null, List.of(), List.of(), null));
        Artwork f7 = artworkService.save(new Film(null, "Seven", null, List.of(), List.of(), null));
        Artwork f8 = artworkService.save(new Film(null, "Eight", null, List.of(), List.of(), null));
        Artwork f9 = artworkService.save(new Film(null, "Nine", null, List.of(), List.of(), null));
        Artwork f10 = artworkService.save(new Film(null, "Ten", null, List.of(), List.of(), null));

        reviewService.create(fUnrated.getArtworkId(), ReviewState.DONE, "", "2024", null, "", null, null, null, null);
        reviewService.create(f6.getArtworkId(), ReviewState.DONE, "", "2024", 6, "", null, null, null, null);
        reviewService.create(f7.getArtworkId(), ReviewState.DONE, "", "2024", 7, "", null, null, null, null);
        reviewService.create(f8.getArtworkId(), ReviewState.DONE, "", "2024", 8, "", null, null, null, null);
        reviewService.create(f9.getArtworkId(), ReviewState.DONE, "", "2024", 9, "", null, null, null, null);
        reviewService.create(f10.getArtworkId(), ReviewState.DONE, "", "2024", 10, "", null, null, null, null);

        assertEquals(6, titlesFor(ArtworkType.FILM, null, RatingFilter.ANY, null, null, false).size());
        assertEquals(4, titlesFor(ArtworkType.FILM, null, RatingFilter.MIN_7, null, null, false).size());
        assertEquals(3, titlesFor(ArtworkType.FILM, null, RatingFilter.MIN_8, null, null, false).size());
        assertEquals(2, titlesFor(ArtworkType.FILM, null, RatingFilter.MIN_9, null, null, false).size());
        assertEquals(List.of("Ten"), titlesFor(ArtworkType.FILM, null, RatingFilter.EXACT_10, null, null, false));
        assertEquals(List.of("Unrated"), titlesFor(ArtworkType.FILM, null, RatingFilter.UNRATED, null, null, false));

        Artwork bPaper = artworkService.save(new Book(null, "Paper Book", null, List.of(), List.of(), 200, null));
        Artwork bDigital = artworkService.save(new Book(null, "Digital Book", null, List.of(), List.of(), 200, null));
        Artwork bAudio = artworkService.save(new Book(null, "Audio Book", null, List.of(), List.of(), 200, null));

        reviewService.create(bPaper.getArtworkId(), ReviewState.DONE, "", "2024", 8, "", null, null, null, BookFormat.PAPER);
        reviewService.create(bDigital.getArtworkId(), ReviewState.DONE, "", "2024", 9, "", null, null, null, BookFormat.DIGITAL);
        reviewService.create(bAudio.getArtworkId(), ReviewState.DONE, "", "2024", 10, "", null, null, null, BookFormat.AUDIOBOOK);

        assertEquals(List.of("Paper Book"), titlesFor(ArtworkType.BOOK, BookFormat.PAPER, RatingFilter.ANY, null, null, false));
        assertEquals(List.of("Digital Book"), titlesFor(ArtworkType.BOOK, BookFormat.DIGITAL, RatingFilter.ANY, null, null, false));
        assertEquals(List.of("Audio Book"), titlesFor(ArtworkType.BOOK, BookFormat.AUDIOBOOK, RatingFilter.ANY, null, null, false));
    }

    @Test
    void sortsPendingAndHistoryWithArtworkSortOption() {
        Artwork wOld = artworkService.save(new Film(null, "Watching Old", null, List.of(), List.of(), null));
        Artwork wNew = artworkService.save(new Film(null, "Watching New", null, List.of(), List.of(), null));
        Artwork pZ = artworkService.save(new Film(null, "Zelda", null, List.of(), List.of(), null));
        Artwork pB = artworkService.save(new Film(null, "Barco", null, List.of(), List.of(), null));
        Artwork pA = artworkService.save(new Film(null, "Árbol", null, List.of(), List.of(), null));

        reviewService.create(wOld.getArtworkId(), ReviewState.WATCHING, "2024-01", "", null, "", null, null, null, null);
        reviewService.create(wNew.getArtworkId(), ReviewState.WATCHING, "2025-02", "", null, "", null, null, null, null);
        reviewService.create(pZ.getArtworkId(), ReviewState.PENDING, "2026-01", "", null, "", null, null, null, null);
        reviewService.create(pB.getArtworkId(), ReviewState.PENDING, "2024-05", "", null, "", null, null, null, null);
        reviewService.create(pA.getArtworkId(), ReviewState.PENDING, "", "", null, "", null, null, null, null);

        // Pending DEFAULT: WATCHING date DESC, then PENDING alphabetically in Spanish.
        assertEquals(
                List.of("Watching New", "Watching Old", "Árbol", "Barco", "Zelda"),
                artworkService.listEntries(null, null, null, null, null, null, RatingFilter.ANY,
                        null, null, true, true, ArtworkSortOption.DEFAULT)
                        .stream().map(e -> e.artwork().getTitle()).toList());

        assertEquals(
                List.of("Watching Old", "Watching New", "Barco", "Zelda", "Árbol"),
                artworkService.listEntries(null, null, null, null, null, null, RatingFilter.ANY,
                        null, null, true, true, ArtworkSortOption.DATE_ASC)
                        .stream().map(e -> e.artwork().getTitle()).toList());

        assertEquals(
                List.of("Watching New", "Watching Old", "Árbol", "Barco", "Zelda"),
                artworkService.listEntries(null, null, null, null, null, null, RatingFilter.ANY,
                        null, null, true, true, ArtworkSortOption.TITLE_ASC)
                        .stream().map(e -> e.artwork().getTitle()).toList());

        // History RATING_DESC (unrated last) and TITLE_ASC.
        Artwork h1 = artworkService.save(new Film(null, "Beta", null, List.of(), List.of(), null));
        Artwork h2 = artworkService.save(new Film(null, "Alfa", null, List.of(), List.of(), null));
        Artwork h3 = artworkService.save(new Film(null, "Gamma", null, List.of(), List.of(), null));
        reviewService.create(h1.getArtworkId(), ReviewState.DONE, "", "2024-01", 8, "", null, null, null, null);
        reviewService.create(h2.getArtworkId(), ReviewState.DONE, "", "2023-01", 10, "", null, null, null, null);
        reviewService.create(h3.getArtworkId(), ReviewState.DONE, "", "2025-01", null, "", null, null, null, null);

        assertEquals(
                List.of("Alfa", "Beta", "Gamma"),
                artworkService.listEntries(null, null, null, null, null, null, RatingFilter.ANY,
                        null, null, false, true, ArtworkSortOption.RATING_DESC)
                        .stream().map(e -> e.artwork().getTitle()).toList());

        assertEquals(
                List.of("Alfa", "Beta", "Gamma"),
                artworkService.listEntries(null, null, null, null, null, null, RatingFilter.ANY,
                        null, null, false, true, ArtworkSortOption.TITLE_ASC)
                        .stream().map(e -> e.artwork().getTitle()).toList());

        assertEquals(
                List.of("Gamma", "Beta", "Alfa"),
                artworkService.listEntries(null, null, null, null, null, null, RatingFilter.ANY,
                        null, null, false, true, ArtworkSortOption.DATE_DESC)
                        .stream().map(e -> e.artwork().getTitle()).toList());

        assertEquals(
                List.of("Alfa", "Beta", "Gamma"),
                artworkService.listEntries(null, null, null, null, null, null, RatingFilter.ANY,
                        null, null, false, true, ArtworkSortOption.DATE_ASC)
                        .stream().map(e -> e.artwork().getTitle()).toList());
    }

    @Test
    void getAvailableFilterOptionsReturnsOnlyContextualValuesAndPreservesSelected() {
        Artwork doneFilm = artworkService.save(new Film(
                null, "Done Film", null,
                artworkService.resolveCategories("Drama"),
                artworkService.resolveFranchises("Saga A"),
                120f));
        reviewService.create(doneFilm.getArtworkId(), ReviewState.DONE, "", "2023-05", 9, "",
                null, new WhereToSee(0, "Filmin"), null, null);

        Artwork pendingGame = artworkService.save(new Videogame(
                null, "Pending Game", null,
                artworkService.resolveCategories("RPG"),
                artworkService.resolveFranchises("Saga B"),
                50f));
        reviewService.create(pendingGame.getArtworkId(), ReviewState.PENDING, "2026-01", "", null, "",
                "Base", null, new GamePlatform(0, "Steam"), null);

        // History films only contain Drama, Saga A, Filmin, 2023.
        AvailableFilterOptions historyFilms = artworkService.getAvailableFilterOptions(
                ArtworkType.FILM, false,
                "Todas las categorías", "Todas las franquicias", "Todas las plataformas", null, null);
        assertEquals(List.of("Drama"), historyFilms.categories());
        assertEquals(List.of("Saga A"), historyFilms.franchises());
        assertEquals(List.of("Filmin"), historyFilms.whereToSee());
        assertTrue(historyFilms.gamePlatforms().isEmpty());
        assertTrue(historyFilms.bookFormats().isEmpty());
        assertEquals(List.of(2023), historyFilms.years());

        // Preserves currently selected values even when they no longer exist in the context.
        AvailableFilterOptions withSelected = artworkService.getAvailableFilterOptions(
                ArtworkType.FILM, false,
                "Comedia", "Saga Z", "Netflix", BookFormat.AUDIOBOOK, 2020);
        assertTrue(withSelected.categories().contains("Comedia"));
        assertTrue(withSelected.franchises().contains("Saga Z"));
        assertTrue(withSelected.whereToSee().contains("Netflix"));
        assertTrue(withSelected.bookFormats().contains(BookFormat.AUDIOBOOK));
        assertTrue(withSelected.years().contains(2020));

        // Pending videogames only contain RPG, Saga B, Steam, 2026.
        AvailableFilterOptions pendingGames = artworkService.getAvailableFilterOptions(
                ArtworkType.VIDEOGAME, true, null, null, null, null, null);
        assertEquals(List.of("RPG"), pendingGames.categories());
        assertEquals(List.of("Saga B"), pendingGames.franchises());
        assertTrue(pendingGames.whereToSee().isEmpty());
        assertEquals(List.of("Steam"), pendingGames.gamePlatforms());
        assertEquals(List.of(2026), pendingGames.years());

        // Snapshot overloads must match direct DB-backed queries identically.
        ArtworkService.CatalogSnapshot snapshot = artworkService.loadSnapshot();
        assertEquals(
                pendingGames,
                artworkService.getAvailableFilterOptions(
                        snapshot, ArtworkType.VIDEOGAME, true, null, null, null, null, null));
        assertEquals(
                artworkService.listEntries(
                        null, null, null, null, null, null, RatingFilter.MIN_8, 2025, null,
                        false, true, ArtworkSortOption.RATING_DESC),
                artworkService.listEntries(
                        snapshot, null, null, null, null, null, null, RatingFilter.MIN_8, 2025, null,
                        false, true, ArtworkSortOption.RATING_DESC));
    }

    private List<String> titlesFor(
            ArtworkType type,
            BookFormat format,
            RatingFilter rating,
            Integer year,
            Integer month,
            boolean pendingOnly) {
        return artworkService.listEntries(
                type, null, null, null, null, format, rating, year, month,
                pendingOnly, true, ArtworkSortOption.DEFAULT)
                .stream().map(e -> e.artwork().getTitle()).toList();
    }

    @Test
    void returnsCatalogCountsAcrossAllFiveSections() {
        assertEquals(new CatalogCounts(0, 0, 0, 0, 0), artworkService.getCatalogCounts());

        Artwork film = artworkService.save(new Film(
                null, "Heat", null,
                List.of(artworkService.addCategory("Thriller"), artworkService.addCategory("Drama")),
                List.of(artworkService.addFranchise("Crime")),
                170f));
        artworkService.saveWhereToSee("Filmin", null);
        artworkService.saveWhereToSee("Max", null);
        artworkService.saveGamePlatform("PC", null);

        assertEquals(new CatalogCounts(1, 2, 1, 2, 1), artworkService.getCatalogCounts());

        artworkService.delete(film.getArtworkId());
        artworkService.deleteCategory("Drama");
        artworkService.deleteWhereToSee("Max");
        assertEquals(new CatalogCounts(0, 1, 1, 1, 1), artworkService.getCatalogCounts());
    }

    @Test
    void managesCategoriesFranchisesAndPlatforms() {
        // Fresh database starts completely empty without preloaded platforms.
        assertTrue(artworkService.listWhereToSee().isEmpty());
        assertTrue(artworkService.listGamePlatforms().isEmpty());

        Artwork film = artworkService.save(new Film(
                null, "Heat", null,
                List.of(artworkService.addCategory("Thriller")),
                List.of(artworkService.addFranchise("Crime")),
                170f));

        assertEquals(artworkService.addCategory("thriller").getCategoryId(),
                artworkService.addCategory("Thriller").getCategoryId());
        assertEquals(artworkService.addFranchise("crime").getFranchiseId(),
                artworkService.addFranchise("Crime").getFranchiseId());

        // Rename category and franchise with collision and missing-entity checks.
        artworkService.addCategory("Drama");
        assertEquals("Suspense", artworkService.renameCategory("Thriller", "Suspense").getCategory());
        assertThrows(IllegalArgumentException.class, () -> artworkService.renameCategory("Suspense", "drama"));
        assertThrows(IllegalArgumentException.class, () -> artworkService.renameCategory("Missing", "Other"));

        artworkService.addFranchise("Noir");
        assertEquals("Crime Saga", artworkService.renameFranchise("Crime", "Crime Saga").getFranchise());
        assertThrows(IllegalArgumentException.class, () -> artworkService.renameFranchise("Crime Saga", "noir"));
        assertThrows(IllegalArgumentException.class, () -> artworkService.renameFranchise("Missing", "Other"));

        assertTrue(artworkService.deleteCategory("Suspense"));
        assertFalse(artworkService.deleteCategory("Suspense"));
        assertTrue(artworkService.deleteFranchise("Crime Saga"));
        assertFalse(artworkService.deleteFranchise("Crime Saga"));

        Artwork reloaded = artworkService.findById(film.getArtworkId()).orElseThrow();
        assertTrue(reloaded.getCategories().isEmpty());
        assertTrue(reloaded.getFranchises().isEmpty());

        // Save, rename, collision check, and delete for viewing services and game platforms.
        WhereToSee s1 = artworkService.saveWhereToSee("Filmin", null);
        artworkService.saveWhereToSee("Max", null);
        assertEquals("Filmin", s1.getWhereToSee());
        assertEquals("Filmin HD", artworkService.renameWhereToSee("Filmin", "Filmin HD").getWhereToSee());
        assertThrows(IllegalArgumentException.class, () -> artworkService.renameWhereToSee("Filmin HD", "max"));
        assertThrows(IllegalArgumentException.class, () -> artworkService.renameWhereToSee("Missing", "Other"));
        assertTrue(artworkService.deleteWhereToSee("Filmin HD"));
        assertFalse(artworkService.deleteWhereToSee("Filmin HD"));

        GamePlatform g1 = artworkService.saveGamePlatform("PC", null);
        artworkService.saveGamePlatform("Steam", null);
        assertEquals("PC", g1.getGameplatform());
        assertEquals("PC Gamer", artworkService.renameGamePlatform("PC", "PC Gamer").getGameplatform());
        assertThrows(IllegalArgumentException.class, () -> artworkService.renameGamePlatform("PC Gamer", "steam"));
        assertThrows(IllegalArgumentException.class, () -> artworkService.renameGamePlatform("Missing", "Other"));
        assertTrue(artworkService.deleteGamePlatform("PC Gamer"));
        assertFalse(artworkService.deleteGamePlatform("PC Gamer"));
    }

    @Test
    void deletesOrphanManagedImagesOnlyWhenUnreferencedAndNeverTouchesExternalFiles(@TempDir Path tempDir)
            throws IOException {
        Path coversDir = LocalImageStorage.getCoversDir();
        boolean coversDirExisted = Files.exists(coversDir);
        Files.createDirectories(coversDir);

        String token = UUID.randomUUID().toString().substring(0, 8);
        Path managed1 = coversDir.resolve("junit-test-" + token + "-1.jpg");
        Path managed2 = coversDir.resolve("junit-test-" + token + "-2.jpg");
        Path external = tempDir.resolve("external-cover.jpg");

        Files.writeString(managed1, "img1");
        Files.writeString(managed2, "img2");
        Files.writeString(external, "ext");

        try {
            Artwork film1 = artworkService.save(new Film(
                    null, "Film 1", managed1.toString(), List.of(), List.of(), null));
            Artwork film2 = artworkService.save(new Film(
                    null, "Film 2", managed1.toString(), List.of(), List.of(), null));
            Artwork film3 = artworkService.save(new Film(
                    null, "Film 3", external.toString(), List.of(), List.of(), null));

            // Shared image must stay when only one referencing artwork is deleted.
            artworkService.delete(film1.getArtworkId());
            assertTrue(Files.exists(managed1));

            // Removing the last reference via update must delete the managed file.
            film2.setImage(managed2.toString());
            artworkService.save(film2);
            assertFalse(Files.exists(managed1));
            assertTrue(Files.exists(managed2));

            // Deleting the sole referencing artwork must delete managed2.
            artworkService.delete(film2.getArtworkId());
            assertFalse(Files.exists(managed2));

            // Deleting an artwork pointing to an external file must leave the file intact.
            artworkService.delete(film3.getArtworkId());
            assertTrue(Files.exists(external));
        } finally {
            Files.deleteIfExists(managed1);
            Files.deleteIfExists(managed2);
            if (!coversDirExisted) {
                try (var stream = Files.list(coversDir)) {
                    if (stream.findAny().isEmpty()) {
                        Files.deleteIfExists(coversDir);
                    }
                }
            }
        }
    }
}
