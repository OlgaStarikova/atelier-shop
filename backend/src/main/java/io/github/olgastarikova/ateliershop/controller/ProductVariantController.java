package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.product.VariantAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.VariantRequestDto;
import io.github.olgastarikova.ateliershop.service.ProductVariantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Writing only: variants are read with their product (ProductController). */
@Tag(name = "Product variants", description = "Sizes and colors of a product, admin editing")
@RestController
@RequestMapping("/products/{id}/variants")
@RequiredArgsConstructor
public class ProductVariantController {

    private final ProductVariantService variantService;

    @Operation(summary = "Add a size and color to a product",
            description = "400 for an unknown size or color, 409 if the product already has"
                    + " this pair or the SKU is taken. Does not publish the product.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VariantAdminDto create(@PathVariable Long id,
                                  @Valid @RequestBody VariantRequestDto request) {
        return variantService.create(id, request);
    }

    @Operation(summary = "Change the stock and SKU of a variant",
            description = "Every field is sent; a missing SKU is cleared. 409 if the size or"
                    + " color differs from the saved one. To fix a wrong variant: clear its SKU"
                    + " if it moves, create the right variant, then delete the wrong one.")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{variantId}")
    public VariantAdminDto update(@PathVariable Long id, @PathVariable Long variantId,
                                  @Valid @RequestBody VariantRequestDto request) {
        return variantService.update(id, variantId, request);
    }

    @Operation(summary = "Delete a variant",
            description = "Deleting the last variant of a published product also unpublishes"
                    + " the product: it disappears from the catalog.")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{variantId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @PathVariable Long variantId) {
        variantService.delete(id, variantId);
    }
}
