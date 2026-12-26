package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.Product;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<Product, Long> {

    /**
     * A page of published products without their texts: fetching a collection together
     * with a page would make Hibernate paginate in memory. Texts come from
     * {@link #findAllWithTranslationsByIdIn} in one more query.
     */
    @Query("select p from Product p where p.published = true")
    Page<Product> findPublished(Pageable pageable);

    @EntityGraph(attributePaths = "translations")
    List<Product> findAllWithTranslationsByIdIn(Collection<Long> ids);

    @EntityGraph(attributePaths = "translations")
    Optional<Product> findWithTranslationsBySlugAndPublishedTrue(String slug);

    @EntityGraph(attributePaths = "translations")
    Optional<Product> findWithTranslationsById(Long id);

    /** For every write to a product or its variants: they go one after another. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findByIdForUpdate(Long id);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    /** Derived "existsByCategoryId" would pick Product.getCategoryId(), not the relation. */
    @Query("select count(p) > 0 from Product p where p.category.id = :categoryId")
    boolean existsInCategory(Long categoryId);
}
