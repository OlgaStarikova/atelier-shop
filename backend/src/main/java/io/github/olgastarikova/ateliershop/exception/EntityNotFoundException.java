package io.github.olgastarikova.ateliershop.exception;

import org.springframework.http.HttpStatus;

public class EntityNotFoundException extends AppException {

    public EntityNotFoundException(ErrorMessage message, Object... args) {
        super(HttpStatus.NOT_FOUND, message, args);
    }
}
