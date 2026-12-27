package io.github.olgastarikova.ateliershop.dto.product;

import io.github.olgastarikova.ateliershop.dto.category.CategoryRefDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorDto;
import io.github.olgastarikova.ateliershop.dto.size.SizeDto;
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
        CustomSizeDto customSize,
        @Schema(description = "at least one variant can be bought")
        boolean available,
        @Schema(description = "first published not long ago (app.shop.new-days)")
        boolean isNew,
        @Schema(description = "every photo in display order, the main one first; empty if none")
        List<ProductImageDto> images,
        @Schema(description = "every color of the product in display order, sold out ones too")
        List<ColorDto> colors,
        @Schema(description = "every size of the product in display order, sold out ones too")
        List<SizeDto> sizes,
        @Schema(description = "by color, then by size; a missing pair does not exist")
        List<VariantDto> variants,
        @Schema(description = "the same model in other fabrics, newest first, sold out ones too")
        List<OtherFabricDto> otherFabrics
) {
}
