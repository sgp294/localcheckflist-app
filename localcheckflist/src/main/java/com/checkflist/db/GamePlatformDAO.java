package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.checkflist.model.GamePlatform;

/**
 * Provides data access operations for the {@code gamePlatform} table.
 *
 * <p>Methods without a {@link Connection} open and close their own connection.
 * Overloads that accept a connection use the caller-provided connection and can
 * participate in a transaction managed by another DAO.</p>
 */
public class GamePlatformDAO {

    private static final String COLUMNS = "gamePlatform_id, name";

    /**
     * Retrieves all game platforms ordered by name.
     *
     * @return all game platforms
     * @throws SQLException if a database error occurs
     */
    public List<GamePlatform> findAll() throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM gamePlatform ORDER BY name";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            List<GamePlatform> platforms = new ArrayList<>();
            while (rs.next()) {
                platforms.add(mapRow(rs));
            }
            return platforms;
        }
    }

    /**
     * Finds a game platform by its ID.
     *
     * @param id the platform ID
     * @return the platform, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public GamePlatform findById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findById(conn, id);
        }
    }

    /**
     * Finds a game platform by its ID using the provided connection.
     *
     * @param conn the connection to use
     * @param id the platform ID
     * @return the platform, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public GamePlatform findById(Connection conn, int id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM gamePlatform WHERE gamePlatform_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /**
     * Finds a game platform by name, ignoring case.
     *
     * @param name the platform name
     * @return the platform, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public GamePlatform findByName(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findByName(conn, name);
        }
    }

    /**
     * Finds a game platform by name using the provided connection, ignoring case.
     *
     * @param conn the connection to use
     * @param name the platform name
     * @return the platform, or {@code null} if the name is {@code null} or no platform matches
     * @throws SQLException if a database error occurs
     */
    public GamePlatform findByName(Connection conn, String name) throws SQLException {
        if (name == null) {
            return null;
        }
        String sql = "SELECT " + COLUMNS + " FROM gamePlatform WHERE name = ? COLLATE NOCASE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /**
     * Inserts a game platform and returns it with its generated ID.
     *
     * @param name the platform name
     * @return the inserted platform
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public GamePlatform insert(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return insert(conn, name);
        }
    }

    /**
     * Inserts a game platform using the provided connection and returns it with
     * its generated ID.
     *
     * @param conn the connection to use
     * @param name the platform name
     * @return the inserted platform
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public GamePlatform insert(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The platform name cannot be null or blank");
        }

        String cleanName = name.trim();
        String sql = "INSERT INTO gamePlatform (name) VALUES (?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, cleanName);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Could not retrieve the generated game platform ID");
                }
                return new GamePlatform(keys.getInt(1), cleanName);
            }
        }
    }

    /**
     * Finds a game platform by name and creates it if it does not exist.
     *
     * @param name the platform name
     * @return the existing or newly created platform
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public GamePlatform findOrCreate(String name) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findOrCreate(conn, name);
        }
    }

    /**
     * Finds a game platform by name using the provided connection, creating it
     * if it does not exist.
     *
     * @param conn the connection to use
     * @param name the platform name
     * @return the existing or newly created platform
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the name is null or blank
     */
    public GamePlatform findOrCreate(Connection conn, String name) throws SQLException {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("The platform name cannot be null or blank");
        }
        String cleanName = name.trim();
        GamePlatform existing = findByName(conn, cleanName);
        return existing != null ? existing : insert(conn, cleanName);
    }

    /**
     * Updates a game platform's name.
     *
     * @param platform the platform with the updated name
     * @return {@code true} if a platform with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the platform or its name is null or blank
     */
    public boolean update(GamePlatform platform) throws SQLException {
        if (platform == null) {
            throw new IllegalArgumentException("The platform cannot be null");
        }
        if (platform.getGameplatform() == null || platform.getGameplatform().isBlank()) {
            throw new IllegalArgumentException("The platform name cannot be null or blank");
        }

        String sql = "UPDATE gamePlatform SET name = ? WHERE gamePlatform_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, platform.getGameplatform().trim());
            ps.setInt(2, platform.getGamePlatformId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Deletes a game platform. Its artwork relationship rows are removed by
     * {@code ON DELETE CASCADE}; the video games themselves remain.
     *
     * @param id the platform ID
     * @return {@code true} if a platform with that ID was deleted
     * @throws SQLException if a database error occurs
     */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM gamePlatform WHERE gamePlatform_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /** Maps the current result-set row to a game platform. */
    private GamePlatform mapRow(ResultSet rs) throws SQLException {
        return new GamePlatform(rs.getInt("gamePlatform_id"), rs.getString("name"));
    }
}
