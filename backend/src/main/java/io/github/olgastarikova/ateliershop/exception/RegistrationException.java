package io.github.olgastarikova.ateliershop.exception;

import org.springframework.http.HttpStatus;

public class RegistrationException extends AppException {

    public RegistrationException(ErrorMessage message, Object... args) {
        super(HttpStatus.CONFLICT, message, args);
    }
}
