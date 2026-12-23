package io.github.olgastarikova.ateliershop.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * URL part set by the admin: lowercase Latin letters and digits separated by single
 * hyphens ("summer-dresses"), up to 120 characters. The same rule is a CHECK in the DB.
 */
@Documented
@NotNull
@Size(max = 120)
@Pattern(regexp = ValidSlug.REGEXP)
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidSlug {

    String REGEXP = "^[a-z0-9]+(-[a-z0-9]+)*$";

    String message() default "must be lowercase Latin letters and digits separated by hyphens,"
            + " up to 120 characters";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
