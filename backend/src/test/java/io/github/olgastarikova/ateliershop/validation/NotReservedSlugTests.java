package io.github.olgastarikova.ateliershop.validation;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.media.Schema;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Pattern;
import org.junit.jupiter.api.Test;

class NotReservedSlugTests {

    /**
     * Swagger shows one pattern per field. With a second one here it was the format of a slug
     * in some runs of the JVM and this check in others.
     */
    @Test
    void checkIsNotAPatternForSwagger() {
        assertThat(NotReservedSlug.class.isAnnotationPresent(Pattern.class)).isFalse();

        Schema<?> schema = ModelConverters.getInstance()
                .resolveAsResolvedSchema(new AnnotatedType(Request.class)).schema;
        Schema<?> slug = (Schema<?>) schema.getProperties().get("slug");
        assertThat(slug.getPattern()).isEqualTo(ValidSlug.REGEXP);
    }

    @Test
    void onlyTheWholeWordIsReserved() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertThat(validator.validate(new Request("new"))).singleElement()
                    .extracting(violation -> violation.getMessageTemplate())
                    .isEqualTo("{validation.slug-reserved}");
            for (String allowed : new String[] {"new-dress", "renew", "news"}) {
                assertThat(validator.validate(new Request(allowed))).as(allowed).isEmpty();
            }
            // a missing slug is reported by ValidSlug alone
            assertThat(validator.validate(new Request(null))).hasSize(1);
        }
    }

    private record Request(@ValidSlug @NotReservedSlug String slug) {
    }
}
