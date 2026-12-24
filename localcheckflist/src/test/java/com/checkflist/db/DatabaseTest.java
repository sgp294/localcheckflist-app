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
                    "artwork_category", "artwork_franchise", "artwork_gamePlatform",
                    "artwork_whereToSee", "book_format")) {
                assertTrue(tables.contains(expected), "Missing table: " + expected);
            }

            Set<String> indexes = new HashSet<>();
            try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'index'")) {
                while (rs.next()) {
                    indexes.add(rs.getString("name"));
                }
            }
            assertTrue(indexes.contains("idx_review_artwork_id"));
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
