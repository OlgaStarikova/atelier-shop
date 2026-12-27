package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** The same model in another fabric, a link on the product page, in the request language. */
public record OtherFabricDto(
        Long id,
        String slug,
        String title,
        String fabric,
        @Schema(description = "base price, EUR")
        BigDecimal price,
        @Schema(description = "at least one variant can be bought")
        boolean available,
        @Schema(description = "main photo; null if the product has none")
        String imageUrl
) {
}
