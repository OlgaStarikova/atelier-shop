package io.github.olgastarikova.ateliershop.exception;

import org.springframework.http.HttpStatus;

/**
 * The request is valid but clashes with the current state (e.g. not enough stock).
 */
public class ConflictException extends AppException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
