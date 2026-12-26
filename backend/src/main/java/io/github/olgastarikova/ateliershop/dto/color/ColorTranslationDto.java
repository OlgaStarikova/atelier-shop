package io.github.olgastarikova.ateliershop.dto.color;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ColorTranslationDto(
        @NotBlank @Size(max = 50) String name
) {

    public ColorTranslationDto {
        name = name == null ? null : name.strip();
    }
}
