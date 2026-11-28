package com.bibliotech.auth.exception;

/** Duplicate record (HTTP 409). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
