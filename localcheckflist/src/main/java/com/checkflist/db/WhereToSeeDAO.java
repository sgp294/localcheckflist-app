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

    private static final String COLUMNS = "whereToSee_id, name, image";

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
        return insert(name, null);
    }

    /**
     * Inserts a viewing service with an optional image path and returns it with its generated ID.
     *
     * @param name the viewing service name
     * @param image the optional image path or URL
     * @return the inserted viewing service
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public WhereToSee insert(String name, String image) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return insert(conn, name, image);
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
        return insert(conn, name, null);
    }

    /**
     * Inserts a viewing service with an optional image path using the provided
     * connection and returns it with its generated ID.
     *
     * @param conn the connection to use
     * @param name the viewing service name
     * @param image the optional image path or URL
     * @return the inserted viewing service
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public WhereToSee insert(Connection conn, String name, String image) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The viewing service name cannot be null or blank");
        }

        String cleanName = name.trim();
        String cleanImage = normalizeImage(image);
        String sql = "INSERT INTO whereToSee (name, image) VALUES (?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, cleanName);
            ps.setString(2, cleanImage);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Could not retrieve the generated viewing service ID");
                }
                return new WhereToSee(keys.getInt(1), cleanName, cleanImage);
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
        return findOrCreate(name, null);
    }

    /**
     * Finds a viewing service by name and creates it with an optional image if it does not exist.
     *
     * @param name the viewing service name
     * @param image the optional image path or URL
     * @return the existing or newly created viewing service
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public WhereToSee findOrCreate(String name, String image) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findOrCreate(conn, name, image);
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
        return findOrCreate(conn, name, null);
    }

    /**
     * Finds a viewing service by name using the provided connection, creating
     * it if it does not exist or filling its image if it was missing.
     *
     * @param conn the connection to use
     * @param name the viewing service name
     * @param image the optional image path or URL
     * @return the existing or newly created viewing service
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public WhereToSee findOrCreate(Connection conn, String name, String image) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The viewing service name cannot be null or blank");
        }
        String cleanName = name.trim();
        String cleanImage = normalizeImage(image);
        WhereToSee existing = findByName(conn, cleanName);
        if (existing != null) {
            if ((existing.getImage() == null || existing.getImage().isBlank()) && cleanImage != null) {
                existing.setImage(cleanImage);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE whereToSee SET image = ? WHERE whereToSee_id = ?")) {
                    ps.setString(1, cleanImage);
                    ps.setInt(2, existing.getWhereToSeeId());
                    ps.executeUpdate();
                }
            }
            return existing;
        }
        return insert(conn, cleanName, cleanImage);
    }

    /**
     * Updates a viewing service's name and image. Renames are checked
     * case-insensitively against other services; a {@code null} or blank image
     * explicitly clears the stored image path.
     *
     * @param location the viewing service with the updated name and image
     * @return {@code true} if a viewing service with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the service or its name is null or blank,
     *         or another viewing service already uses the name (ignoring case)
     */
    public boolean update(WhereToSee location) throws SQLException {
        if (location == null) {
            throw new IllegalArgumentException("The viewing service cannot be null");
        }
        if (location.getWhereToSee() == null || location.getWhereToSee().isBlank()) {
            throw new IllegalArgumentException("The viewing service name cannot be null or blank");
        }

        String cleanName = location.getWhereToSee().trim();
        String sql = "UPDATE whereToSee SET name = ?, image = ? WHERE whereToSee_id = ?";
        try (Connection conn = Database.getConnection()) {
            if (existsOtherWithName(conn, cleanName, location.getWhereToSeeId())) {
                throw new IllegalArgumentException("A viewing service already exists with name: " + cleanName);
            }
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, cleanName);
                ps.setString(2, normalizeImage(location.getImage()));
                ps.setInt(3, location.getWhereToSeeId());
                return ps.executeUpdate() > 0;
            }
        }
    }

    private boolean existsOtherWithName(Connection conn, String name, int excludedId) throws SQLException {
        String sql = "SELECT 1 FROM whereToSee WHERE name = ? COLLATE NOCASE AND whereToSee_id <> ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setInt(2, excludedId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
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
        return new WhereToSee(
                rs.getInt("whereToSee_id"),
                rs.getString("name"),
                rs.getString("image"));
    }

    private String normalizeImage(String image) {
        if (image == null || image.isBlank()) {
            return null;
        }
        return image.trim();
    }
}
