package io.github.olgastarikova.ateliershop.dto.category;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Public category page, in the request language. */
public record CategoryDto(
        Long id,
        String slug,
        String name,
        @Schema(description = "effective: false if this category or any ancestor disables it")
        boolean madeToOrderAllowed,
        @Schema(description = "from the root down to this category, inclusive")
        List<CategoryRefDto> breadcrumbs,
        List<CategoryRefDto> children
) {
}
