package io.github.olgastarikova.ateliershop.dto.product;

import io.swagger.v3.oas.annotations.media.Schema;

/** A product picked for "you may also like" as the admin sees it: drafts too. */
public record RecommendationAdminDto(
        Long id,
        String slug,
        String title,
        String fabric,
        boolean published,
        @Schema(description = "main photo; null if the product has none")
        String imageUrl
) {
}
