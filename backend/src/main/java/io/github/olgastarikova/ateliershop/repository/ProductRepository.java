package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductGroup;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

    Optional<Product> findBySlugAndPublishedTrue(String slug);

    @EntityGraph(attributePaths = "translations")
    Optional<Product> findWithTranslationsBySlugAndPublishedTrue(String slug);

    @EntityGraph(attributePaths = "translations")
    Optional<Product> findWithTranslationsById(Long id);

    /** For every write to a product or its variants: they go one after another. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findByIdForUpdate(Long id);

    /** The same lock for several products, always in the order of their ids. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id in :ids order by p.id")
    List<Product> findAllByIdForUpdate(Collection<Long> ids);

    /** Empty for a product without a group and for an unknown product. */
    @Query("select p.group.id from Product p where p.id = :id and p.group is not null")
    Optional<Long> findGroupId(Long id);

    @Query("select p.id from Product p where p.group.id = :groupId")
    List<Long> findIdsInGroup(Long groupId);

    /** Writes group_id alone: the rest of the row and updated_at stay as they are. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Product p set p.group = :group where p.id in :ids")
    void setGroup(ProductGroup group, Collection<Long> ids);

    /** Other published products of the group, newest first. */
    @EntityGraph(attributePaths = "translations")
    @Query("select p from Product p where p.group.id = :groupId and p.id <> :id"
            + " and p.published = true order by p.publishedAt desc, p.id desc")
    List<Product> findOthersPublishedInGroup(Long groupId, Long id);

    /** Other products of the group for the admin: drafts too. */
    @EntityGraph(attributePaths = "translations")
    @Query("select p from Product p where p.group.id = :groupId and p.id <> :id"
            + " order by p.id desc")
    List<Product> findOthersInGroup(Long groupId, Long id);

    /**
     * The newest published products, one per model: a model is a product without a group or
     * a whole group (its key is the negative group id, so it never equals a product id).
     */
    @Query(nativeQuery = true, value = """
            select id from (
                select distinct on (coalesce(-group_id, id)) id, published_at
                from products
                where is_published and not is_deleted
                order by coalesce(-group_id, id), published_at desc, id desc
            ) models
            order by published_at desc, id desc
            limit :limit
            """)
    List<Long> findNewestIds(int limit);

    /** What the admin picked for the product, drafts too, in the admin's order. */
    @EntityGraph(attributePaths = "translations")
    @Query("select p from Product p join ProductRecommendation r on r.recommendedProduct = p"
            + " where r.product.id = :id order by r.sortOrder")
    List<Product> findRecommendedFor(Long id);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    /** Derived "existsByCategoryId" would pick Product.getCategoryId(), not the relation. */
    @Query("select count(p) > 0 from Product p where p.category.id = :categoryId")
    boolean existsInCategory(Long categoryId);
}
