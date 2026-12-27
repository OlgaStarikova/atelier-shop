package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductCardDto;
import io.github.olgastarikova.ateliershop.dto.product.RecommendationsRequestDto;
import io.github.olgastarikova.ateliershop.i18n.Localized;
import io.github.olgastarikova.ateliershop.service.ProductRecommendationService;
import io.github.olgastarikova.ateliershop.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Product recommendations", description = "\"You may also like\" on a product page")
@RestController
@RequestMapping("/products")
@RequiredArgsConstructor
public class ProductRecommendationController {

    private final ProductService productService;
    private final ProductRecommendationService recommendationService;

    @Operation(summary = "Get products to show under \"you may also like\"",
            description = "First the ones picked by the admin, then the newest of the same"
                    + " category, then of its sibling categories. Only what can be bought now,"
                    + " one product per model. 404 for a draft or deleted product.")
    @SecurityRequirements
    @Localized
    @GetMapping("/{slug}/recommendations")
    public List<ProductCardDto> getRecommendations(
            @PathVariable String slug,
            @Parameter(description = "how many products at most, 1–24")
            @RequestParam(defaultValue = "8") @Min(1) @Max(24) int limit) {
        return productService.getRecommendations(slug, limit);
    }

    @Operation(summary = "Replace the products picked for \"you may also like\"",
            description = "The whole list in display order; drafts and sold out products are"
                    + " saved too and shown once they can be bought. 400 for the product"
                    + " itself, a repeated or an unknown product.")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}/recommendations")
    public ProductAdminDto replace(@PathVariable Long id,
                                   @Valid @RequestBody RecommendationsRequestDto request) {
        return recommendationService.replace(id, request.productIds());
    }
}
