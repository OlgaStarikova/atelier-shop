package io.github.olgastarikova.ateliershop.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for expected (business) errors. Each subclass defines its HTTP status,
 * and the message is safe to show to the client.
 */
public abstract class AppException extends RuntimeException {

    private final HttpStatus status;

    protected AppException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    protected AppException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
