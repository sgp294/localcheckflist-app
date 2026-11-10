package com.checklist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.checklist.model.Category;

/**
 * Acceso a la tabla category. Todo el SQL de categorías vive aquí.
 *
 * Cada operación tiene dos versiones:
 *  - sin Connection: abre y cierra su propia conexión (uso normal).
 *  - con Connection: usa la que le pasan, para poder participar en una
 *    transacción de otro DAO (por ejemplo, al guardar una obra con sus categorías).
 */
public class CategoryDAO {

    private static final String COLUMNAS = "category_id, name";

    // ---------------------------------------------------------------
    // Lectura
    // ---------------------------------------------------------------

    public List<Category> findAll() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM category ORDER BY name";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            List<Category> lista = new ArrayList<>();
            while (rs.next()) {
                lista.add(deFila(rs));
            }
            return lista;
        }
    }

    /** Devuelve la categoría o null si no existe. */
    public Category findById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findById(conn, id);
        }
    }

    public Category findById(Connection conn, int id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM category WHERE category_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? deFila(rs) : null;
            }
        }
    }

    /** Busca por nombre sin distinguir mayúsculas. Devuelve null si no existe. */
    public Category findByName(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findByName(conn, name);
        }
    }

    public Category findByName(Connection conn, String name) throws SQLException {
        if (name == null) {
            return null;
        }
        String sql = "SELECT " + COLUMNAS + " FROM category WHERE name = ? COLLATE NOCASE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? deFila(rs) : null;
            }
        }
    }

    // ---------------------------------------------------------------
    // Escritura
    // ---------------------------------------------------------------

    /** Inserta una categoría nueva y la devuelve con su id ya asignado. */
    public Category insert(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return insert(conn, name);
        }
    }

    public Category insert(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre de la categoría no puede estar vacío");
        }

        String limpio = name.trim();
        String sql = "INSERT INTO category (name) VALUES (?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, limpio);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No se obtuvo el id de la categoría insertada");
                }
                return new Category(keys.getInt(1), limpio);
            }
        }
    }

    /**
     * Busca la categoría por nombre y, si no existe, la crea.
     * Es el método que usará ArtworkDao al guardar una obra.
     */
    public Category findOrCreate(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findOrCreate(conn, name);
        }
    }

    public Category findOrCreate(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre de la categoría no puede estar vacío");
        }
        String limpio = name.trim();
        Category existente = findByName(conn, limpio);
        return existente != null ? existente : insert(conn, limpio);
    }

    /** Cambia el nombre de una categoría. Devuelve true si existía. */
    public boolean update(Category category) throws SQLException {
        if (category == null) {
            throw new IllegalArgumentException("La categoría no puede ser null");
        }
        if (category.getCategory() == null || category.getCategory().isBlank()) {
            throw new IllegalArgumentException("El nombre de la categoría no puede estar vacío");
        }

        String sql = "UPDATE category SET name = ? WHERE category_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, category.getCategory().trim());
            ps.setInt(2, category.getCategoryId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Borra una categoría. Gracias a ON DELETE CASCADE también desaparecen
     * sus filas en artwork_category (las obras no se borran).
     */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM category WHERE category_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    // ---------------------------------------------------------------
    // Conversión fila -> objeto
    // ---------------------------------------------------------------

    private Category deFila(ResultSet rs) throws SQLException {
        return new Category(rs.getInt("category_id"), rs.getString("name"));
    }
}