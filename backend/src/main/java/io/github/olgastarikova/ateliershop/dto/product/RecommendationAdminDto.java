package io.github.olgastarikova.ateliershop.dto.product;

/** A product picked for "you may also like" as the admin sees it: drafts too. */
public record RecommendationAdminDto(
        Long id,
        String slug,
        String title,
        String fabric,
        boolean published
) {
}
