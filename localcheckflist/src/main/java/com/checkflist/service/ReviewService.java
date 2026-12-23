package com.checkflist.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.checkflist.model.ReviewRecord;
import com.checkflist.model.ReviewState;

/**
 * Provisional in-memory service for managing multiple consumption records per
 * artwork and derived metrics.
 */
public class ReviewService {

    private final InMemoryStore store;

    /**
     * Creates the service backed by an in-memory store.
     *
     * @param store store shared with {@link ArtworkService}
     */
    public ReviewService(InMemoryStore store) {
        this.store = Objects.requireNonNull(store, "Store is required");
    }

    /**
     * Lists all records for an artwork ordered newest to oldest by creation
     * order.
     */
    public List<ReviewRecord> listByArtwork(int artworkId) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId)
                .sorted(Comparator.comparingLong(ReviewRecord::creationOrder).reversed())
                .toList();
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
        int id = store.nextRecordId();
        ReviewRecord created = new ReviewRecord(
                id,
                artworkId,
                state,
                beginDate,
                endDate,
                rating,
                review == null ? "" : review,
                store.nextCreationOrder());
        store.records().put(id, created);
        return created;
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
        ReviewRecord existing = store.records().get(recordId);
        if (existing == null) {
            throw new IllegalArgumentException("Record not found with id " + recordId);
        }
        ReviewRecord updated = existing.withDetails(state, beginDate, endDate, rating, review);
        store.records().put(recordId, updated);
        return updated;
    }

    /** Deletes a single record. */
    public void delete(int recordId) {
        store.records().remove(recordId);
    }

    /** Returns the most recently created record for the artwork, if any. */
    public Optional<ReviewRecord> getLatestRecord(int artworkId) {
        return store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId)
                .max(Comparator.comparingLong(ReviewRecord::creationOrder));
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
        return (int) store.records().values().stream()
                .filter(r -> r.artworkId() == artworkId && r.state() == ReviewState.DONE)
                .count();
    }

    private void ensureArtworkExists(int artworkId) {
        if (!store.artworks().containsKey(artworkId)) {
            throw new IllegalArgumentException("Artwork not found with id " + artworkId);
        }
    }
}
