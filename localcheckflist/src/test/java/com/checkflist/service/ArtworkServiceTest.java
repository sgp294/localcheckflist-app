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

        assertEquals(List.of(2024, 2022, 2019), artworkService.listYears(null));
        assertEquals(List.of(2024, 2019), artworkService.listYears(ArtworkType.FILM));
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
