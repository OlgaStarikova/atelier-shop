package io.github.olgastarikova.ateliershop.dto.product;

import io.github.olgastarikova.ateliershop.dto.color.ColorDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/** A short card in the product list, in the request language. */
public record ProductCardDto(
        Long id,
        String slug,
        String title,
        @Schema(description = "base price, EUR")
        BigDecimal price,
        @Schema(description = "effective: false if a category on the path disables it")
        boolean madeToOrder,
        @Schema(description = "at least one variant can be bought")
        boolean available,
        @Schema(description = "first published not long ago (app.shop.new-days)")
        boolean isNew,
        @Schema(description = "main photo; null if the product has none")
        String imageUrl,
        @Schema(description = "every color of the product, sold out ones too")
        List<ColorDto> colors
) {
}
