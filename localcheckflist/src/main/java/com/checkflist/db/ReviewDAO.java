package com.checkflist.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import com.checkflist.model.BookFormat;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.WhereToSee;

/**
 * Provides data access operations for the {@code Review} table and its
 * review-level 1:0..1 origin tables ({@code review_whereToSee},
 * {@code review_gamePlatform}, and {@code review_book_format}).
 *
 * <p>Supports multiple consumption records per artwork with partial text dates
 * ({@code YYYY-MM-DD}, {@code YYYY-MM}, {@code YYYY}, or empty, stored as SQL
 * {@code NULL} when empty) and an optional {@code part_label}. The
 * {@code review_id} column acts as the record's creation order. Each method
 * opens and closes its own connection.</p>
 */
public class ReviewDAO {

    private static final String BASE_SELECT =
            "SELECT r.review_id, r.artwork_id, r.rating, r.review, r.state, "
            + "r.beginDate, r.endDate, r.part_label, "
            + "w.whereToSee_id AS w_id, w.name AS w_name, w.image AS w_image, "
            + "gp.gamePlatform_id AS gp_id, gp.name AS gp_name, gp.image AS gp_image, "
            + "rbf.format AS book_format "
            + "FROM Review r "
            + "LEFT JOIN review_whereToSee rw ON rw.review_id = r.review_id "
            + "LEFT JOIN whereToSee w ON w.whereToSee_id = rw.whereToSee_id "
            + "LEFT JOIN review_gamePlatform rgp ON rgp.review_id = r.review_id "
            + "LEFT JOIN gamePlatform gp ON gp.gamePlatform_id = rgp.gamePlatform_id "
            + "LEFT JOIN review_book_format rbf ON rbf.review_id = r.review_id ";

    private static final Pattern PARTIAL_DATE_PATTERN =
            Pattern.compile("\\d{4}(-\\d{2}(-\\d{2})?)?");

    private final WhereToSeeDAO whereToSeeDAO = new WhereToSeeDAO();
    private final GamePlatformDAO gamePlatformDAO = new GamePlatformDAO();

    /**
     * Retrieves all review records ordered by creation order ({@code review_id}).
     *
     * @return all review records
     * @throws SQLException if a database error occurs
     */
    public List<ReviewRecord> findAll() throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findAll(conn);
        }
    }

    /**
     * Retrieves all review records using the provided connection, ordered by
     * creation order ({@code review_id}).
     *
     * @param conn the connection to use
     * @return all review records
     * @throws SQLException if a database error occurs
     */
    public List<ReviewRecord> findAll(Connection conn) throws SQLException {
        String sql = BASE_SELECT + "ORDER BY r.review_id";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<ReviewRecord> records = new ArrayList<>();
            while (rs.next()) {
                records.add(mapRow(rs));
            }
            return records;
        }
    }

    /**
     * Returns the distinct IDs of artworks that currently have an active
     * ({@code PENDING} or {@code WATCHING}) record in a single query.
     *
     * @return set of artwork IDs with an active record
     * @throws SQLException if a database error occurs
     */
    public Set<Integer> findActivePendingArtworkIds() throws SQLException {
        String sql = "SELECT DISTINCT artwork_id FROM Review WHERE state IN ('PENDING', 'WATCHING')";
        Set<Integer> ids = new HashSet<>();
        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ids.add(rs.getInt("artwork_id"));
            }
        }
        return ids;
    }

    /**
     * Finds a review record by its ID.
     *
     * @param id the review ID
     * @return the review record, or {@code null} if it does not exist
     * @throws SQLException if a database error occurs
     */
    public ReviewRecord findById(int id) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return findById(conn, id);
        }
    }

    private ReviewRecord findById(Connection conn, int id) throws SQLException {
        String sql = BASE_SELECT + "WHERE r.review_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /**
     * Retrieves all review records for an artwork ordered by:
     * 1) active records ({@code PENDING}/{@code WATCHING}) first,
     * 2) most recent {@code endDate},
     * 3) most recent {@code beginDate},
     * 4) {@code review_id DESC} as tie-breaker.
     *
     * @param artworkId the artwork ID
     * @return all review records associated with the artwork
     * @throws SQLException if a database error occurs
     */
    public List<ReviewRecord> findAllByArtworkId(int artworkId) throws SQLException {
        String sql = BASE_SELECT
                + "WHERE r.artwork_id = ? "
                + "ORDER BY "
                + "CASE WHEN r.state IN ('PENDING', 'WATCHING') THEN 0 ELSE 1 END ASC, "
                + "CASE WHEN r.endDate IS NOT NULL AND TRIM(r.endDate) <> '' THEN 0 ELSE 1 END ASC, "
                + "r.endDate DESC, "
                + "CASE WHEN r.beginDate IS NOT NULL AND TRIM(r.beginDate) <> '' THEN 0 ELSE 1 END ASC, "
                + "r.beginDate DESC, "
                + "r.review_id DESC";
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
     * Inserts a review record and its optional origin row in a transaction,
     * returning the reloaded record with its generated ID and resolved origin.
     *
     * @param record the record to insert
     * @return the inserted record
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the record or its fields are invalid
     */
    public ReviewRecord insert(ReviewRecord record) throws SQLException {
        validate(record);
        String sql = "INSERT INTO Review (artwork_id, rating, review, state, beginDate, endDate, part_label) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        return inTransaction(conn -> {
            int id;
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                bind(ps, record);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Could not retrieve the generated review ID");
                    }
                    id = keys.getInt(1);
                }
            }
            replaceOrigin(conn, id, record);
            return findById(conn, id);
        });
    }

    /**
     * Updates an existing review record and replaces its optional origin row
     * in a transaction.
     *
     * @param record the record with updated data
     * @return {@code true} if a record with that ID was updated
     * @throws SQLException if a database error occurs
     * @throws IllegalArgumentException if the record or its fields are invalid
     */
    public boolean update(ReviewRecord record) throws SQLException {
        validate(record);
        String sql = "UPDATE Review SET artwork_id = ?, rating = ?, review = ?, state = ?, "
                + "beginDate = ?, endDate = ?, part_label = ? WHERE review_id = ?";
        return inTransaction(conn -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                bind(ps, record);
                ps.setInt(8, record.id());
                if (ps.executeUpdate() == 0) {
                    return false;
                }
            }
            replaceOrigin(conn, record.id(), record);
            return true;
        });
    }

    /**
     * Deletes a review record. Its dependent origin row is removed by
     * {@code ON DELETE CASCADE}.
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

    private void replaceOrigin(Connection conn, int reviewId, ReviewRecord record) throws SQLException {
        deleteOriginRows(conn, "review_whereToSee", reviewId);
        deleteOriginRows(conn, "review_gamePlatform", reviewId);
        deleteOriginRows(conn, "review_book_format", reviewId);

        WhereToSee where = record.whereToSee();
        if (where != null && where.getWhereToSee() != null && !where.getWhereToSee().isBlank()) {
            WhereToSee resolved = whereToSeeDAO.findOrCreate(conn, where.getWhereToSee(), where.getImage());
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO review_whereToSee (review_id, whereToSee_id) VALUES (?, ?)")) {
                ps.setInt(1, reviewId);
                ps.setInt(2, resolved.getWhereToSeeId());
                ps.executeUpdate();
            }
        }

        GamePlatform platform = record.gamePlatform();
        if (platform != null && platform.getGameplatform() != null && !platform.getGameplatform().isBlank()) {
            GamePlatform resolved = gamePlatformDAO.findOrCreate(conn, platform.getGameplatform(), platform.getImage());
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO review_gamePlatform (review_id, gamePlatform_id) VALUES (?, ?)")) {
                ps.setInt(1, reviewId);
                ps.setInt(2, resolved.getGamePlatformId());
                ps.executeUpdate();
            }
        }

        BookFormat format = record.bookFormat();
        if (format != null) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO review_book_format (review_id, format) VALUES (?, ?)")) {
                ps.setInt(1, reviewId);
                ps.setString(2, format.name());
                ps.executeUpdate();
            }
        }
    }

    private void deleteOriginRows(Connection conn, String table, int reviewId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM " + table + " WHERE review_id = ?")) {
            ps.setInt(1, reviewId);
            ps.executeUpdate();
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

        WhereToSee whereToSee = null;
        int whereId = rs.getInt("w_id");
        if (!rs.wasNull()) {
            whereToSee = new WhereToSee(whereId, rs.getString("w_name"), rs.getString("w_image"));
        }

        GamePlatform gamePlatform = null;
        int platformId = rs.getInt("gp_id");
        if (!rs.wasNull()) {
            gamePlatform = new GamePlatform(platformId, rs.getString("gp_name"), rs.getString("gp_image"));
        }

        BookFormat bookFormat = null;
        String rawFormat = rs.getString("book_format");
        if (rawFormat != null && !rawFormat.isBlank()) {
            try {
                bookFormat = BookFormat.valueOf(rawFormat);
            } catch (IllegalArgumentException e) {
                throw new SQLException("Unsupported book format in the database", e);
            }
        }

        return new ReviewRecord(
                id,
                rs.getInt("artwork_id"),
                state,
                rs.getString("beginDate"),
                rs.getString("endDate"),
                rating,
                rs.getString("review"),
                rs.getString("part_label"),
                whereToSee,
                gamePlatform,
                bookFormat,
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
        ps.setString(7, nullIfBlank(record.partLabel()));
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
        return value.trim();
    }

    private <T> T inTransaction(SqlWork<T> work) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = work.execute(conn);
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        }
    }

    @FunctionalInterface
    private interface SqlWork<T> {
        T execute(Connection conn) throws SQLException;
    }
}
