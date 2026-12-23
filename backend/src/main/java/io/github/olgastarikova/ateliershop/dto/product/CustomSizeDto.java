package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** The "Sew to my measurements" offer on a product card. */
public record CustomSizeDto(
        @Schema(description = "false also when the product is not effectively made to order")
        boolean allowed,

        @Schema(description = "basePrice + surcharge; the designer confirms the final price"
                + " after seeing the measurements. Null when not allowed")
        BigDecimal priceFrom,

        @Schema(description = "null when not allowed")
        DaysRangeDto productionDays
) {
    public static final CustomSizeDto NOT_ALLOWED = new CustomSizeDto(false, null, null);
}
