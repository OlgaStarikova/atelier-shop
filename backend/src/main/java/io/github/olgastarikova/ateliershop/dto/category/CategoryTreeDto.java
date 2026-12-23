package io.github.olgastarikova.ateliershop.dto.category;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** A node of the public menu tree, in the request language. */
public record CategoryTreeDto(
        Long id,
        String slug,
        String name,
        @Schema(description = "effective: false if this category or any ancestor disables it")
        boolean madeToOrderAllowed,
        List<CategoryTreeDto> children
) {
}
