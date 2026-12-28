package com.checkflist.model;

import java.util.Objects;

/**
 * Representation of a consumption record with partial text dates
 * ({@code YYYY-MM-DD}, {@code YYYY-MM}, {@code YYYY}, or an empty string),
 * optional part label (watched seasons for series or DLC/expansion for video
 * games), and optional single origin (streaming service, game platform, or book
 * format). When persisted in SQLite, {@code creationOrder} maps to
 * {@code review_id}.
 */
public record ReviewRecord(
        int id,
        int artworkId,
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

    public ReviewRecord {
        Objects.requireNonNull(state, "Record state is required");
        beginDate = normalizeDate(beginDate);
        endDate = normalizeDate(endDate);
        review = review == null ? "" : review;
        partLabel = normalizeOptional(partLabel);
    }

    /** Returns a copy of this record with updated editable fields. */
    public ReviewRecord withDetails(
            ReviewState newState,
            String newBeginDate,
            String newEndDate,
            Integer newRating,
            String newReview,
            String newPartLabel,
            WhereToSee newWhereToSee,
            GamePlatform newGamePlatform,
            BookFormat newBookFormat) {
        return new ReviewRecord(
                id,
                artworkId,
                newState,
                newBeginDate,
                newEndDate,
                newRating,
                newReview,
                newPartLabel,
                newWhereToSee,
                newGamePlatform,
                newBookFormat,
                creationOrder);
    }

    private static String normalizeDate(String value) {
        return value == null ? "" : value.trim();
    }

    private static String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
