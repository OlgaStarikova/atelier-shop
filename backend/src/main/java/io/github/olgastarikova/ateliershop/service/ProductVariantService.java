package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.product.VariantAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.VariantRequestDto;

/** Admin editing of product variants; reading goes with the product (ProductService). */
public interface ProductVariantService {

    /** 400 for an unknown size or color, 409 for a taken size and color pair or SKU. */
    VariantAdminDto create(Long productId, VariantRequestDto request);

    /** Replaces stock and SKU; 409 if the size or color differs from the saved one. */
    VariantAdminDto update(Long productId, Long variantId, VariantRequestDto request);

    /** Soft delete; deleting the last variant of a published product unpublishes it. */
    void delete(Long productId, Long variantId);
}
