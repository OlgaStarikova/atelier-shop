package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.ProductGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductGroupRepository extends JpaRepository<ProductGroup, Long> {

    /**
     * Waits for the exclusive advisory lock and keeps it until the transaction ends.
     * The function returns void, which JDBC cannot map: hence the cast.
     */
    @Query(value = "select cast(pg_advisory_xact_lock(:key) as text)", nativeQuery = true)
    String lock(long key);
}
