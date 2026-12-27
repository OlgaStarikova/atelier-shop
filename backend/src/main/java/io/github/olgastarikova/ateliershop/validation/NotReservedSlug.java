package io.github.olgastarikova.ateliershop.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A product slug that is not an address of the site itself: GET /products/new is the list of
 * new arrivals. Goes together with {@link ValidSlug}, which checks the format. Not a @Pattern:
 * Swagger shows only one per field, and it must be the format.
 */
@Documented
@Constraint(validatedBy = NotReservedSlugValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface NotReservedSlug {

    String message() default "{validation.slug-reserved}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
