package com.checkflist.service;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import com.checkflist.db.ArtworkDAO;
import com.checkflist.db.ReviewDAO;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;

/**
 * SQLite-backed service for managing multiple consumption records per artwork
 * and derived metrics.
 */
public class ReviewService {

    private final ReviewDAO reviewDAO = new ReviewDAO();
    private final ArtworkDAO artworkDAO = new ArtworkDAO();

    /** Creates the service backed by the configured SQLite database. */
    public ReviewService() {
    }

    /**
     * Lists all records for an artwork ordered newest to oldest by creation
     * order.
     */
    public List<ReviewRecord> listByArtwork(int artworkId) {
        return query(
                () -> reviewDAO.findAllByArtworkId(artworkId),
                "Could not load consumption records for artwork " + artworkId + ".");
    }

    /**
     * Creates a new record for the specified artwork.
     */
    public ReviewRecord create(
            int artworkId,
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review) {
        ensureArtworkExists(artworkId);
        if (isCurrentlyPending(artworkId)) {
            throw new IllegalStateException("This artwork already has a pending or in-progress record.");
        }
        ReviewRecord draft = new ReviewRecord(
                0,
                artworkId,
                state,
                beginDate,
                endDate,
                rating,
                review == null ? "" : review,
                0);
        return query(() -> reviewDAO.insert(draft), "Could not create consumption record.");
    }

    /**
     * Updates an existing record while preserving its creation order.
     */
    public ReviewRecord update(
            int recordId,
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review) {
        ReviewRecord existing = query(
                () -> reviewDAO.findById(recordId),
                "Could not load consumption record with id " + recordId + ".");
        if (existing == null) {
            throw new IllegalArgumentException("Record not found with id " + recordId);
        }
        ReviewRecord updated = existing.withDetails(state, beginDate, endDate, rating, review);
        query(() -> reviewDAO.update(updated), "Could not update consumption record.");
        return updated;
    }

    /** Deletes a single record. */
    public void delete(int recordId) {
        query(() -> reviewDAO.delete(recordId), "Could not delete consumption record.");
    }

    /** Returns the most recently created record for the artwork, if any. */
    public Optional<ReviewRecord> getLatestRecord(int artworkId) {
        List<ReviewRecord> records = listByArtwork(artworkId);
        return records.isEmpty() ? Optional.empty() : Optional.of(records.getFirst());
    }

    /**
     * Returns the latest record for the artwork only if its current state is
     * {@code PENDING} or {@code WATCHING}.
     */
    public Optional<ReviewRecord> getActivePendingRecord(int artworkId) {
        return getLatestRecord(artworkId)
                .filter(r -> r.state() == ReviewState.PENDING || r.state() == ReviewState.WATCHING);
    }

    /** Indicates whether the artwork currently has a pending or in-progress record. */
    public boolean isCurrentlyPending(int artworkId) {
        return getActivePendingRecord(artworkId).isPresent();
    }

    /** Counts how many times the artwork has been completed ({@code DONE} records). */
    public int countTimes(int artworkId) {
        return (int) listByArtwork(artworkId).stream()
                .filter(r -> r.state() == ReviewState.DONE)
                .count();
    }

    private void ensureArtworkExists(int artworkId) {
        boolean exists = query(
                () -> artworkDAO.findById(artworkId) != null,
                "Could not verify artwork " + artworkId + ".");
        if (!exists) {
            throw new IllegalArgumentException("Artwork not found with id " + artworkId);
        }
    }

    @FunctionalInterface
    private interface SqlSupplier<T> {
        T get() throws SQLException;
    }

    private <T> T query(SqlSupplier<T> action, String errorMessage) {
        try {
            return action.get();
        } catch (SQLException e) {
            throw new IllegalStateException(errorMessage, e);
        }
    }
}
