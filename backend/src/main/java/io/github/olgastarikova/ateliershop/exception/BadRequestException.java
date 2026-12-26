package io.github.olgastarikova.ateliershop.exception;

import org.springframework.http.HttpStatus;

/**
 * The request is well-formed but refers to something that does not exist
 * (e.g. an unknown parent category id in the body). 404 is kept for the URL itself.
 */
public class BadRequestException extends AppException {

    public BadRequestException(ErrorMessage message, Object... args) {
        super(HttpStatus.BAD_REQUEST, message, args);
    }
}
