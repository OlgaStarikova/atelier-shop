package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record RecommendationsRequestDto(
        @Schema(description = "the whole list in display order, up to 24; empty removes it",
                example = "[12, 7]")
        @NotNull
        @Size(max = 24, message = "{validation.recommendations-size}")
        List<@NotNull Long> productIds
) {
}
