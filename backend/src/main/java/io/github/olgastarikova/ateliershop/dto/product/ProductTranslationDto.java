package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProductTranslationDto(
        @NotBlank @Size(max = 200) String title,

        @NotBlank @Size(max = 5000) String description,

        @Schema(description = "composition and description of the fabric", example = "100% linen")
        @NotBlank @Size(max = 300) String fabric,

        @Schema(description = "care instructions, optional")
        @Size(max = 500) String care
) {
    public ProductTranslationDto {
        title = strip(title);
        description = strip(description);
        fabric = strip(fabric);
        care = strip(care);
        // an empty optional field is "not set", not a blank text on the card
        if (care != null && care.isEmpty()) {
            care = null;
        }
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
