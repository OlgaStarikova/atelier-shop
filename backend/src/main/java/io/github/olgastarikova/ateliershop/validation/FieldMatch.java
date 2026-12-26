package io.github.olgastarikova.ateliershop.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Class-level check that two fields are equal (e.g. password and repeatPassword).
 * The error is reported on the {@link #second()} field.
 */
@Documented
@Constraint(validatedBy = FieldMatchValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface FieldMatch {

    String first();

    String second();

    String message() default "{validation.fields-mismatch}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
