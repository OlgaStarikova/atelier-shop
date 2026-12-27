package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.ProductImage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    /** Photos of all given products in display order, in one query. */
    @Query("select i from ProductImage i where i.product.id in :productIds"
            + " order by i.sortOrder, i.id")
    List<ProductImage> findAllOf(Collection<Long> productIds);

    Optional<ProductImage> findByIdAndProductId(Long id, Long productId);

    boolean existsByProductId(Long productId);

    boolean existsByColorId(Long colorId);

    long countByProductId(Long productId);

    /** -1 for a product without photos. */
    @Query("select coalesce(max(i.sortOrder), -1) from ProductImage i"
            + " where i.product.id = :productId")
    int findLastSortOrder(Long productId);
}
