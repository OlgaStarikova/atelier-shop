package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import java.util.List;

/** The admin's list of "you may also like"; customers read it through ProductService. */
public interface ProductRecommendationService {

    /**
     * Replaces the whole list, in the given order. 400 for the product itself, a repeated or
     * an unknown product; the saved list then stays as it was.
     */
    ProductAdminDto replace(Long id, List<Long> recommendedIds);
}
