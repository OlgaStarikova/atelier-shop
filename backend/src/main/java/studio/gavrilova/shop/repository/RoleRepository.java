package studio.gavrilova.shop.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import studio.gavrilova.shop.model.Role;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByName(Role.RoleName name);
}
