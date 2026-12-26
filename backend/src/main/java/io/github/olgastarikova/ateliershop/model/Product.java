package io.github.olgastarikova.ateliershop.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A model sewn from a particular fabric. The same model in another fabric is another
 * product, linked through the group. Starts as a draft: hidden until the admin publishes it.
 */
@Entity
@Getter
@Setter
@Table(name = "products")
@SQLDelete(sql = "UPDATE products SET is_deleted = true WHERE id = ?")
@SQLRestriction("is_deleted = false")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** A leaf category; names and the made-to-order switch come from the category tree. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    /** The same model in other fabrics; null if there are none. Changed by ProductGroups only. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    private ProductGroup group;

    // uniqueness: partial index ux_products_slug (only among non-deleted products)
    @Column(nullable = false, length = 120)
    private String slug;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal basePrice;

    /** Own setting; effective only if every category up to the root allows it. */
    @Column(nullable = false)
    private boolean madeToOrder;

    private Integer productionDaysMin;

    private Integer productionDaysMax;

    /** Sewing to the customer's measurements; works only when effectively made to order. */
    @Column(nullable = false)
    private boolean customSizeAllowed;

    /** Null: the same as productionDays*. */
    private Integer customProductionDaysMin;

    private Integer customProductionDaysMax;

    /** Added to the base price for custom measurements; null means no surcharge. */
    @Column(precision = 10, scale = 2)
    private BigDecimal customSizeSurcharge;

    @Column(name = "is_published", nullable = false)
    private boolean published;

    /** First publication, kept on unpublish: "new arrivals" are sorted by it. */
    private Instant publishedAt;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /** Language tag → texts. LAZY: load with @EntityGraph where texts are needed. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "product_translations",
            joinColumns = @JoinColumn(name = "product_id"))
    @MapKeyColumn(name = "locale", length = 10)
    private Map<String, ProductTranslation> translations = new HashMap<>();

    public Long getCategoryId() {
        // the id of a LAZY proxy is known without loading the category
        return category == null ? null : category.getId();
    }
}
