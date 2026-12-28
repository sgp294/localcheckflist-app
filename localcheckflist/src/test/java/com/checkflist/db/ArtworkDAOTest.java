package com.checkflist.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.model.Artwork;
import com.checkflist.model.Book;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Serie;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;

/**
 * Integration tests for {@link ArtworkDAO} covering all four artwork types,
 * relationships, cascading deletes, and image reference checks.
 */
class ArtworkDAOTest {

    private final ArtworkDAO artworkDAO = new ArtworkDAO();
    private final ReviewDAO reviewDAO = new ReviewDAO();
    private final CategoryDAO categoryDAO = new CategoryDAO();
    private final FranchiseDAO franchiseDAO = new FranchiseDAO();
    private final GamePlatformDAO gamePlatformDAO = new GamePlatformDAO();
    private final WhereToSeeDAO whereToSeeDAO = new WhereToSeeDAO();

    private Path previousDb;

    @BeforeEach
    void setUp(@TempDir Path tempDir) {
        previousDb = Database.getDatabaseFile();
        Database.setDatabaseFile(tempDir.resolve("test.db"));
        Database.init();
    }

    @AfterEach
    void tearDown() {
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void crudFilmWithRelationships() throws SQLException {
        Film film = new Film(
                null,
                "Dune: Part Two",
                "/covers/dune2.jpg",
                List.of(new Category(0, "Sci-Fi"), new Category(0, "Adventure")),
                List.of(new Franchise(0, "Dune")),
                166f);

        Artwork inserted = artworkDAO.insert(film);
        assertNotNull(inserted.getArtworkId());

        Film loaded = assertInstanceOf(Film.class, artworkDAO.findById(inserted.getArtworkId()));
        assertEquals("Dune: Part Two", loaded.getTitle());
        assertEquals("/covers/dune2.jpg", loaded.getImage());
        assertEquals(166f, loaded.getDuration());
        assertEquals(2, loaded.getCategories().size());
        assertEquals(1, loaded.getFranchises().size());

        int originalCategoryCount = categoryDAO.findAll().size();
        loaded.setTitle("Dune 2");
        loaded.setDuration(167f);
        loaded.setImage("/covers/dune2-new.jpg");
        loaded.setCategories(List.of(new Category(0, "sci-fi")));
        loaded.setFranchises(List.of());

        assertTrue(artworkDAO.update(loaded));

        Film updated = assertInstanceOf(Film.class, artworkDAO.findById(loaded.getArtworkId()));
        assertEquals("Dune 2", updated.getTitle());
        assertEquals(167f, updated.getDuration());
        assertEquals("/covers/dune2-new.jpg", updated.getImage());
        assertEquals(1, updated.getCategories().size());
        assertEquals("Sci-Fi", updated.getCategories().getFirst().getCategory());
        assertEquals(originalCategoryCount, categoryDAO.findAll().size());
        assertTrue(updated.getFranchises().isEmpty());

        assertTrue(artworkDAO.delete(updated.getArtworkId()));
        assertNull(artworkDAO.findById(updated.getArtworkId()));
    }

    @Test
    void crudSerieWithSeasonsAndEpisodes() throws SQLException {
        Serie serie = new Serie(
                null,
                "Andor",
                null,
                List.of(new Category(0, "Drama")),
                List.of(new Franchise(0, "Star Wars")),
                48f,
                2,
                24);

        Artwork inserted = artworkDAO.insert(serie);
        Serie loaded = assertInstanceOf(Serie.class, artworkDAO.findById(inserted.getArtworkId()));
        assertEquals(2, loaded.getNumSeason());
        assertEquals(24, loaded.getNumEpisodes());
        assertEquals(48f, loaded.getDuration());

        loaded.setNumSeason(3);
        loaded.setNumEpisodes(36);
        assertTrue(artworkDAO.update(loaded));

        Serie updated = assertInstanceOf(Serie.class, artworkDAO.findById(inserted.getArtworkId()));
        assertEquals(3, updated.getNumSeason());
        assertEquals(36, updated.getNumEpisodes());
    }

    @Test
    void crudVideogameWithDurationInHours() throws SQLException {
        Videogame game = new Videogame(
                null,
                "Hollow Knight",
                "/covers/hk.jpg",
                List.of(new Category(0, "Metroidvania")),
                List.of(),
                40.5f);

        Artwork inserted = artworkDAO.insert(game);
        Videogame loaded = assertInstanceOf(Videogame.class, artworkDAO.findById(inserted.getArtworkId()));
        assertEquals(40.5f, loaded.getDuration());

        loaded.setDuration(55f);
        assertTrue(artworkDAO.update(loaded));

        Videogame updated = assertInstanceOf(Videogame.class, artworkDAO.findById(inserted.getArtworkId()));
        assertEquals(55f, updated.getDuration());
    }

    @Test
    void crudBook() throws SQLException {
        Book book = new Book(
                null,
                "Dune",
                null,
                List.of(new Category(0, "Sci-Fi")),
                List.of(new Franchise(0, "Dune")),
                704,
                48);

        Artwork inserted = artworkDAO.insert(book);
        Book loaded = assertInstanceOf(Book.class, artworkDAO.findById(inserted.getArtworkId()));
        assertEquals(704, loaded.getNumPages());
        assertEquals(48, loaded.getNumChapters());

        loaded.setNumPages(712);
        assertTrue(artworkDAO.update(loaded));

        Book updated = assertInstanceOf(Book.class, artworkDAO.findById(inserted.getArtworkId()));
        assertEquals(712, updated.getNumPages());
    }

    @Test
    void findAllReturnsAllTypesOrderedByTitle() throws SQLException {
        artworkDAO.insert(new Videogame(null, "Zelda", null, List.of(), List.of(), null));
        artworkDAO.insert(new Book(null, "Dune", null, List.of(), List.of(), 704, null));
        artworkDAO.insert(new Serie(null, "Andor", null, List.of(), List.of(), null, 2, 24));
        artworkDAO.insert(new Film(null, "Memento", null, List.of(), List.of(), 113f));

        List<Artwork> all = artworkDAO.findAll();
        assertEquals(List.of("Andor", "Dune", "Memento", "Zelda"),
                all.stream().map(Artwork::getTitle).toList());
        assertNull(artworkDAO.findById(9999));
    }

    @Test
    void deleteCascadesReviewsAndJoinRowsButKeepsCatalogEntities() throws SQLException {
        Artwork inserted = artworkDAO.insert(new Film(
                null,
                "Spirited Away",
                null,
                List.of(new Category(0, "Animation")),
                List.of(new Franchise(0, "Ghibli")),
                125f));
        int id = inserted.getArtworkId();

        ReviewRecord r1 = reviewDAO.insert(new ReviewRecord(
                0, id, ReviewState.DONE, "", "2020", 9, "", null,
                new WhereToSee(0, "Netflix"), null, null, 0));
        reviewDAO.insert(new ReviewRecord(
                0, id, ReviewState.DONE, "", "2024-03-18", 10, "Great", null,
                null, null, null, 0));

        assertTrue(artworkDAO.delete(id));
        assertTrue(reviewDAO.findAllByArtworkId(id).isEmpty());
        assertEquals(0, countArtworkJoinRows("artwork_category", id));
        assertEquals(0, countArtworkJoinRows("artwork_franchise", id));
        assertEquals(0, countReviewJoinRows("review_whereToSee", r1.id()));
        assertNotNull(categoryDAO.findByName("Animation"));
        assertNotNull(franchiseDAO.findByName("Ghibli"));
        assertNotNull(whereToSeeDAO.findByName("Netflix"));
    }

    @Test
    void isImageReferencedChecksAllThreeTables() throws SQLException {
        assertFalse(artworkDAO.isImageReferenced(null));
        assertFalse(artworkDAO.isImageReferenced("   "));
        assertFalse(artworkDAO.isImageReferenced("/covers/missing.jpg"));

        Artwork artwork = artworkDAO.insert(new Film(
                null, "Blade Runner", "/covers/br.jpg", List.of(), List.of(), null));
        GamePlatform platform = gamePlatformDAO.insert("Steam", "/covers/platforms/steam.png");
        WhereToSee service = whereToSeeDAO.insert("Filmin", "/covers/platforms/filmin.png");

        assertTrue(artworkDAO.isImageReferenced("/covers/br.jpg"));
        assertTrue(artworkDAO.isImageReferenced("/covers/platforms/steam.png"));
        assertTrue(artworkDAO.isImageReferenced("/covers/platforms/filmin.png"));

        artwork.setImage(null);
        artworkDAO.update(artwork);
        assertFalse(artworkDAO.isImageReferenced("/covers/br.jpg"));

        platform.setImage(null);
        gamePlatformDAO.update(platform);
        assertFalse(artworkDAO.isImageReferenced("/covers/platforms/steam.png"));

        whereToSeeDAO.delete(service.getWhereToSeeId());
        assertFalse(artworkDAO.isImageReferenced("/covers/platforms/filmin.png"));
    }

    @Test
    void findAllLoadsAllTypesWithCategoriesAndFranchisesInBulk() throws SQLException {
        artworkDAO.insert(new Book(
                null,
                "Dune",
                null,
                List.of(new Category(0, "Sci-Fi"), new Category(0, "Classic")),
                List.of(new Franchise(0, "Dune Universe")),
                688,
                48));
        artworkDAO.insert(new Film(
                null,
                "Arrival",
                "/covers/arrival.jpg",
                List.of(),
                List.of(),
                116f));
        artworkDAO.insert(new Serie(
                null,
                "Severance",
                null,
                List.of(new Category(0, "Thriller")),
                List.of(),
                50f,
                2,
                19));
        artworkDAO.insert(new Videogame(
                null,
                "Hollow Knight",
                null,
                List.of(new Category(0, "Metroidvania"), new Category(0, "Indie")),
                List.of(new Franchise(0, "Hallownest"), new Franchise(0, "Aardvark Saga")),
                35.5f));

        List<Artwork> all = artworkDAO.findAll();
        assertEquals(4, all.size());
        assertEquals(List.of("Arrival", "Dune", "Hollow Knight", "Severance"),
                all.stream().map(Artwork::getTitle).toList());

        Film arrival = assertInstanceOf(Film.class, all.get(0));
        assertEquals(116f, arrival.getDuration());
        assertEquals("/covers/arrival.jpg", arrival.getImage());
        assertTrue(arrival.getCategories().isEmpty());
        assertTrue(arrival.getFranchises().isEmpty());
        // Relationship lists must remain mutable when empty.
        arrival.getCategories().add(new Category(0, "Drama"));
        arrival.getFranchises().add(new Franchise(0, "Standalone"));

        Book dune = assertInstanceOf(Book.class, all.get(1));
        assertEquals(688, dune.getNumPages());
        assertEquals(48, dune.getNumChapters());
        assertEquals(List.of("Classic", "Sci-Fi"),
                dune.getCategories().stream().map(Category::getCategory).toList());
        assertEquals(List.of("Dune Universe"),
                dune.getFranchises().stream().map(Franchise::getFranchise).toList());

        Videogame hollowKnight = assertInstanceOf(Videogame.class, all.get(2));
        assertEquals(35.5f, hollowKnight.getDuration());
        assertEquals(List.of("Indie", "Metroidvania"),
                hollowKnight.getCategories().stream().map(Category::getCategory).toList());
        assertEquals(List.of("Aardvark Saga", "Hallownest"),
                hollowKnight.getFranchises().stream().map(Franchise::getFranchise).toList());

        Serie severance = assertInstanceOf(Serie.class, all.get(3));
        assertEquals(2, severance.getNumSeason());
        assertEquals(19, severance.getNumEpisodes());
        assertEquals(List.of("Thriller"),
                severance.getCategories().stream().map(Category::getCategory).toList());
        assertTrue(severance.getFranchises().isEmpty());
    }

    @Test
    void rejectsInvalidArtworkInputs() {
        assertThrows(IllegalArgumentException.class, () -> artworkDAO.insert(null));
        assertThrows(IllegalArgumentException.class, () -> artworkDAO.insert(
                new Film(null, "   ", null, List.of(), List.of(), null)));
        assertThrows(IllegalArgumentException.class, () -> artworkDAO.update(
                new Film(null, "No ID", null, List.of(), List.of(), null)));
    }

    private int countArtworkJoinRows(String table, int artworkId) throws SQLException {
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT COUNT(*) FROM " + table + " WHERE artwork_id = ?")) {
            ps.setInt(1, artworkId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }

    private int countReviewJoinRows(String table, int reviewId) throws SQLException {
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT COUNT(*) FROM " + table + " WHERE review_id = ?")) {
            ps.setInt(1, reviewId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }
}
