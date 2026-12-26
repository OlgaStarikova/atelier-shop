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
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

/** A color of the shop's dictionary: named once per language, reused by product variants. */
@Entity
@Getter
@Setter
@Table(name = "colors")
@SQLDelete(sql = "UPDATE colors SET is_deleted = true WHERE id = ?")
@SQLRestriction("is_deleted = false")
public class Color {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // never changes: filter links rely on it; uniqueness: partial index ux_colors_code
    @Column(nullable = false, updatable = false, length = 50)
    private String code;

    /** #RRGGBB in upper case. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 7)
    private String hex;

    @Column(nullable = false)
    private int sortOrder;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;

    /** Language tag → texts. LAZY: load with @EntityGraph where names are needed. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "color_translations",
            joinColumns = @JoinColumn(name = "color_id"))
    @MapKeyColumn(name = "locale", length = 10)
    private Map<String, ColorTranslation> translations = new HashMap<>();
}
