package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.Size;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SizeRepository extends JpaRepository<Size, Long> {

    /** Before deleting: waits for variants being created with this size. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Size s where s.id = :id")
    Optional<Size> findByIdForUpdate(Long id);

    /** Before creating a variant: the size cannot be deleted until it is committed. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select s from Size s where s.id = :id")
    Optional<Size> findByIdForShare(Long id);

    boolean existsByCode(String code);
}
