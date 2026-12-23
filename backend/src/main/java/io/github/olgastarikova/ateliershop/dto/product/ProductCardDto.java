package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** A short card in the product list, in the request language. */
public record ProductCardDto(
        Long id,
        String slug,
        String title,
        @Schema(description = "base price, EUR")
        BigDecimal price,
        @Schema(description = "effective: false if a category on the path disables it")
        boolean madeToOrder
) {
}
