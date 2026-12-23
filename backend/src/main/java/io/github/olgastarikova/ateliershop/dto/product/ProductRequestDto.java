package io.github.olgastarikova.ateliershop.dto.product;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.olgastarikova.ateliershop.validation.SupportedTranslations;
import io.github.olgastarikova.ateliershop.validation.ValidSlug;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Create or fully replace a product (PUT sends every field, missing translations are removed).
 * Day ranges are both set or both empty, with min &lt;= max.
 */
public record ProductRequestDto(
        @Schema(description = "a category without subcategories", example = "2")
        @NotNull
        Long categoryId,

        @Schema(example = "linen-shirt-sand")
        @ValidSlug
        String slug,

        @Schema(description = "price for every colour and size, EUR", example = "89.00")
        @NotNull
        @DecimalMin(value = "0.01")
        @Digits(integer = 8, fraction = 2)
        BigDecimal basePrice,

        @Schema(description = "can be sewn when out of stock; default false."
                + " Needs productionDaysMin/Max")
        Boolean madeToOrder,

        @Schema(description = "made to order, standard size: days to sew", example = "7")
        @PositiveOrZero @Max(365)
        Integer productionDaysMin,

        @Schema(example = "14")
        @PositiveOrZero @Max(365)
        Integer productionDaysMax,

        @Schema(description = "\"Sew to my measurements\" button; works only when the product"
                + " is effectively made to order. Default false")
        Boolean customSizeAllowed,

        @Schema(description = "days to sew to measurements; empty = the same as productionDays")
        @PositiveOrZero @Max(365)
        Integer customProductionDaysMin,

        @PositiveOrZero @Max(365)
        Integer customProductionDaysMax,

        @Schema(description = "added to basePrice for custom measurements (the \"from\" price);"
                + " empty = no surcharge", example = "20.00")
        @PositiveOrZero
        @Digits(integer = 8, fraction = 2)
        BigDecimal customSizeSurcharge,

        @Schema(example = "{\"en\": {\"title\": \"Linen shirt\", \"description\": \"Loose fit\","
                + " \"fabric\": \"100% linen\"}}")
        @NotNull
        @SupportedTranslations
        Map<String, @Valid ProductTranslationDto> translations
) {
    public boolean madeToOrderOrDefault() {
        return Boolean.TRUE.equals(madeToOrder);
    }

    public boolean customSizeAllowedOrDefault() {
        return Boolean.TRUE.equals(customSizeAllowed);
    }

    // the checks below are bean properties for the validator only: not part of the JSON

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "productionDaysMin and productionDaysMax: set both or neither,"
            + " min must not be greater than max")
    public boolean isProductionDays() {
        return isValidRange(productionDaysMin, productionDaysMax);
    }

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "customProductionDaysMin and customProductionDaysMax: set both or"
            + " neither, min must not be greater than max")
    public boolean isCustomProductionDays() {
        return isValidRange(customProductionDaysMin, customProductionDaysMax);
    }

    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "a made-to-order product needs productionDaysMin and productionDaysMax")
    public boolean isMadeToOrderDays() {
        return !madeToOrderOrDefault() || productionDaysMin != null;
    }

    private static boolean isValidRange(Integer min, Integer max) {
        if (min == null || max == null) {
            return min == null && max == null;
        }
        return min <= max;
    }
}
