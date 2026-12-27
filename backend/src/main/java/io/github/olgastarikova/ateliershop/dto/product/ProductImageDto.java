package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;

public record ProductImageDto(
        Long id,
        String url,
        @Schema(description = "null for a general photo, shown with every color")
        Long colorId
) {
}
