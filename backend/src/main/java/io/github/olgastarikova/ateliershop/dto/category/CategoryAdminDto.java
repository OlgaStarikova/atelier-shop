package io.github.olgastarikova.ateliershop.dto.category;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;

/** A category as the admin edits it: own settings and all translations. */
public record CategoryAdminDto(
        Long id,
        Long parentId,
        String slug,
        int sortOrder,
        @Schema(description = "own setting, as saved")
        boolean madeToOrderAllowed,
        @Schema(description = "what the shop applies: false if an ancestor disables it")
        boolean madeToOrderEffective,
        Map<String, CategoryTranslationDto> translations,
        Instant createdAt,
        Instant updatedAt
) {
}
