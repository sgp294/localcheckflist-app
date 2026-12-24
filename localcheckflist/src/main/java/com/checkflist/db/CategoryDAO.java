package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.checkflist.model.Category;

/**
 * Provides data access operations for the {@code category} table.
 *
 * <p>Methods without a {@link Connection} open and close their own connection.
 * Overloads that accept a connection use the caller-provided connection and can
 * participate in a transaction managed by another DAO.</p>
 */
public class CategoryDAO {

    private static final String COLUMNS = "category_id, name";

    // ---------------------------------------------------------------
    // Read operations
    // ---------------------------------------------------------------

    /**
     * Retrieves all categories ordered by name.
     *
     * @return all categories
     * @throws SQLException if a database error occurs
     */
    public List<Category> findAll() throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM category ORDER BY name";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            List<Category> list = new ArrayList<>();
            while (rs.next()) {
                list.add(fromRow(rs));
            }
            return list;
        }
    }

    /**
     * Finds a category by its ID.
     *
     * @param id the category ID
     * @return the category, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Category findById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findById(conn, id);
        }
    }

    /**
     * Finds a category by its ID using the provided connection.
     *
     * @param conn the connection to use
     * @param id the category ID
     * @return the category, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Category findById(Connection conn, int id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM category WHERE category_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? fromRow(rs) : null;
            }
        }
    }

    /**
     * Finds a category by name, ignoring case.
     *
     * @param name the category name
     * @return the category, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Category findByName(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findByName(conn, name);
        }
    }

    /**
     * Finds a category by name using the provided connection, ignoring case.
     *
     * @param conn the connection to use
     * @param name the category name
     * @return the category, or {@code null} if the name is {@code null} or no category matches
     * @throws SQLException if a database error occurs
     */
    public Category findByName(Connection conn, String name) throws SQLException {
        if (name == null) {
            return null;
        }
        String sql = "SELECT " + COLUMNS + " FROM category WHERE name = ? COLLATE NOCASE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? fromRow(rs) : null;
            }
        }
    }

    // ---------------------------------------------------------------
    // Write operations
    // ---------------------------------------------------------------

    /**
     * Inserts a category and returns it with its generated ID.
     *
     * @param name the category name
     * @return the inserted category
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Category insert(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return insert(conn, name);
        }
    }

    /**
     * Inserts a category using the provided connection and returns it with its
     * generated ID.
     *
     * @param conn the connection to use
     * @param name the category name
     * @return the inserted category
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Category insert(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The category name cannot be null or blank");
        }

        String trimmed = name.trim();
        String sql = "INSERT INTO category (name) VALUES (?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, trimmed);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Could not retrieve the generated category ID");
                }
                return new Category(keys.getInt(1), trimmed);
            }
        }
    }

    /**
     * Finds a category by name and creates it if it does not exist.
     * This method can be used by an artwork DAO when saving an artwork.
     *
     * @param name the category name
     * @return the existing or newly created category
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Category findOrCreate(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findOrCreate(conn, name);
        }
    }

    /**
     * Finds a category by name using the provided connection, creating it if it
     * does not exist.
     *
     * @param conn the connection to use
     * @param name the category name
     * @return the existing or newly created category
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Category findOrCreate(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The category name cannot be null or blank");
        }
        String trimmed = name.trim();
        Category existing = findByName(conn, trimmed);
        return existing != null ? existing : insert(conn, trimmed);
    }

    /**
     * Updates a category's name, checking case-insensitively against other
     * categories.
     *
     * @param category the category with the updated name
     * @return {@code true} if a category with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the category or its name is null or blank,
     *         or another category already uses the name (ignoring case)
     */
    public boolean update(Category category) throws SQLException {
        if (category == null) {
            throw new IllegalArgumentException("The category cannot be null");
        }
        if (category.getCategory() == null || category.getCategory().isBlank()) {
            throw new IllegalArgumentException("The category name cannot be null or blank");
        }

        String cleanName = category.getCategory().trim();
        String sql = "UPDATE category SET name = ? WHERE category_id = ?";
        try (Connection conn = Database.getConnection()) {
            if (existsOtherWithName(conn, cleanName, category.getCategoryId())) {
                throw new IllegalArgumentException("A category already exists with name: " + cleanName);
            }
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, cleanName);
                ps.setInt(2, category.getCategoryId());
                return ps.executeUpdate() > 0;
            }
        }
    }

    private boolean existsOtherWithName(Connection conn, String name, int excludedId) throws SQLException {
        String sql = "SELECT 1 FROM category WHERE name = ? COLLATE NOCASE AND category_id <> ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setInt(2, excludedId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Deletes a category. With {@code ON DELETE CASCADE}, its rows in
     * {@code artwork_category} are also deleted; the artworks themselves remain.
     *
     * @param id the category ID
     * @return {@code true} if a category with that ID was deleted
     * @throws SQLException if a database error occurs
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
    // Result-set mapping
    // ---------------------------------------------------------------

    /** Maps the current result-set row to a category. */
    private Category fromRow(ResultSet rs) throws SQLException {
        return new Category(rs.getInt("category_id"), rs.getString("name"));
    }
}