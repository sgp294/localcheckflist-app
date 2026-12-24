package com.checkflist.service;

/**
 * Unchecked exception thrown when a database persistence operation fails,
 * keeping {@code java.sql} details out of the UI layer.
 */
public class PersistenceException extends RuntimeException {

    /**
     * Creates a persistence exception with a descriptive message and cause.
     *
     * @param message description of the failure
     * @param cause underlying exception
     */
    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
