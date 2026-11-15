package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import com.checkflist.model.Artwork;
import com.checkflist.model.Review;
import com.checkflist.model.ReviewState;

/**
 * Provides data access operations for reviews.
 *
 * <p>Methods without a {@link Connection} open and close their own connection.
 * Overloads that accept a connection use the caller-provided connection and do
 * not commit or roll back its transaction.</p>
 */
public class ReviewDAO {

    private final ArtworkDAO artworkDAO = new ArtworkDAO();

    /**
     * Retrieves all reviews, including their associated artworks.
     *
     * @return all reviews
     * @throws SQLException if a database error occurs
     */
    public List<Review> findAll() throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findAll(conn);
        }
    }

    /**
     * Retrieves all reviews using the provided connection.
     *
     * @param conn the connection to use
     * @return all reviews
     * @throws SQLException if a database error occurs
     */
    public List<Review> findAll(Connection conn) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        String sql = "SELECT review_id FROM Review ORDER BY review_id";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ids.add(rs.getInt("review_id"));
            }
        }

        List<Review> reviews = new ArrayList<>(ids.size());
        for (int id : ids) {
            reviews.add(findById(conn, id));
        }
        return reviews;
    }

    /**
     * Finds a review by its ID.
     *
     * @param id the review ID
     * @return the review, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Review findById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findById(conn, id);
        }
    }

    /**
     * Finds a review by its ID using the provided connection.
     *
     * @param conn the connection to use
     * @param id the review ID
     * @return the review, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public Review findById(Connection conn, int id) throws SQLException {
        String sql = "SELECT review_id, artwork_id, rating, review, state, beginDate, endDate "
                + "FROM Review WHERE review_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapReview(conn, rs) : null;
            }
        }
    }

    /**
     * Finds the review associated with an artwork.
     *
     * @param artworkId the artwork ID
     * @return the review, or {@code null} if the artwork has no review
     * @throws SQLException if a database error occurs
     */
    public Review findByArtworkId(int artworkId) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findByArtworkId(conn, artworkId);
        }
    }

    /**
     * Finds the review associated with an artwork using the provided connection.
     *
     * @param conn the connection to use
     * @param artworkId the artwork ID
     * @return the review, or {@code null} if the artwork has no review
     * @throws SQLException if a database error occurs
     */
    public Review findByArtworkId(Connection conn, int artworkId) throws SQLException {
        String sql = "SELECT review_id, artwork_id, rating, review, state, beginDate, endDate "
                + "FROM Review WHERE artwork_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, artworkId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapReview(conn, rs) : null;
            }
        }
    }

    /**
     * Inserts a review and returns it with its generated ID.
     *
     * @param review the review to insert
     * @return the inserted review
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the review or its required data is invalid
     */
    public Review insert(Review review) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return insert(conn, review);
        }
    }

    /**
     * Inserts a review using the provided connection and returns it with its
     * generated ID.
     *
     * @param conn the connection to use
     * @param review the review to insert
     * @return the inserted review
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the review or its required data is invalid
     */
    public Review insert(Connection conn, Review review) throws SQLException {
        validateReview(review);
        String sql = "INSERT INTO Review (artwork_id, rating, review, state, beginDate, endDate) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindReview(ps, review);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Could not retrieve the generated review ID");
                }
                return new Review(keys.getInt(1), review.getRating(), review.getReview(),
                        review.getState(), review.getBeginDate(), review.getEndDate(),
                        review.getAssociatedArtwork());
            }
        }
    }

    /**
     * Updates a review.
     *
     * @param review the review with updated data
     * @return {@code true} if a review with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the review or its required data is invalid
     */
    public boolean update(Review review) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return update(conn, review);
        }
    }

    /**
     * Updates a review using the provided connection.
     *
     * @param conn the connection to use
     * @param review the review with updated data
     * @return {@code true} if a review with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the review or its required data is invalid
     */
    public boolean update(Connection conn, Review review) throws SQLException {
        validateReview(review);
        String sql = "UPDATE Review SET artwork_id = ?, rating = ?, review = ?, state = ?, "
                + "beginDate = ?, endDate = ? WHERE review_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindReview(ps, review);
            ps.setInt(7, review.getReviewId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Deletes a review.
     *
     * @param id the review ID
     * @return {@code true} if a review with that ID was deleted
     * @throws SQLException if a database error occurs
     */
    public boolean delete(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return delete(conn, id);
        }
    }

    /**
     * Deletes a review using the provided connection.
     *
     * @param conn the connection to use
     * @param id the review ID
     * @return {@code true} if a review with that ID was deleted
     * @throws SQLException if a database error occurs
     */
    public boolean delete(Connection conn, int id) throws SQLException {
        String sql = "DELETE FROM Review WHERE review_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /** Maps a result row to a review and loads its associated artwork. */
    private Review mapReview(Connection conn, ResultSet rs) throws SQLException {
        int ratingValue = rs.getInt("rating");
        Integer rating = rs.wasNull() ? null : ratingValue;
        ReviewState state;
        try {
            state = ReviewState.valueOf(rs.getString("state"));
        } catch (IllegalArgumentException e) {
            throw new SQLException("Unsupported review state in the database", e);
        }

        Artwork artwork = artworkDAO.findById(conn, rs.getInt("artwork_id"));
        if (artwork == null) {
            throw new SQLException("Review references an artwork that does not exist");
        }
        return new Review(rs.getInt("review_id"), rating, rs.getString("review"), state,
                parseDate(rs.getString("beginDate")), parseDate(rs.getString("endDate")), artwork);
    }

    /** Binds a review's fields to an insert or update statement. */
    private void bindReview(PreparedStatement ps, Review review) throws SQLException {
        ps.setInt(1, review.getAssociatedArtwork().getArtworkId());
        if (review.getRating() == null) {
            ps.setNull(2, Types.INTEGER);
        } else {
            ps.setInt(2, review.getRating());
        }
        ps.setString(3, review.getReview());
        ps.setString(4, review.getState().name());
        setDate(ps, 5, review.getBeginDate());
        setDate(ps, 6, review.getEndDate());
    }

    /** Validates the fields required to persist a review. */
    private void validateReview(Review review) {
        if (review == null) {
            throw new IllegalArgumentException("Review cannot be null");
        }
        if (review.getState() == null) {
            throw new IllegalArgumentException("Review state cannot be null");
        }
        if (review.getAssociatedArtwork() == null
                || review.getAssociatedArtwork().getArtworkId() == null) {
            throw new IllegalArgumentException("Review must reference a saved artwork");
        }
        Integer rating = review.getRating();
        if (rating != null && (rating < 1 || rating > 10)) {
            throw new IllegalArgumentException("Review rating must be between 1 and 10");
        }
    }

    /** Stores a date as an ISO-8601 string, or SQL {@code NULL}. */
    private void setDate(PreparedStatement ps, int index, Date date) throws SQLException {
        if (date == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, Instant.ofEpochMilli(date.getTime()).toString());
        }
    }

    /** Parses an ISO-8601 timestamp or date from the database. */
    private Date parseDate(String value) throws SQLException {
        if (value == null) {
            return null;
        }
        try {
            return Date.from(Instant.parse(value));
        } catch (DateTimeParseException instantError) {
            try {
                return Date.from(LocalDate.parse(value).atStartOfDay(ZoneId.systemDefault()).toInstant());
            } catch (DateTimeParseException dateError) {
                dateError.addSuppressed(instantError);
                throw new SQLException("Invalid review date in the database: " + value, dateError);
            }
        }
    }
}
