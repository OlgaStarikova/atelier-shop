package io.github.olgastarikova.ateliershop.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A row of product_translations; the language is the map key in Product. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ProductTranslation {

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    /** Composition and description of the fabric, e.g. "100% linen". */
    @Column(nullable = false, length = 300)
    private String fabric;

    /** Care instructions, optional. */
    @Column(length = 500)
    private String care;
}
