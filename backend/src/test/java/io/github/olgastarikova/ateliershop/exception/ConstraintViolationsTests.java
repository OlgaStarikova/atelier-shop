package io.github.olgastarikova.ateliershop.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class ConstraintViolationsTests {

    @Test
    void matchesOnlyTheNamedConstraint() {
        DataIntegrityViolationException slug = violation("ux_products_slug");
        DataIntegrityViolationException foreignKey = violation("fk_products_category");

        assertThat(ConstraintViolations.isViolated(slug, "ux_products_slug")).isTrue();
        assertThat(ConstraintViolations.isViolated(foreignKey, "ux_products_slug")).isFalse();
    }

    @Test
    void violationWithoutAConstraintNameIsNotMatched() {
        assertThat(ConstraintViolations.isViolated(
                new DataIntegrityViolationException("no cause"), "ux_products_slug")).isFalse();
        assertThat(ConstraintViolations.isViolated(violation(null), "ux_products_slug")).isFalse();
    }

    private static DataIntegrityViolationException violation(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("violation", new SQLException(), constraintName));
    }

}
