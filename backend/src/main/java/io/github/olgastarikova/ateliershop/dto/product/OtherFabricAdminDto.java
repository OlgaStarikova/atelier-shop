package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;

/** The same model in another fabric as the admin sees it: drafts too. */
public record OtherFabricAdminDto(
        Long id,
        String slug,
        String title,
        String fabric,
        boolean published,
        @Schema(description = "main photo; null if the product has none")
        String imageUrl
) {
}
