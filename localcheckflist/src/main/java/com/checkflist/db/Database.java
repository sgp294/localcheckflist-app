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

    private static final Path CARPETA_DATOS =
            Path.of(System.getProperty("user.home"), ".localcheckflist");
    private static final Path ARCHIVO_DB = CARPETA_DATOS.resolve("checkflist.db");
    private static final String URL = "jdbc:sqlite:" + ARCHIVO_DB;
    private static final String RUTA_ESQUEMA = "/db/schema.sql";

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
            Files.createDirectories(CARPETA_DATOS);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear la carpeta de datos: " + CARPETA_DATOS, e);
        }

        String[] sentencias = leerEsquema();

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                for (String sentencia : sentencias) {
                    st.execute(sentencia);
                }
                migrarEsquema(conn);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo crear el esquema de la base de datos", e);
        }
    }

    /** Reads {@code schema.sql}, removes comments, and splits it into individual statements. */
    /** Añade columnas nuevas de forma idempotente en bases de datos ya existentes. */
    private static void migrarEsquema(Connection conn) throws SQLException {
        asegurarColumna(conn, "gamePlatform", "image", "TEXT");
        asegurarColumna(conn, "whereToSee", "image", "TEXT");
    }

    private static void asegurarColumna(Connection conn, String tabla, String columna, String tipo)
            throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + tabla + ")")) {
            while (rs.next()) {
                if (columna.equalsIgnoreCase(rs.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE " + tabla + " ADD COLUMN " + columna + " " + tipo);
        }
    }

    /** Loads the schema resource and splits it into executable SQL statements. */
    private static String[] leerEsquema() {
        try (InputStream in = Database.class.getResourceAsStream(RUTA_ESQUEMA)) {
            if (in == null) {
                throw new IllegalStateException("No se encuentra el recurso " + RUTA_ESQUEMA);
            }
            String texto = new String(in.readAllBytes(), StandardCharsets.UTF_8);

            // Remove line comments (-- ...) so a semicolon inside one does not break statement splitting.
            texto = texto.replaceAll("--[^\\r\\n]*", "");

            // Split on semicolons and discard empty fragments.
            return java.util.Arrays.stream(texto.split(";"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toArray(String[]::new);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + RUTA_ESQUEMA, e);
        }
    }

    /** @return the database file path, useful for display or backups */
    public static Path getArchivoDb() {
        return ARCHIVO_DB;
    }
}