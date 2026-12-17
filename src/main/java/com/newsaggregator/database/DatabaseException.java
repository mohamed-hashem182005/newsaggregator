package com.newsaggregator.database;

/**
 * Thrown when the database layer cannot complete an operation.
 */
public class DatabaseException extends RuntimeException {

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }

    public DatabaseException(String message) {
        super(message);
    }
}
