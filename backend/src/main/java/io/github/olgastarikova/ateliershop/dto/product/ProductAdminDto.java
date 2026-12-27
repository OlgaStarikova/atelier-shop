package io.github.olgastarikova.ateliershop.dto.product;

import io.github.olgastarikova.ateliershop.dto.category.CategoryRefDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** A product as the admin edits it: own settings, effective ones and all translations. */
public record ProductAdminDto(
        Long id,
        Long categoryId,
        String slug,
        BigDecimal basePrice,
        @Schema(description = "own setting, as saved")
        boolean madeToOrder,
        @Schema(description = "what the shop applies: false if a category on the path disables it")
        boolean madeToOrderEffective,
        @Schema(description = "categories on the path that disable made to order; empty if none")
        List<CategoryRefDto> madeToOrderBlockedBy,
        Integer productionDaysMin,
        Integer productionDaysMax,
        boolean customSizeAllowed,
        Integer customProductionDaysMin,
        Integer customProductionDaysMax,
        BigDecimal customSizeSurcharge,
        @Schema(description = "visible in the public catalog")
        boolean published,
        @Schema(description = "first publication, kept on unpublish; null for a new draft")
        Instant publishedAt,
        Map<String, ProductTranslationDto> translations,
        @Schema(description = "every photo in display order, the main one first; empty if none")
        List<ProductImageDto> images,
        @Schema(description = "by color, then by size; empty if none")
        List<VariantAdminDto> variants,
        @Schema(description = "the same model in other fabrics, drafts too; empty if none")
        List<OtherFabricAdminDto> otherFabrics,
        @Schema(description = "\"you may also like\" as picked, drafts too; empty if none")
        List<RecommendationAdminDto> recommendations,
        Instant createdAt,
        Instant updatedAt
) {
}
