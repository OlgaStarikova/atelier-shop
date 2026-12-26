package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;

/** A variant as the admin edits it, with the exact stock. */
public record VariantAdminDto(
        Long id,
        Long sizeId,
        String sizeCode,
        Long colorId,
        String colorCode,
        int stock,
        @Schema(description = "null if not given")
        String sku
) {
}
