package io.github.olgastarikova.ateliershop.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

/** A standard size; anything else is made to measure and is not in this dictionary. */
@Entity
@Getter
@Setter
@Table(name = "sizes")
@SQLDelete(sql = "UPDATE sizes SET is_deleted = true WHERE id = ?")
@SQLRestriction("is_deleted = false")
public class Size {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // never changes: filter links and the ONE_SIZE label rely on it;
    // uniqueness: partial index ux_sizes_code
    @Column(nullable = false, updatable = false, length = 20)
    private String code;

    @Column(nullable = false)
    private int sortOrder;

    @Column(name = "is_deleted", nullable = false)
    private boolean deleted;
}
