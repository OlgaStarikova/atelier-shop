package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ProductLinkRequestDto(
        @Schema(description = "the same model in another fabric", example = "12")
        @NotNull
        Long productId
) {
}
