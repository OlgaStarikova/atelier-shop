package io.github.olgastarikova.ateliershop.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A product slug that is not an address of the site itself: GET /products/new is the list of
 * new arrivals. Goes together with {@link ValidSlug}, which checks the format.
 */
@Documented
@Pattern(regexp = "(?!new$).*")
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface NotReservedSlug {

    String message() default "{validation.slug-reserved}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
