package com.checkflist.service;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.checkflist.db.ArtworkDAO;
import com.checkflist.db.ReviewDAO;
import com.checkflist.model.Artwork;
import com.checkflist.model.ArtworkType;
import com.checkflist.model.BookFormat;
import com.checkflist.model.GamePlatform;
import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;
import com.checkflist.model.WhereToSee;

/**
 * SQLite-backed service for managing multiple consumption records per artwork,
 * state/type sanitization rules, and derived metrics.
 */
public class ReviewService {

    private final ReviewDAO reviewDAO = new ReviewDAO();
    private final ArtworkDAO artworkDAO = new ArtworkDAO();

    /** Creates the service backed by the configured SQLite database. */
    public ReviewService() {
    }

    /**
     * Returns the distinct artwork IDs that currently have an active
     * ({@code PENDING} or {@code WATCHING}) record in a single query.
     */
    public Set<Integer> listActivePendingArtworkIds() {
        return query(
                reviewDAO::findActivePendingArtworkIds,
                "Could not load active pending artwork IDs.");
    }

    /**
     * Lists all records for an artwork ordered by:
     * 1) active records ({@code PENDING}/{@code WATCHING}) first,
     * 2) most recent {@code endDate},
     * 3) most recent {@code beginDate},
     * 4) {@code review_id DESC} as tie-breaker.
     */
    public List<ReviewRecord> listByArtwork(int artworkId) {
        return query(
                () -> reviewDAO.findAllByArtworkId(artworkId),
                "Could not load consumption records for artwork " + artworkId + ".");
    }

    /**
     * Creates a new record for the specified artwork, sanitizing fields
     * according to the artwork type and record state.
     */
    public ReviewRecord create(
            int artworkId,
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review,
            String partLabel,
            WhereToSee whereToSee,
            GamePlatform gamePlatform,
            BookFormat bookFormat) {
        Artwork artwork = requireArtwork(artworkId);
        if (isCurrentlyPending(artworkId)) {
            throw new IllegalStateException("This artwork already has a pending or in-progress record.");
        }
        ReviewRecord draft = buildSanitizedRecord(
                0,
                artworkId,
                artwork.getType(),
                state,
                beginDate,
                endDate,
                rating,
                review,
                partLabel,
                whereToSee,
                gamePlatform,
                bookFormat,
                0);
        return query(() -> reviewDAO.insert(draft), "Could not create consumption record.");
    }

    /**
     * Updates an existing record while preserving its creation order,
     * enforcing active-record uniqueness and sanitizing fields by type/state.
     */
    public ReviewRecord update(
            int recordId,
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review,
            String partLabel,
            WhereToSee whereToSee,
            GamePlatform gamePlatform,
            BookFormat bookFormat) {
        ReviewRecord existing = query(
                () -> reviewDAO.findById(recordId),
                "Could not load consumption record with id " + recordId + ".");
        if (existing == null) {
            throw new IllegalArgumentException("Record not found with id " + recordId);
        }

        Artwork artwork = requireArtwork(existing.artworkId());
        boolean movingToActive = state == ReviewState.PENDING || state == ReviewState.WATCHING;
        if (movingToActive) {
            Optional<ReviewRecord> active = getActivePendingRecord(existing.artworkId());
            if (active.isPresent() && active.get().id() != recordId) {
                throw new IllegalStateException(
                        "This artwork already has another pending or in-progress record.");
            }
        }

        ReviewRecord updated = buildSanitizedRecord(
                existing.id(),
                existing.artworkId(),
                artwork.getType(),
                state,
                beginDate,
                endDate,
                rating,
                review,
                partLabel,
                whereToSee,
                gamePlatform,
                bookFormat,
                existing.creationOrder());
        query(() -> reviewDAO.update(updated), "Could not update consumption record.");
        return query(
                () -> reviewDAO.findById(recordId),
                "Could not reload updated consumption record.");
    }

    /** Deletes a single record. */
    public void delete(int recordId) {
        query(() -> reviewDAO.delete(recordId), "Could not delete consumption record.");
    }

    /** Returns the first record in the artwork's ordered history, if any. */
    public Optional<ReviewRecord> getLatestRecord(int artworkId) {
        List<ReviewRecord> records = listByArtwork(artworkId);
        return records.isEmpty() ? Optional.empty() : Optional.of(records.getFirst());
    }

    /**
     * Returns the active record for the artwork whose state is
     * {@code PENDING} or {@code WATCHING}, if any.
     */
    public Optional<ReviewRecord> getActivePendingRecord(int artworkId) {
        return listByArtwork(artworkId).stream()
                .filter(r -> r.state() == ReviewState.PENDING || r.state() == ReviewState.WATCHING)
                .findFirst();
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

    private ReviewRecord buildSanitizedRecord(
            int id,
            int artworkId,
            ArtworkType type,
            ReviewState state,
            String beginDate,
            String endDate,
            Integer rating,
            String review,
            String partLabel,
            WhereToSee whereToSee,
            GamePlatform gamePlatform,
            BookFormat bookFormat,
            long creationOrder) {
        String cleanEndDate = endDate;
        Integer cleanRating = rating;
        String cleanReview = review;

        if (state == ReviewState.PENDING) {
            cleanEndDate = "";
            cleanRating = null;
            cleanReview = "";
        } else if (state == ReviewState.WATCHING) {
            cleanEndDate = "";
            cleanRating = null;
        }

        String cleanPartLabel = (type == ArtworkType.SERIE || type == ArtworkType.VIDEOGAME)
                ? partLabel
                : null;
        WhereToSee cleanWhere = (type == ArtworkType.FILM || type == ArtworkType.SERIE)
                ? whereToSee
                : null;
        GamePlatform cleanGamePlatform = (type == ArtworkType.VIDEOGAME)
                ? gamePlatform
                : null;
        BookFormat cleanBookFormat = (type == ArtworkType.BOOK)
                ? bookFormat
                : null;

        return new ReviewRecord(
                id,
                artworkId,
                state,
                beginDate,
                cleanEndDate,
                cleanRating,
                cleanReview,
                cleanPartLabel,
                cleanWhere,
                cleanGamePlatform,
                cleanBookFormat,
                creationOrder);
    }

    private Artwork requireArtwork(int artworkId) {
        Artwork artwork = query(
                () -> artworkDAO.findById(artworkId),
                "Could not verify artwork " + artworkId + ".");
        if (artwork == null) {
            throw new IllegalArgumentException("Artwork not found with id " + artworkId);
        }
        return artwork;
    }

    @FunctionalInterface
    private interface SqlSupplier<T> {
        T get() throws SQLException;
    }

    private <T> T query(SqlSupplier<T> action, String errorMessage) {
        try {
            return action.get();
        } catch (SQLException e) {
            throw new PersistenceException(errorMessage, e);
        }
    }
}
