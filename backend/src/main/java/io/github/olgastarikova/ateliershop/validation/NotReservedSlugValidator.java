package io.github.olgastarikova.ateliershop.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** A missing slug is valid here: ValidSlug reports it. */
public class NotReservedSlugValidator implements ConstraintValidator<NotReservedSlug, String> {

    private static final String RESERVED = "new";

    @Override
    public boolean isValid(String slug, ConstraintValidatorContext context) {
        return !RESERVED.equals(slug);
    }
}
