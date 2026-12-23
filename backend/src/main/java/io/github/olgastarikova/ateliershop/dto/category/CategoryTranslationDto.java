package io.github.olgastarikova.ateliershop.dto.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryTranslationDto(
        @NotBlank @Size(max = 100) String name
) {

    public CategoryTranslationDto {
        name = name == null ? null : name.strip();
    }
}
