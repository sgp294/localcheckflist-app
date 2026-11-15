package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.checkflist.model.WhereToSee;

/**
 * Provides data access operations for the {@code whereToSee} table.
 *
 * <p>Methods without a {@link Connection} open and close their own connection.
 * Overloads that accept a connection use the caller-provided connection and can
 * participate in a transaction managed by another DAO.</p>
 */
public class WhereToSeeDAO {

    private static final String COLUMNS = "whereToSee_id, name";

    /**
     * Retrieves all viewing services ordered by name.
     *
     * @return all viewing services
     * @throws SQLException if a database error occurs
     */
    public List<WhereToSee> findAll() throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM whereToSee ORDER BY name";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            List<WhereToSee> locations = new ArrayList<>();
            while (rs.next()) {
                locations.add(mapRow(rs));
            }
            return locations;
        }
    }

    /**
     * Finds a viewing service by its ID.
     *
     * @param id the viewing service ID
     * @return the viewing service, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public WhereToSee findById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findById(conn, id);
        }
    }

    /**
     * Finds a viewing service by its ID using the provided connection.
     *
     * @param conn the connection to use
     * @param id the viewing service ID
     * @return the viewing service, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public WhereToSee findById(Connection conn, int id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM whereToSee WHERE whereToSee_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /**
     * Finds a viewing service by name, ignoring case.
     *
     * @param name the viewing service name
     * @return the viewing service, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public WhereToSee findByName(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findByName(conn, name);
        }
    }

    /**
     * Finds a viewing service by name using the provided connection, ignoring case.
     *
     * @param conn the connection to use
     * @param name the viewing service name
     * @return the viewing service, or {@code null} if the name is {@code null} or no service matches
     * @throws SQLException if a database error occurs
     */
    public WhereToSee findByName(Connection conn, String name) throws SQLException {
        if (name == null) {
            return null;
        }
        String sql = "SELECT " + COLUMNS + " FROM whereToSee WHERE name = ? COLLATE NOCASE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /**
     * Inserts a viewing service and returns it with its generated ID.
     *
     * @param name the viewing service name
     * @return the inserted viewing service
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public WhereToSee insert(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return insert(conn, name);
        }
    }

    /**
     * Inserts a viewing service using the provided connection and returns it
     * with its generated ID.
     *
     * @param conn the connection to use
     * @param name the viewing service name
     * @return the inserted viewing service
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public WhereToSee insert(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The viewing service name cannot be null or blank");
        }

        String cleanName = name.trim();
        String sql = "INSERT INTO whereToSee (name) VALUES (?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, cleanName);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Could not retrieve the generated viewing service ID");
                }
                return new WhereToSee(keys.getInt(1), cleanName);
            }
        }
    }

    /**
     * Finds a viewing service by name and creates it if it does not exist.
     *
     * @param name the viewing service name
     * @return the existing or newly created viewing service
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public WhereToSee findOrCreate(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findOrCreate(conn, name);
        }
    }

    /**
     * Finds a viewing service by name using the provided connection, creating
     * it if it does not exist.
     *
     * @param conn the connection to use
     * @param name the viewing service name
     * @return the existing or newly created viewing service
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public WhereToSee findOrCreate(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The viewing service name cannot be null or blank");
        }
        String cleanName = name.trim();
        WhereToSee existing = findByName(conn, cleanName);
        return existing != null ? existing : insert(conn, cleanName);
    }

    /**
     * Updates a viewing service's name.
     *
     * @param location the viewing service with the updated name
     * @return {@code true} if a viewing service with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the service or its name is null or blank
     */
    public boolean update(WhereToSee location) throws SQLException {
        if (location == null) {
            throw new IllegalArgumentException("The viewing service cannot be null");
        }
        if (location.getWhereToSee() == null || location.getWhereToSee().isBlank()) {
            throw new IllegalArgumentException("The viewing service name cannot be null or blank");
        }

        String sql = "UPDATE whereToSee SET name = ? WHERE whereToSee_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, location.getWhereToSee().trim());
            ps.setInt(2, location.getWhereToSeeId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Deletes a viewing service. Its artwork relationship rows are removed by
     * {@code ON DELETE CASCADE}; the audiovisual works themselves remain.
     *
     * @param id the viewing service ID
     * @return {@code true} if a viewing service with that ID was deleted
     * @throws SQLException if a database error occurs
     */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM whereToSee WHERE whereToSee_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /** Maps the current result-set row to a viewing service. */
    private WhereToSee mapRow(ResultSet rs) throws SQLException {
        return new WhereToSee(rs.getInt("whereToSee_id"), rs.getString("name"));
    }
}
