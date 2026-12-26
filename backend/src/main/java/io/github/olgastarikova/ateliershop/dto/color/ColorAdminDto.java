package io.github.olgastarikova.ateliershop.dto.color;

import java.util.Map;

/** A color as the admin edits it: all translations. */
public record ColorAdminDto(
        Long id,
        String code,
        String hex,
        int sortOrder,
        Map<String, ColorTranslationDto> translations
) {
}
