package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Create or fully replace a variant. */
public record VariantRequestDto(
        @Schema(description = "cannot be changed after creation", example = "2")
        @NotNull
        Long sizeId,

        @Schema(description = "cannot be changed after creation", example = "3")
        @NotNull
        Long colorId,

        // required: a field missing in PUT must not silently reset the stock
        @Schema(description = "ready pieces", example = "4")
        @NotNull
        @PositiveOrZero
        Integer stock,

        @Schema(description = "optional; missing or null in PUT clears it", example = "LS-SAND-M")
        @Size(max = 64)
        String sku
) {
    public VariantRequestDto {
        if (sku != null) {
            sku = sku.strip();
            if (sku.isEmpty()) {
                sku = null;
            }
        }
    }
}
