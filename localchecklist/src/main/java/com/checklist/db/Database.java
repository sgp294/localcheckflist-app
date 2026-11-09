package com.checklist.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Se encarga de tres cosas: saber dónde está el archivo .db, entregar
 * conexiones ya configuradas y crear las tablas la primera vez.
 * No contiene consultas de negocio (eso va en los DAO).
 */
public final class Database {

    private static final Path CARPETA_DATOS =
            Path.of(System.getProperty("user.home"), ".localchecklist");
    private static final Path ARCHIVO_DB = CARPETA_DATOS.resolve("checklist.db");
    private static final String URL = "jdbc:sqlite:" + ARCHIVO_DB;
    private static final String RUTA_ESQUEMA = "/db/schema.sql";

    // Clase de utilidad: no se instancia.
    private Database() {
    }

    /**
     * Abre una conexión nueva con las claves foráneas activadas.
     * Quien la pida debe cerrarla con try-with-resources.
     */
    public static Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(URL);
        try (Statement st = conn.createStatement()) {
            // SQLite las trae desactivadas: sin esto no funciona ON DELETE CASCADE.
            st.execute("PRAGMA foreign_keys = ON");
        }
        return conn;
    }

    /**
     * Crea la carpeta de datos y las tablas si no existen.
     * Llamar una sola vez al arrancar la aplicación.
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
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo crear el esquema de la base de datos", e);
        }
    }

    /** Lee schema.sql, quita los comentarios y lo parte en sentencias sueltas. */
    private static String[] leerEsquema() {
        try (InputStream in = Database.class.getResourceAsStream(RUTA_ESQUEMA)) {
            if (in == null) {
                throw new IllegalStateException("No se encuentra el recurso " + RUTA_ESQUEMA);
            }
            String texto = new String(in.readAllBytes(), StandardCharsets.UTF_8);

            // Quitar comentarios de línea (-- ...) para que un ';' dentro de uno no rompa el troceado.
            texto = texto.replaceAll("--[^\\r\\n]*", "");

            // Partir por ';' y descartar los trozos vacíos.
            return java.util.Arrays.stream(texto.split(";"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toArray(String[]::new);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + RUTA_ESQUEMA, e);
        }
    }

    /** Ruta del archivo .db (útil para mostrarla o hacer copias de seguridad). */
    public static Path getArchivoDb() {
        return ARCHIVO_DB;
    }
}