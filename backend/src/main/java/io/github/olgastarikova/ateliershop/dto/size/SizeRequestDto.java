package io.github.olgastarikova.ateliershop.dto.size;

import io.github.olgastarikova.ateliershop.validation.ValidSizeCode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** Create or fully replace a size. */
public record SizeRequestDto(
        @Schema(description = "cannot be changed after creation", example = "XS")
        @ValidSizeCode
        String code,

        // required: a default of 0 would silently put a new size before S
        @Schema(description = "order in the list, then by code; S is 10, M is 20", example = "5")
        @NotNull
        @PositiveOrZero
        Integer sortOrder
) {
}
