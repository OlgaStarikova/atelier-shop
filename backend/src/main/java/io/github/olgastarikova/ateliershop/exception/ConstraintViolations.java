package io.github.olgastarikova.ateliershop.exception;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Tells which database constraint a {@link DataIntegrityViolationException} came from, so a
 * service maps only the violation it expects and lets any other one surface as an error.
 */
public final class ConstraintViolations {

    private ConstraintViolations() {
    }

    public static boolean isViolated(DataIntegrityViolationException e, String constraintName) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return constraintName.equalsIgnoreCase(violation.getConstraintName());
            }
        }
        return false;
    }

}
