package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.PageDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductCardDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductRequestDto;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface ProductService {

    /** Published products, newest first, in the request language. Filters come in TZ 2.9. */
    PageDto<ProductCardDto> getPage(Pageable pageable);

    /** A published product page; 404 for a draft, a deleted or an unknown product. */
    ProductDto getBySlug(String slug);

    /** The newest published models, one product each; sold out ones too. */
    List<ProductCardDto> getNew(int limit);

    /**
     * "You may also like": the admin's list, then the same category, then its siblings; only
     * what can be bought, one product per model. 404 as in {@link #getBySlug}.
     */
    List<ProductCardDto> getRecommendations(String slug, int limit);

    ProductAdminDto getForAdmin(Long id);

    /**
     * A new draft. 400 for an unknown category, 409 for a category with subcategories
     * or a taken slug.
     */
    ProductAdminDto create(ProductRequestDto request);

    /** Full replacement, the same rules as create. Publication state is not changed. */
    ProductAdminDto update(Long id, ProductRequestDto request);

    /** Soft delete, together with the variants; the product leaves its group. */
    void delete(Long id);

    /** Shows the product; sets the first publication date once. 409 if it is not ready. */
    ProductAdminDto publish(Long id);

    /** Hides the product; the first publication date stays. */
    ProductAdminDto unpublish(Long id);
}
