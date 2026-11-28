package com.bibliotech.auth.exception;

/** Wrong username/password or bad token (HTTP 401). */
public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException(String message) {
        super(message);
    }
}
