package com.checkflist.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.checkflist.model.Category;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.WhereToSee;

/**
 * Integration tests for {@link Database} initialization, schema creation, and
 * idempotent migrations.
 */
class DatabaseTest {

    private Path previousDb;

    @BeforeEach
    void saveDatabaseLocation() {
        previousDb = Database.getDatabaseFile();
    }

    @AfterEach
    void restoreDatabaseLocation() {
        Database.setDatabaseFile(previousDb);
    }

    @Test
    void initCreatesSchemaTablesIndexAndEnablesForeignKeys(@TempDir Path tempDir) throws SQLException {
        Path dbFile = tempDir.resolve("nested/checkflist.db");
        Database.setDatabaseFile(dbFile);
        Database.init();

        assertTrue(Files.isRegularFile(dbFile));
        assertEquals(dbFile.toAbsolutePath(), Database.getDatabaseFile());

        try (Connection conn = Database.getConnection();
             Statement st = conn.createStatement()) {
            try (ResultSet fk = st.executeQuery("PRAGMA foreign_keys")) {
                assertTrue(fk.next());
                assertEquals(1, fk.getInt(1));
            }

            Set<String> tables = new HashSet<>();
            try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table'")) {
                while (rs.next()) {
                    tables.add(rs.getString("name"));
                }
            }
            for (String expected : List.of(
                    "artwork", "category", "franchise", "gamePlatform", "whereToSee", "Review",
                    "artwork_category", "artwork_franchise",
                    "review_gamePlatform", "review_whereToSee", "review_book_format")) {
                assertTrue(tables.contains(expected), "Missing table: " + expected);
            }
            for (String legacy : List.of(
                    "artwork_gamePlatform", "artwork_whereToSee", "book_format")) {
                assertTrue(!tables.contains(legacy), "Legacy table should not exist: " + legacy);
            }
            assertTrue(hasColumn("Review", "part_label"));

            Set<String> indexes = new HashSet<>();
            try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'index'")) {
                while (rs.next()) {
                    indexes.add(rs.getString("name"));
                }
            }
            assertTrue(indexes.contains("idx_review_artwork_id"));
            assertTrue(indexes.contains("idx_review_state"));
            assertTrue(indexes.contains("idx_artwork_type"));
            assertTrue(indexes.contains("idx_artwork_category_cat"));
            assertTrue(indexes.contains("idx_artwork_franchise_fran"));
        }
    }

    @Test
    void initIsIdempotentAndPreservesExistingData(@TempDir Path tempDir) throws SQLException {
        Database.setDatabaseFile(tempDir.resolve("test.db"));
        Database.init();

        CategoryDAO categoryDAO = new CategoryDAO();
        Category inserted = categoryDAO.insert("Sci-Fi");

        Database.init();

        Category reloaded = categoryDAO.findById(inserted.getCategoryId());
        assertNotNull(reloaded);
        assertEquals("Sci-Fi", reloaded.getCategory());
    }

    @Test
    void initMigratesLegacyTablesMissingImageColumn(@TempDir Path tempDir) throws SQLException {
        Path legacyDb = tempDir.resolve("legacy.db");
        Database.setDatabaseFile(legacyDb);

        try (Connection conn = Database.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE gamePlatform ("
                    + "gamePlatform_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "name TEXT NOT NULL UNIQUE)");
            st.execute("CREATE TABLE whereToSee ("
                    + "whereToSee_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "name TEXT NOT NULL UNIQUE)");
            st.execute("INSERT INTO gamePlatform (name) VALUES ('PC')");
            st.execute("INSERT INTO whereToSee (name) VALUES ('Netflix')");
        }

        Database.init();

        assertTrue(hasColumn("gamePlatform", "image"));
        assertTrue(hasColumn("whereToSee", "image"));

        GamePlatform platform = new GamePlatformDAO().findByName("PC");
        assertNotNull(platform);
        assertNull(platform.getImage());

        WhereToSee service = new WhereToSeeDAO().findByName("Netflix");
        assertNotNull(service);
        assertNull(service.getImage());

        // Calling init again must stay idempotent.
        Database.init();
    }

    @Test
    void initMigratesV110SchemaToV120AndDropsLegacyTables(@TempDir Path tempDir) throws SQLException {
        Path legacyDb = tempDir.resolve("v110.db");
        Database.setDatabaseFile(legacyDb);

        try (Connection conn = Database.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE artwork ("
                    + "artwork_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "type TEXT NOT NULL CHECK (type IN ('FILM','SERIE','VIDEOGAME','BOOK')), "
                    + "title TEXT NOT NULL, image TEXT, duration REAL, "
                    + "num_season INTEGER, num_episode INTEGER, pages INTEGER, chapters INTEGER)");
            st.execute("CREATE TABLE gamePlatform ("
                    + "gamePlatform_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "name TEXT NOT NULL UNIQUE, image TEXT)");
            st.execute("CREATE TABLE whereToSee ("
                    + "whereToSee_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "name TEXT NOT NULL UNIQUE, image TEXT)");
            st.execute("CREATE TABLE Review ("
                    + "review_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "artwork_id INTEGER NOT NULL, rating INTEGER, review TEXT, "
                    + "state TEXT NOT NULL, beginDate TEXT, endDate TEXT, "
                    + "FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE)");
            st.execute("CREATE TABLE artwork_whereToSee ("
                    + "artwork_id INTEGER NOT NULL, whereToSee_id INTEGER NOT NULL, "
                    + "PRIMARY KEY (artwork_id, whereToSee_id))");
            st.execute("CREATE TABLE artwork_gamePlatform ("
                    + "artwork_id INTEGER NOT NULL, gamePlatform_id INTEGER NOT NULL, "
                    + "PRIMARY KEY (artwork_id, gamePlatform_id))");
            st.execute("CREATE TABLE book_format ("
                    + "artwork_id INTEGER NOT NULL, format TEXT NOT NULL, "
                    + "PRIMARY KEY (artwork_id, format))");

            st.execute("INSERT INTO artwork (artwork_id, type, title) VALUES (1, 'FILM', 'Dune')");
            st.execute("INSERT INTO artwork (artwork_id, type, title) VALUES (2, 'VIDEOGAME', 'Elden Ring')");
            st.execute("INSERT INTO artwork (artwork_id, type, title) VALUES (3, 'BOOK', 'Fundación')");
            st.execute("INSERT INTO whereToSee (whereToSee_id, name, image) VALUES (10, 'Max', 'covers/platforms/max.png')");
            st.execute("INSERT INTO gamePlatform (gamePlatform_id, name, image) VALUES (20, 'PC', 'covers/platforms/pc.png')");
            st.execute("INSERT INTO artwork_whereToSee (artwork_id, whereToSee_id) VALUES (1, 10)");
            st.execute("INSERT INTO artwork_gamePlatform (artwork_id, gamePlatform_id) VALUES (2, 20)");
            st.execute("INSERT INTO book_format (artwork_id, format) VALUES (3, 'DIGITAL')");
            st.execute("INSERT INTO Review (review_id, artwork_id, state, endDate) VALUES (100, 1, 'DONE', '2024-03-01')");
            st.execute("INSERT INTO Review (review_id, artwork_id, state, endDate) VALUES (101, 2, 'DONE', '2024-04-01')");
            st.execute("INSERT INTO Review (review_id, artwork_id, state, endDate) VALUES (102, 3, 'DONE', '2024-05-01')");
        }

        Database.init();
        // Second init verifies idempotency.
        Database.init();

        assertTrue(hasColumn("Review", "part_label"));
        try (Connection conn = Database.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table'")) {
            Set<String> tables = new HashSet<>();
            while (rs.next()) {
                tables.add(rs.getString("name"));
            }
            assertTrue(!tables.contains("artwork_whereToSee"));
            assertTrue(!tables.contains("artwork_gamePlatform"));
            assertTrue(!tables.contains("book_format"));
            assertTrue(tables.contains("review_whereToSee"));
            assertTrue(tables.contains("review_gamePlatform"));
            assertTrue(tables.contains("review_book_format"));
        }

        ReviewDAO reviewDAO = new ReviewDAO();
        assertEquals("Max", reviewDAO.findById(100).whereToSee().getWhereToSee());
        assertEquals("PC", reviewDAO.findById(101).gamePlatform().getGameplatform());
        assertEquals(com.checkflist.model.BookFormat.DIGITAL, reviewDAO.findById(102).bookFormat());
        assertNull(reviewDAO.findById(100).partLabel());
    }

    private boolean hasColumn(String table, String column) throws SQLException {
        try (Connection conn = Database.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return true;
                }
            }
            return false;
        }
    }
}
