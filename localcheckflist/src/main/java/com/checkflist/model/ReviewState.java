package com.checkflist.model;

/** Possible consumption statuses for an artwork. */
public enum ReviewState {
    /** The artwork has not been started yet. */
    PENDING,
    /** The artwork is currently being consumed. */
    WATCHING,
    /** The artwork has been completed. */
    DONE
}
