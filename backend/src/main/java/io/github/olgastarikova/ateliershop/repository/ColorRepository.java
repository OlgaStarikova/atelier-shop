package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.Color;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ColorRepository extends JpaRepository<Color, Long> {

    /** The whole dictionary with names in one query. */
    @EntityGraph(attributePaths = "translations")
    List<Color> findAllWithTranslationsBy();

    @EntityGraph(attributePaths = "translations")
    Optional<Color> findWithTranslationsById(Long id);

    boolean existsByCode(String code);
}
