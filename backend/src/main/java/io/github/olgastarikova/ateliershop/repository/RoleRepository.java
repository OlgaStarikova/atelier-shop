package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.Role;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByName(Role.RoleName name);
}
