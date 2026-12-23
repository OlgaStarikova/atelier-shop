package io.github.olgastarikova.ateliershop.dto.category;

/** A link to a category: breadcrumbs and children of a category page. */
public record CategoryRefDto(Long id, String slug, String name) {
}
