package io.github.olgastarikova.ateliershop.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.io.Serializable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

/**
 * "You may also like" on the page of a product, picked by the admin. One-way. Rows are never
 * changed: the whole list is deleted and inserted again.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "product_recommendations")
public class ProductRecommendation implements Persistable<ProductRecommendation.Id> {

    @EmbeddedId
    private Id id;

    @MapsId("productId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @MapsId("recommendedProductId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recommended_product_id", nullable = false)
    private Product recommendedProduct;

    @Column(nullable = false)
    private int sortOrder;

    public ProductRecommendation(Product product, Product recommendedProduct, int sortOrder) {
        this.id = new Id(product.getId(), recommendedProduct.getId());
        this.product = product;
        this.recommendedProduct = recommendedProduct;
        this.sortOrder = sortOrder;
    }

    /** Only new rows are saved: no select before each insert. */
    @Override
    public boolean isNew() {
        return true;
    }

    @Embeddable
    public record Id(Long productId, Long recommendedProductId) implements Serializable {
    }
}
