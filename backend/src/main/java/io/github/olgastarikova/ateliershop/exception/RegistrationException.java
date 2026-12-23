package io.github.olgastarikova.ateliershop.exception;

import org.springframework.http.HttpStatus;

public class RegistrationException extends AppException {

    public RegistrationException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
