package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** A size and color of a product as the customer sees it; the exact stock is not shown. */
public record VariantDto(
        Long id,
        @Schema(description = "one of the product's sizes")
        Long sizeId,
        @Schema(description = "one of the product's colors")
        Long colorId,
        @Schema(description = "the same as the product price, EUR")
        BigDecimal price,
        @Schema(description = "can be bought: in stock or effectively made to order")
        boolean available,
        @Schema(description = "true: ready, use dispatchDays; false but available:"
                + " will be sewn, use productionDays")
        boolean inStock
) {
}
