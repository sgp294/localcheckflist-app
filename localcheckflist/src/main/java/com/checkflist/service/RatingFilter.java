package com.checkflist.service;

/**
 * Rating filter applied to completed records in History mode.
 */
public enum RatingFilter {
    ANY,
    MIN_7,
    MIN_8,
    MIN_9,
    EXACT_10,
    UNRATED;

    /** Returns {@code true} when {@code rating} satisfies this filter. */
    public boolean matches(Integer rating) {
        return switch (this) {
            case ANY -> true;
            case MIN_7 -> rating != null && rating >= 7;
            case MIN_8 -> rating != null && rating >= 8;
            case MIN_9 -> rating != null && rating >= 9;
            case EXACT_10 -> rating != null && rating == 10;
            case UNRATED -> rating == null;
        };
    }
}
