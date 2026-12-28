package com.checkflist.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Objects;

/**
 * Manages the database file location, provides configured connections, and
 * initializes the database schema. Business queries belong in the DAOs.
 */
public final class Database {

    private static final Path DEFAULT_DATA_DIR =
            Path.of(System.getProperty("user.home"), ".localcheckflist").toAbsolutePath().normalize();
    private static final String SCHEMA_PATH = "/db/schema.sql";

    private static volatile Path dataDir = DEFAULT_DATA_DIR;
    private static volatile Path databaseFile = DEFAULT_DATA_DIR.resolve("checkflist.db");

    // Utility class; instances are not needed.
    private Database() {
    }

    /**
     * Opens a new connection with foreign-key enforcement enabled.
     * The caller is responsible for closing it, preferably with
     * try-with-resources.
     *
     * @return a configured database connection
     * @throws SQLException if a database connection cannot be opened or configured
     */
    public static Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection("jdbc:sqlite:" + databaseFile);
        try (Statement st = conn.createStatement()) {
            // SQLite disables foreign keys by default; cascading deletes depend on this.
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("PRAGMA busy_timeout = 5000");
        }
        return conn;
    }

    /**
     * Creates the database directory and tables if they do not exist.
     * Call once when the application starts.
     *
     * @throws IllegalStateException if the data directory or database schema cannot be initialized
     */
    public static void init() {
        Path parentDir = databaseFile.getParent();
        if (parentDir != null) {
            try {
                Files.createDirectories(parentDir);
            } catch (IOException e) {
                throw new IllegalStateException("Could not create the data directory: " + parentDir, e);
            }
        }

        String[] statements = readSchema();

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                for (String statement : statements) {
                    st.execute(statement);
                }
                migrateSchema(conn);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create the database schema", e);
        }
    }

    /** Adds new columns and migrates legacy v1.1.0 join tables idempotently. */
    private static void migrateSchema(Connection conn) throws SQLException {
        ensureColumn(conn, "gamePlatform", "image", "TEXT");
        ensureColumn(conn, "whereToSee", "image", "TEXT");
        ensureColumn(conn, "Review", "part_label", "TEXT");

        migrateLegacyArtworkOriginTables(conn);
    }

    /**
     * Migrates v1.1.0 artwork-level platform/service/format tables into the
     * v1.2.0 review-level 1:0..1 tables and drops the legacy tables.
     */
    private static void migrateLegacyArtworkOriginTables(Connection conn) throws SQLException {
        if (tableExists(conn, "artwork_whereToSee")) {
            try (Statement st = conn.createStatement()) {
                st.execute("INSERT OR IGNORE INTO review_whereToSee (review_id, whereToSee_id) "
                        + "SELECT r.review_id, MIN(aw.whereToSee_id) "
                        + "FROM Review r "
                        + "JOIN artwork a ON a.artwork_id = r.artwork_id "
                        + "JOIN artwork_whereToSee aw ON aw.artwork_id = r.artwork_id "
                        + "WHERE a.type IN ('FILM', 'SERIE') "
                        + "GROUP BY r.review_id");
                st.execute("DROP TABLE IF EXISTS artwork_whereToSee");
            }
        }
        if (tableExists(conn, "artwork_gamePlatform")) {
            try (Statement st = conn.createStatement()) {
                st.execute("INSERT OR IGNORE INTO review_gamePlatform (review_id, gamePlatform_id) "
                        + "SELECT r.review_id, MIN(ap.gamePlatform_id) "
                        + "FROM Review r "
                        + "JOIN artwork a ON a.artwork_id = r.artwork_id "
                        + "JOIN artwork_gamePlatform ap ON ap.artwork_id = r.artwork_id "
                        + "WHERE a.type = 'VIDEOGAME' "
                        + "GROUP BY r.review_id");
                st.execute("DROP TABLE IF EXISTS artwork_gamePlatform");
            }
        }
        if (tableExists(conn, "book_format")) {
            try (Statement st = conn.createStatement()) {
                st.execute("INSERT OR IGNORE INTO review_book_format (review_id, format) "
                        + "SELECT r.review_id, MIN(bf.format) "
                        + "FROM Review r "
                        + "JOIN artwork a ON a.artwork_id = r.artwork_id "
                        + "JOIN book_format bf ON bf.artwork_id = r.artwork_id "
                        + "WHERE a.type = 'BOOK' "
                        + "GROUP BY r.review_id");
                st.execute("DROP TABLE IF EXISTS book_format");
            }
        }
    }

    private static boolean tableExists(Connection conn, String tableName) throws SQLException {
        String sql = "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void ensureColumn(Connection conn, String table, String column, String type)
            throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }

    /** Reads {@code schema.sql}, removes comments, and splits it into executable SQL statements. */
    private static String[] readSchema() {
        try (InputStream in = Database.class.getResourceAsStream(SCHEMA_PATH)) {
            if (in == null) {
                throw new IllegalStateException("Schema resource not found: " + SCHEMA_PATH);
            }
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);

            // Remove line comments (-- ...) so a semicolon inside one does not break statement splitting.
            text = text.replaceAll("--[^\\r\\n]*", "");

            // Split on semicolons and discard empty fragments.
            return Arrays.stream(text.split(";"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toArray(String[]::new);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + SCHEMA_PATH, e);
        }
    }

    /**
     * Returns the default application data directory ({@code ~/.localcheckflist}).
     *
     * @return the default application data directory path
     */
    public static Path getDefaultDataDir() {
        return DEFAULT_DATA_DIR;
    }

    /**
     * Returns the active application data directory (defaults to
     * {@code ~/.localcheckflist}), reused by local image storage and backups.
     *
     * @return the active application data directory path
     */
    public static Path getDataDir() {
        return dataDir;
    }

    /**
     * Updates the active application data directory and points the SQLite
     * database file to {@code checkflist.db} inside that directory.
     *
     * @param directory the data directory path to use
     */
    public static void setDataDir(Path directory) {
        dataDir = Objects.requireNonNull(directory, "Data directory cannot be null")
                .toAbsolutePath()
                .normalize();
        databaseFile = dataDir.resolve("checkflist.db");
    }

    /**
     * Overrides the SQLite database file path (for example, in automated tests).
     * Must be called before {@link #init()}. The default is
     * {@code ~/.localcheckflist/checkflist.db}.
     *
     * @param file the database file path to use
     */
    public static void setDatabaseFile(Path file) {
        databaseFile = Objects.requireNonNull(file, "Database file cannot be null").toAbsolutePath();
    }

    /** @return the database file path, useful for display or backups */
    public static Path getDatabaseFile() {
        return databaseFile;
    }
}
