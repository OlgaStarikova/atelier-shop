package io.github.olgastarikova.ateliershop.exception;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * Base class for expected (business) errors. Each subclass defines its HTTP status.
 * The client gets the text in the request language from GlobalExceptionHandler; getMessage()
 * is for logs: the key and the arguments.
 */
public abstract class AppException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorMessage errorMessage;
    private final transient Object[] args;

    protected AppException(HttpStatus status, ErrorMessage errorMessage, Object... args) {
        super(args.length == 0 ? errorMessage.key() : errorMessage.key() + " " + List.of(args));
        this.status = status;
        this.errorMessage = errorMessage;
        this.args = args;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public ErrorMessage getErrorMessage() {
        return errorMessage;
    }

    public Object[] getArgs() {
        return args;
    }
}
