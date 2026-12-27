package io.github.olgastarikova.ateliershop.exception;

import org.springframework.http.HttpStatus;

/** The photo storage did not save a file; the reason is in the log only. */
public class StorageUnavailableException extends AppException {

    public StorageUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, ErrorMessage.STORAGE_UNAVAILABLE);
    }
}
