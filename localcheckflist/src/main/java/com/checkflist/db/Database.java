package com.checkflist.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Manages the database file location, provides configured connections, and
 * initializes the database schema. Business queries belong in the DAOs.
 */
public final class Database {

    private static final Path DATA_DIR =
            Path.of(System.getProperty("user.home"), ".localcheckflist");
    private static final Path DB_FILE = DATA_DIR.resolve("checkflist.db");
    private static final String URL = "jdbc:sqlite:" + DB_FILE;
    private static final String SCHEMA_PATH = "/db/schema.sql";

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
        Connection conn = DriverManager.getConnection(URL);
        try (Statement st = conn.createStatement()) {
            // SQLite disables foreign keys by default; cascading deletes depend on this.
            st.execute("PRAGMA foreign_keys = ON");
        }
        return conn;
    }

    /**
     * Creates the data directory and database tables if they do not exist.
     * Call once when the application starts.
     *
     * @throws IllegalStateException if the data directory or database schema cannot be initialized
     */
    public static void init() {
        try {
            Files.createDirectories(DATA_DIR);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create the data directory: " + DATA_DIR, e);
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

    /** Adds new columns idempotently to existing databases. */
    private static void migrateSchema(Connection conn) throws SQLException {
        ensureColumn(conn, "gamePlatform", "image", "TEXT");
        ensureColumn(conn, "whereToSee", "image", "TEXT");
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
            return java.util.Arrays.stream(text.split(";"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toArray(String[]::new);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + SCHEMA_PATH, e);
        }
    }

    /** @return the database file path, useful for display or backups */
    public static Path getDatabaseFile() {
        return DB_FILE;
    }
}