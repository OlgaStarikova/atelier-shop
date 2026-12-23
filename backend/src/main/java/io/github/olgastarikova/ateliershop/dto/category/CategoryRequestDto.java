package io.github.olgastarikova.ateliershop.dto.category;

import io.github.olgastarikova.ateliershop.validation.SupportedTranslations;
import io.github.olgastarikova.ateliershop.validation.ValidSlug;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.Map;

/** Create or fully replace a category (PUT sends every field, missing translations are removed). */
public record CategoryRequestDto(
        @Schema(description = "null for a root category", example = "1")
        Long parentId,

        @Schema(example = "sport")
        @ValidSlug
        String slug,

        @Schema(description = "order among siblings, then by name; default 0")
        @PositiveOrZero
        Integer sortOrder,

        @Schema(description = "false = this category and its subtree sell from stock only;"
                + " default true")
        Boolean madeToOrderAllowed,

        @Schema(example = "{\"en\": {\"name\": \"Sport\"}, \"ru\": {\"name\": \"Спорт\"}}")
        @NotNull
        @SupportedTranslations
        Map<String, @Valid CategoryTranslationDto> translations
) {
}
