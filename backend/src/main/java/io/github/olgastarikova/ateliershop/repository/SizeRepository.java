package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.Size;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SizeRepository extends JpaRepository<Size, Long> {

    boolean existsByCode(String code);
}
