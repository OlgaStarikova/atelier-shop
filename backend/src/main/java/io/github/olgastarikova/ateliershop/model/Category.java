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
 * A node of the catalog tree (Women → Sport). Products belong to leaf categories only.
 * The tree is small, so the service loads it whole and works with it in memory.
 */
@Entity
@Getter
@Setter
@Table(name = "categories")
@SQLDelete(sql = "UPDATE categories SET is_deleted = true WHERE id = ?")
@SQLRestriction("is_deleted = false")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // null for a root category
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Category parent;

    // uniqueness: partial index ux_categories_slug (only among non-deleted categories)
    @Column(nullable = false, length = 120)
    private String slug;

    @Column(nullable = false)
    private int sortOrder;

    /** Own setting; the effective one also depends on the ancestors (TZ 2.2.6). */
    @Column(nullable = false)
    private boolean madeToOrderAllowed = true;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    /** Language tag → texts. LAZY: load with @EntityGraph where names are needed. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "category_translations",
            joinColumns = @JoinColumn(name = "category_id"))
    @MapKeyColumn(name = "locale", length = 10)
    private Map<String, CategoryTranslation> translations = new HashMap<>();

    public Long getParentId() {
        // the id of a LAZY proxy is known without loading the parent
        return parent == null ? null : parent.getId();
    }
}
