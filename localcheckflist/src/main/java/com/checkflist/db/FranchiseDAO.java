package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.checkflist.model.Franchise;

/**
 * Provides data access operations for the {@code franchise} table.
 *
 * <p>Methods without a {@link Connection} open and close their own connection.
 * Overloads that accept a connection use the caller-provided connection and can
 * participate in a transaction managed by another DAO.</p>
 */
public class FranchiseDAO {
    
    private static final String COLUMNS = "franchise_id, name";

    // ---------------------------------------------------------------
    // Read operations
    // ---------------------------------------------------------------

    /**
     * Retrieves all franchises ordered by name.
     *
     * @return all franchises
     * @throws SQLException if a database error occurs
     */
    public List<Franchise> findAll() throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM franchise ORDER BY name";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            List<Franchise> list = new ArrayList<>();
            while (rs.next()) {
                list.add(fromRow(rs));
            }
            return list;
        }
    }

    /**
     * Finds a franchise by its ID.
     *
     * @param id the franchise ID
     * @return the franchise, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Franchise findById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findById(conn, id);
        }
    }

    /**
     * Finds a franchise by its ID using the provided connection.
     *
     * @param conn the connection to use
     * @param id the franchise ID
     * @return the franchise, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Franchise findById(Connection conn, int id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM franchise WHERE franchise_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? fromRow(rs) : null;
            }
        }
    }

    /**
     * Finds a franchise by name, ignoring case.
     *
     * @param name the franchise name
     * @return the franchise, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Franchise findByName(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findByName(conn, name);
        }
    }

    /**
     * Finds a franchise by name using the provided connection, ignoring case.
     *
     * @param conn the connection to use
     * @param name the franchise name
     * @return the franchise, or {@code null} if the name is {@code null} or no franchise matches
     * @throws SQLException if a database error occurs
     */
    public Franchise findByName(Connection conn, String name) throws SQLException {
        if (name == null) {
            return null;
        }
        String sql = "SELECT " + COLUMNS + " FROM franchise WHERE name = ? COLLATE NOCASE";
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
     * Inserts a franchise and returns it with its generated ID.
     *
     * @param name the franchise name
     * @return the inserted franchise
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Franchise insert(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return insert(conn, name);
        }
    }

    /**
     * Inserts a franchise using the provided connection and returns it with its
     * generated ID.
     *
     * @param conn the connection to use
     * @param name the franchise name
     * @return the inserted franchise
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Franchise insert(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The franchise name cannot be null or blank");
        }

        String trimmed = name.trim();
        String sql = "INSERT INTO franchise (name) VALUES (?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, trimmed);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Could not retrieve the generated franchise ID");
                }
                return new Franchise(keys.getInt(1), trimmed);
            }
        }
    }

    /**
     * Finds a franchise by name and creates it if it does not exist.
     * This method can be used by an artwork DAO when saving an artwork.
     *
     * @param name the franchise name
     * @return the existing or newly created franchise
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Franchise findOrCreate(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findOrCreate(conn, name);
        }
    }

    /**
     * Finds a franchise by name using the provided connection, creating it if it
     * does not exist.
     *
     * @param conn the connection to use
     * @param name the franchise name
     * @return the existing or newly created franchise
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public Franchise findOrCreate(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The franchise name cannot be null or blank");
        }
        String trimmed = name.trim();
        Franchise existing = findByName(conn, trimmed);
        return existing != null ? existing : insert(conn, trimmed);
    }

    /**
     * Updates a franchise's name, checking case-insensitively against other
     * franchises.
     *
     * @param franchise the franchise with the updated name
     * @return {@code true} if a franchise with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the franchise or its name is null or blank,
     *         or another franchise already uses the name (ignoring case)
     */
    public boolean update(Franchise franchise) throws SQLException {
        if (franchise == null) {
            throw new IllegalArgumentException("The franchise cannot be null");
        }
        if (franchise.getFranchise() == null || franchise.getFranchise().isBlank()) {
            throw new IllegalArgumentException("The franchise name cannot be null or blank");
        }

        String cleanName = franchise.getFranchise().trim();
        String sql = "UPDATE franchise SET name = ? WHERE franchise_id = ?";
        try (Connection conn = Database.getConnection()) {
            if (existsOtherWithName(conn, cleanName, franchise.getFranchiseId())) {
                throw new IllegalArgumentException("A franchise already exists with name: " + cleanName);
            }
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, cleanName);
                ps.setInt(2, franchise.getFranchiseId());
                return ps.executeUpdate() > 0;
            }
        }
    }

    private boolean existsOtherWithName(Connection conn, String name, int excludedId) throws SQLException {
        String sql = "SELECT 1 FROM franchise WHERE name = ? COLLATE NOCASE AND franchise_id <> ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setInt(2, excludedId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Deletes a franchise. With {@code ON DELETE CASCADE}, its rows in
     * {@code artwork_franchise} are also deleted; the artworks themselves remain.
     *
     * @param id the franchise ID
     * @return {@code true} if a franchise with that ID was deleted
     * @throws SQLException if a database error occurs
     */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM franchise WHERE franchise_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    // ---------------------------------------------------------------
    // Result-set mapping
    // ---------------------------------------------------------------

    /** Maps the current result-set row to a franchise. */
    private Franchise fromRow(ResultSet rs) throws SQLException {
        return new Franchise(rs.getInt("franchise_id"), rs.getString("name"));
    }

}
