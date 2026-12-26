package io.github.olgastarikova.ateliershop.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * For the {@code translations} map of admin DTOs ({@code {"en": {...}, "ru": {...}}}):
 * every key is a supported language, the default language is present, no value is null.
 * A null map is valid, combine with {@code @NotNull} when the map is required.
 * The values themselves are checked with {@code Map<String, @Valid Dto>}.
 */
@Documented
@Constraint(validatedBy = SupportedTranslationsValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface SupportedTranslations {

    String message() default "{validation.translations.invalid}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
