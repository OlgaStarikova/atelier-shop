package io.github.olgastarikova.ateliershop.dto.product;

/** The same model in another fabric as the admin sees it: drafts too. */
public record OtherFabricAdminDto(
        Long id,
        String slug,
        String title,
        String fabric,
        boolean published
) {
}
