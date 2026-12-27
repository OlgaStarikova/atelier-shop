package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** One photo in the new order. */
public record ImagePlaceDto(
        @Schema(example = "31")
        @NotNull
        Long id,
        @Schema(description = "null or missing: a general photo", example = "3")
        Long colorId
) {
}
