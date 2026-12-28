package com.checkflist.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.model.Artwork;
import com.checkflist.model.Category;
import com.checkflist.model.Film;
import com.checkflist.model.Franchise;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.Videogame;
import com.checkflist.model.WhereToSee;

/**
 * Integration tests for {@link CategoryDAO}, {@link FranchiseDAO},
 * {@link GamePlatformDAO}, and {@link WhereToSeeDAO}.
 */
class CatalogDAOTest {

    private final ArtworkDAO artworkDAO = new ArtworkDAO();
    private final ReviewDAO reviewDAO = new ReviewDAO();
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

    @Nested
    class CategoryDAOTests {

        private final CategoryDAO dao = new CategoryDAO();

        @Test
        void supportsCrudAndCaseInsensitiveLookup() throws SQLException {
            Category inserted = dao.insert("  Sci-Fi  ");
            assertEquals("Sci-Fi", inserted.getCategory());
            assertEquals(inserted.getCategoryId(), dao.findById(inserted.getCategoryId()).getCategoryId());
            assertEquals(inserted.getCategoryId(), dao.findByName("sci-fi").getCategoryId());
            assertEquals(inserted.getCategoryId(), dao.findOrCreate("SCI-FI").getCategoryId());
            assertEquals(1, dao.findAll().size());

            inserted.setCategory("Science Fiction");
            assertTrue(dao.update(inserted));
            assertEquals("Science Fiction", dao.findById(inserted.getCategoryId()).getCategory());

            Artwork film = artworkDAO.insert(new Film(
                    null, "Arrival", null, List.of(inserted), List.of(), 116f));
            assertTrue(dao.delete(inserted.getCategoryId()));
            assertFalse(dao.delete(inserted.getCategoryId()));
            assertNull(dao.findById(inserted.getCategoryId()));

            Artwork reloaded = artworkDAO.findById(film.getArtworkId());
            assertNotNull(reloaded);
            assertTrue(reloaded.getCategories().isEmpty());
        }

        @Test
        void rejectsBlankNameAndCaseInsensitiveCollisionsOnUpdate() throws SQLException {
            assertThrows(IllegalArgumentException.class, () -> dao.insert("  "));
            assertThrows(IllegalArgumentException.class, () -> dao.findOrCreate(null));

            Category drama = dao.insert("Drama");
            Category action = dao.insert("Action");

            // Case-only self-rename is allowed.
            drama.setCategory("drama");
            assertTrue(dao.update(drama));

            // Collision with another category ignoring case fails.
            action.setCategory("DRAMA");
            assertThrows(IllegalArgumentException.class, () -> dao.update(action));
        }
    }

    @Nested
    class FranchiseDAOTests {

        private final FranchiseDAO dao = new FranchiseDAO();

        @Test
        void supportsCrudAndCaseInsensitiveLookup() throws SQLException {
            Franchise inserted = dao.insert("  Studio Ghibli  ");
            assertEquals("Studio Ghibli", inserted.getFranchise());
            assertEquals(inserted.getFranchiseId(), dao.findById(inserted.getFranchiseId()).getFranchiseId());
            assertEquals(inserted.getFranchiseId(), dao.findByName("studio ghibli").getFranchiseId());
            assertEquals(inserted.getFranchiseId(), dao.findOrCreate("STUDIO GHIBLI").getFranchiseId());
            assertEquals(1, dao.findAll().size());

            inserted.setFranchise("Ghibli");
            assertTrue(dao.update(inserted));
            assertEquals("Ghibli", dao.findById(inserted.getFranchiseId()).getFranchise());

            Artwork film = artworkDAO.insert(new Film(
                    null, "Totoro", null, List.of(), List.of(inserted), 86f));
            assertTrue(dao.delete(inserted.getFranchiseId()));
            assertFalse(dao.delete(inserted.getFranchiseId()));
            assertNull(dao.findById(inserted.getFranchiseId()));

            Artwork reloaded = artworkDAO.findById(film.getArtworkId());
            assertNotNull(reloaded);
            assertTrue(reloaded.getFranchises().isEmpty());
        }

        @Test
        void rejectsBlankNameAndCaseInsensitiveCollisionsOnUpdate() throws SQLException {
            assertThrows(IllegalArgumentException.class, () -> dao.insert(""));
            assertThrows(IllegalArgumentException.class, () -> dao.findOrCreate("   "));

            Franchise dune = dao.insert("Dune");
            Franchise zelda = dao.insert("Zelda");

            // Case-only self-rename is allowed.
            dune.setFranchise("dune");
            assertTrue(dao.update(dune));

            // Collision with another franchise ignoring case fails.
            zelda.setFranchise("DUNE");
            assertThrows(IllegalArgumentException.class, () -> dao.update(zelda));
        }
    }

    @Nested
    class GamePlatformDAOTests {

        private final GamePlatformDAO dao = new GamePlatformDAO();

        @Test
        void findOrCreateReusesCaseInsensitivelyAndFillsMissingImage() throws SQLException {
            GamePlatform created = dao.insert("Steam");
            assertNull(created.getImage());

            GamePlatform filled = dao.findOrCreate("steam", "/covers/platforms/steam.png");
            assertEquals(created.getGamePlatformId(), filled.getGamePlatformId());
            assertEquals("/covers/platforms/steam.png", dao.findById(created.getGamePlatformId()).getImage());

            GamePlatform untouched = dao.findOrCreate("STEAM", "/covers/platforms/other.png");
            assertEquals("/covers/platforms/steam.png", untouched.getImage());
        }

        @Test
        void updateChecksCaseInsensitiveCollisionsAndClearsImage() throws SQLException {
            GamePlatform pc = dao.insert("PC", "/covers/platforms/pc.png");
            GamePlatform ps5 = dao.insert("PlayStation 5");

            // Case-only self-rename is allowed.
            pc.setGameplatform("pc");
            assertTrue(dao.update(pc));
            assertEquals("pc", dao.findById(pc.getGamePlatformId()).getGameplatform());

            // Explicit blank/null image clears the column.
            pc.setImage("   ");
            assertTrue(dao.update(pc));
            assertNull(dao.findById(pc.getGamePlatformId()).getImage());

            // Renaming to another platform's name ignoring case fails.
            ps5.setGameplatform("PC");
            assertThrows(IllegalArgumentException.class, () -> dao.update(ps5));
        }

        @Test
        void deleteCascadesJoinRowsAndKeepsReviewAndVideogame() throws SQLException {
            GamePlatform platform = dao.insert("Switch");
            Artwork game = artworkDAO.insert(new Videogame(
                    null, "Hades", null, List.of(), List.of(), 20f));
            ReviewRecord record = reviewDAO.insert(new ReviewRecord(
                    0, game.getArtworkId(), ReviewState.DONE, "", "2024", 9, "", null,
                    null, platform, null, 0));

            assertTrue(dao.delete(platform.getGamePlatformId()));
            assertNull(dao.findById(platform.getGamePlatformId()));

            ReviewRecord reloaded = reviewDAO.findById(record.id());
            assertNotNull(reloaded);
            assertNull(reloaded.gamePlatform());
        }
    }

    @Nested
    class WhereToSeeDAOTests {

        private final WhereToSeeDAO dao = new WhereToSeeDAO();

        @Test
        void findOrCreateReusesCaseInsensitivelyAndFillsMissingImage() throws SQLException {
            WhereToSee created = dao.insert("Netflix");
            assertNull(created.getImage());

            WhereToSee filled = dao.findOrCreate("netflix", "/covers/platforms/netflix.png");
            assertEquals(created.getWhereToSeeId(), filled.getWhereToSeeId());
            assertEquals("/covers/platforms/netflix.png", dao.findById(created.getWhereToSeeId()).getImage());

            WhereToSee untouched = dao.findOrCreate("NETFLIX", "/covers/platforms/other.png");
            assertEquals("/covers/platforms/netflix.png", untouched.getImage());
        }

        @Test
        void updateChecksCaseInsensitiveCollisionsAndClearsImage() throws SQLException {
            WhereToSee max = dao.insert("Max", "/covers/platforms/max.png");
            WhereToSee filmin = dao.insert("Filmin");

            max.setWhereToSee("max");
            assertTrue(dao.update(max));
            assertEquals("max", dao.findById(max.getWhereToSeeId()).getWhereToSee());

            max.setImage(null);
            assertTrue(dao.update(max));
            assertNull(dao.findById(max.getWhereToSeeId()).getImage());

            filmin.setWhereToSee("MAX");
            assertThrows(IllegalArgumentException.class, () -> dao.update(filmin));
        }

        @Test
        void deleteCascadesJoinRowsAndKeepsReviewAndFilm() throws SQLException {
            WhereToSee service = dao.insert("Disney+");
            Artwork film = artworkDAO.insert(new Film(
                    null, "Soul", null, List.of(), List.of(), 100f));
            ReviewRecord record = reviewDAO.insert(new ReviewRecord(
                    0, film.getArtworkId(), ReviewState.DONE, "", "2024", 8, "", null,
                    service, null, null, 0));

            assertTrue(dao.delete(service.getWhereToSeeId()));
            assertNull(dao.findById(service.getWhereToSeeId()));

            ReviewRecord reloaded = reviewDAO.findById(record.id());
            assertNotNull(reloaded);
            assertNull(reloaded.whereToSee());
        }
    }
}
