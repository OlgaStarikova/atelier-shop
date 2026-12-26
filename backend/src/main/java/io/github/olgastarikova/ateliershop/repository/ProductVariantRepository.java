package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.ProductVariant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    /** Variants of all given products with sizes, colors and color names in one query. */
    @EntityGraph(attributePaths = {"size", "color", "color.translations"})
    List<ProductVariant> findAllByProductIdIn(Collection<Long> productIds);

    @EntityGraph(attributePaths = {"size", "color"})
    Optional<ProductVariant> findByIdAndProductId(Long id, Long productId);

    boolean existsByProductId(Long productId);

    boolean existsBySizeId(Long sizeId);

    boolean existsByColorId(Long colorId);

    boolean existsByProductIdAndSizeIdAndColorId(Long productId, Long sizeId, Long colorId);

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, Long id);
}
