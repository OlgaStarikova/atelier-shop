package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;

/** Links products that are the same model in different fabrics. */
public interface ProductGroupService {

    /**
     * Links two products and everything already linked to either of them. 400 for an unknown
     * other product or the product itself, 409 if both are in different groups.
     */
    ProductAdminDto link(Long id, Long otherId);

    /** Removes the product from its group; 404 if it is not linked to anything. */
    void unlink(Long id);
}
