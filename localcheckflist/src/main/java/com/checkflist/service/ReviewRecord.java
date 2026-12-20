package com.checkflist.service;

import java.util.Objects;

import com.checkflist.model.ReviewState;

/**
 * Representación de un registro de consumo con fechas parciales en texto
 * ({@code YYYY-MM-DD}, {@code YYYY-MM}, {@code YYYY} o cadena vacía).
 */
public record ReviewRecord(
        int id,
        int artworkId,
        ReviewState state,
        String beginDate,
        String endDate,
        Integer rating,
        String review,
        long creationOrder) {

    public ReviewRecord {
        Objects.requireNonNull(state, "El estado del registro es obligatorio");
        beginDate = normalizeDate(beginDate);
        endDate = normalizeDate(endDate);
        review = review == null ? "" : review;
    }

    /** Devuelve una copia del registro sin valoración ni reseña. */
    public ReviewRecord withClearedRatingAndReview() {
        return new ReviewRecord(id, artworkId, state, beginDate, endDate, null, "", creationOrder);
    }

    /** Devuelve una copia del registro actualizando sus datos editables. */
    public ReviewRecord withDetails(
            ReviewState newState,
            String newBeginDate,
            String newEndDate,
            Integer newRating,
            String newReview) {
        return new ReviewRecord(id, artworkId, newState, newBeginDate, newEndDate, newRating, newReview, creationOrder);
    }

    private static String normalizeDate(String value) {
        return value == null ? "" : value.trim();
    }
}
