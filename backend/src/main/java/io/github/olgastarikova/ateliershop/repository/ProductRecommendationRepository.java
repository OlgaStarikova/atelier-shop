package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.ProductRecommendation;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * A model is a product without a group or a whole group. Its key is the negative group id or
 * the product id: the two never meet.
 */
public interface ProductRecommendationRepository
        extends JpaRepository<ProductRecommendation, ProductRecommendation.Id> {

    /**
     * Published and with a variant to buy, the same rule as ProductServiceImpl.isAvailable.
     * madeToOrderCategoryIds: categories that allow it together with all their ancestors.
     */
    String SHOWN = """
             p.is_published and not p.is_deleted
             and exists (select 1 from product_variants v
                 where v.product_id = p.id and not v.is_deleted
                 and (v.stock > 0
                     or p.made_to_order and p.category_id in (:madeToOrderCategoryIds)))
            """;

    /** What the admin picked and a customer can buy, in the admin's order. */
    @Query(nativeQuery = true, value = """
            select p.id as "id", coalesce(-p.group_id, p.id) as "model"
            from product_recommendations r
            join products p on p.id = r.recommended_product_id
            where r.product_id = :productId and
            """ + SHOWN + """
            order by r.sort_order
            """)
    List<Candidate> findPicked(Long productId, Collection<Long> madeToOrderCategoryIds);

    /**
     * One product per model: first those of categoryId, then of the other categoryIds, the
     * newest first. A model that has a product in categoryId is shown with that product.
     */
    @Query(nativeQuery = true, value = """
            select id from (
                select distinct on (coalesce(-p.group_id, p.id))
                    p.id, p.published_at, p.category_id = :categoryId as same_category
                from products p
                where p.category_id in (:categoryIds)
                and coalesce(-p.group_id, p.id) not in (:excludedModels) and
            """ + SHOWN + """
                order by coalesce(-p.group_id, p.id),
                    same_category desc, p.published_at desc, p.id desc
            ) models
            order by same_category desc, published_at desc, id desc
            limit :limit
            """)
    List<Long> findFromCategories(Long categoryId, Collection<Long> categoryIds,
                                  Collection<Long> excludedModels,
                                  Collection<Long> madeToOrderCategoryIds, int limit);

    @Modifying(flushAutomatically = true)
    @Query("delete from ProductRecommendation r where r.product.id = :productId")
    void deleteList(Long productId);

    /** The list of the product and its places in the lists of other products. */
    @Modifying(flushAutomatically = true)
    @Query("delete from ProductRecommendation r"
            + " where r.product.id = :productId or r.recommendedProduct.id = :productId")
    void deleteBothWays(Long productId);

    interface Candidate {

        Long getId();

        Long getModel();
    }
}
