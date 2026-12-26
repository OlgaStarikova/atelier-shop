package io.github.olgastarikova.ateliershop.dto.color;

import io.github.olgastarikova.ateliershop.validation.SupportedTranslations;
import io.github.olgastarikova.ateliershop.validation.ValidColorCode;
import io.github.olgastarikova.ateliershop.validation.ValidHexColor;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.Map;

/** Create or fully replace a color (PUT sends every field, missing translations are removed). */
public record ColorRequestDto(
        @Schema(description = "cannot be changed after creation", example = "emerald")
        @ValidColorCode
        String code,

        @Schema(description = "swatch; for a print, its dominant color", example = "#046307")
        @ValidHexColor
        String hex,

        @Schema(description = "order in the list, then by name; default 0")
        @PositiveOrZero
        Integer sortOrder,

        @Schema(example = "{\"en\": {\"name\": \"Emerald\"}, \"ru\": {\"name\": \"Изумрудный\"}}")
        @NotNull
        @SupportedTranslations
        Map<String, @Valid ColorTranslationDto> translations
) {
}
