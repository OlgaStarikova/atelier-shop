package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.Color;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ColorRepository extends JpaRepository<Color, Long> {

    /** The whole dictionary with names in one query. */
    @EntityGraph(attributePaths = "translations")
    List<Color> findAllWithTranslationsBy();

    @EntityGraph(attributePaths = "translations")
    Optional<Color> findWithTranslationsById(Long id);

    /** Before deleting: waits for variants being created with this color. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Color c where c.id = :id")
    Optional<Color> findByIdForUpdate(Long id);

    /** Before creating a variant: the color cannot be deleted until it is committed. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select c from Color c where c.id = :id")
    Optional<Color> findByIdForShare(Long id);

    boolean existsByCode(String code);
}
