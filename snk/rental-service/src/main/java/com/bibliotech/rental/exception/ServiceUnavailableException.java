package com.bibliotech.rental.exception;

/** Another microservice could not be reached (HTTP 503). */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message) {
        super(message);
    }
}
