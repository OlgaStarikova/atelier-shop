package io.github.olgastarikova.ateliershop.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A color as #RRGGBB in any case; it is stored in upper case. */
@Documented
@NotNull
@Pattern(regexp = ValidHexColor.REGEXP)
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidHexColor {

    String REGEXP = "^#[0-9a-fA-F]{6}$";

    String message() default "must be a color in the #RRGGBB format, e.g. #046307";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
