package studio.gavrilova.shop.dto.category;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.Map;
import studio.gavrilova.shop.validation.SupportedTranslations;
import studio.gavrilova.shop.validation.ValidSlug;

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
