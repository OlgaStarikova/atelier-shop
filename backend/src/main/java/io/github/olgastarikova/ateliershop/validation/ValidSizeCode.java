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

/** Size code set by the admin: "XL", "ONE_SIZE", "42". The same rule is a CHECK in the DB. */
@Documented
@NotNull
@Size(max = 20)
@Pattern(regexp = ValidSizeCode.REGEXP)
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidSizeCode {

    String REGEXP = "^[A-Z0-9]+(_[A-Z0-9]+)*$";

    String message() default "must be uppercase Latin letters and digits separated by underscores,"
            + " up to 20 characters";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
