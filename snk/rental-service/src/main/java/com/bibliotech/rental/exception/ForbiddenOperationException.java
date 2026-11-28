package com.bibliotech.rental.exception;

/** The user may not act on this record (HTTP 403). */
public class ForbiddenOperationException extends RuntimeException {
    public ForbiddenOperationException(String message) {
        super(message);
    }
}
