package io.github.olgastarikova.ateliershop.dto.color;

/** A color in the request language. */
public record ColorDto(Long id, String code, String hex, String name) {
}
