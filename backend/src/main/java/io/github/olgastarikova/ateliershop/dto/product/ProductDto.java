package io.github.olgastarikova.ateliershop.dto.product;

import io.github.olgastarikova.ateliershop.dto.category.CategoryRefDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/** The full product page, in the request language. */
public record ProductDto(
        Long id,
        String slug,
        String title,
        String description,
        String fabric,
        @Schema(description = "null if not given")
        String care,
        @Schema(description = "base price, EUR")
        BigDecimal price,
        @Schema(description = "category path from the root down to the product's category")
        List<CategoryRefDto> breadcrumbs,
        @Schema(description = "effective: false if a category on the path disables it")
        boolean madeToOrder,
        @Schema(description = "in stock: \"we ship within N days\", the same for every product")
        DaysRangeDto dispatchDays,
        @Schema(description = "made to order, standard size; null when not made to order")
        DaysRangeDto productionDays,
        CustomSizeDto customSize
) {
}
