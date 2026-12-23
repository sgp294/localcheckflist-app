package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;

/**
 * Provides data access operations for the {@code Review} table.
 *
 * <p>Supports multiple consumption records per artwork with partial text dates
 * ({@code YYYY-MM-DD}, {@code YYYY-MM}, {@code YYYY}, or empty, stored as SQL
 * {@code NULL} when empty). The {@code review_id} column acts as the record's
 * creation order. Each method opens and closes its own connection.</p>
 */
public class ReviewDAO {

    private static final String COLUMNS =
            "review_id, artwork_id, rating, review, state, beginDate, endDate";
    private static final Pattern PARTIAL_DATE_PATTERN =
            Pattern.compile("\\d{4}(-\\d{2}(-\\d{2})?)?");

    /**
     * Retrieves all review records ordered by creation order ({@code review_id}).
     *
     * @return all review records
     * @throws SQLException if a database error occurs
     */
    public List<ReviewRecord> findAll() throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM Review ORDER BY review_id";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<ReviewRecord> records = new ArrayList<>();
            while (rs.next()) {
                records.add(mapRow(rs));
            }
            return records;
        }
    }

    /**
     * Finds a review record by its ID.
     *
     * @param id the review ID
     * @return the review record, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public ReviewRecord findById(int id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM Review WHERE review_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /**
     * Retrieves all review records for an artwork ordered newest to oldest
     * by creation order ({@code review_id DESC}).
     *
     * @param artworkId the artwork ID
     * @return all review records associated with the artwork
     * @throws SQLException if a database error occurs
     */
    public List<ReviewRecord> findAllByArtworkId(int artworkId) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM Review WHERE artwork_id = ? ORDER BY review_id DESC";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, artworkId);
            try (ResultSet rs = ps.executeQuery()) {
                List<ReviewRecord> records = new ArrayList<>();
                while (rs.next()) {
                    records.add(mapRow(rs));
                }
                return records;
            }
        }
    }

    /**
     * Inserts a review record and returns it with its generated ID (also used
     * as {@code creationOrder}). The input record's {@code id} and
     * {@code creationOrder} are ignored.
     *
     * @param record the record to insert
     * @return the inserted record
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the record or its fields are invalid
     */
    public ReviewRecord insert(ReviewRecord record) throws SQLException {
        validate(record);
        String sql = "INSERT INTO Review (artwork_id, rating, review, state, beginDate, endDate) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, record);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Could not retrieve the generated review ID");
                }
                int id = keys.getInt(1);
                return new ReviewRecord(id, record.artworkId(), record.state(),
                        record.beginDate(), record.endDate(), record.rating(),
                        record.review(), id);
            }
        }
    }

    /**
     * Updates an existing review record.
     *
     * @param record the record with updated data
     * @return {@code true} if a record with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the record or its fields are invalid
     */
    public boolean update(ReviewRecord record) throws SQLException {
        validate(record);
        String sql = "UPDATE Review SET artwork_id = ?, rating = ?, review = ?, state = ?, "
                + "beginDate = ?, endDate = ? WHERE review_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, record);
            ps.setInt(7, record.id());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Deletes a review record.
     *
     * @param id the review ID
     * @return {@code true} if a record with that ID was deleted
     * @throws SQLException if a database error occurs
     */
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM Review WHERE review_id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private ReviewRecord mapRow(ResultSet rs) throws SQLException {
        int id = rs.getInt("review_id");
        int ratingValue = rs.getInt("rating");
        Integer rating = rs.wasNull() ? null : ratingValue;
        ReviewState state;
        try {
            state = ReviewState.valueOf(rs.getString("state"));
        } catch (IllegalArgumentException e) {
            throw new SQLException("Unsupported review state in the database", e);
        }
        return new ReviewRecord(
                id,
                rs.getInt("artwork_id"),
                state,
                rs.getString("beginDate"),
                rs.getString("endDate"),
                rating,
                rs.getString("review"),
                id);
    }

    private void bind(PreparedStatement ps, ReviewRecord record) throws SQLException {
        ps.setInt(1, record.artworkId());
        if (record.rating() == null) {
            ps.setNull(2, Types.INTEGER);
        } else {
            ps.setInt(2, record.rating());
        }
        ps.setString(3, nullIfBlank(record.review()));
        ps.setString(4, record.state().name());
        ps.setString(5, nullIfBlank(record.beginDate()));
        ps.setString(6, nullIfBlank(record.endDate()));
    }

    private void validate(ReviewRecord record) {
        if (record == null) {
            throw new IllegalArgumentException("Review cannot be null");
        }
        if (record.artworkId() <= 0) {
            throw new IllegalArgumentException("Review must reference a saved artwork");
        }
        Integer rating = record.rating();
        if (rating != null && (rating < 1 || rating > 10)) {
            throw new IllegalArgumentException("Review rating must be between 1 and 10");
        }
        validatePartialDate(record.beginDate());
        validatePartialDate(record.endDate());
    }

    private void validatePartialDate(String value) {
        if (value != null && !value.isEmpty() && !PARTIAL_DATE_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid partial date: " + value);
        }
    }

    private String nullIfBlank(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }
}
