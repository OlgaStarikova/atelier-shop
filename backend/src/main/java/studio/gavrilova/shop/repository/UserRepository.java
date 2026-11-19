package studio.gavrilova.shop.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import studio.gavrilova.shop.model.User;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Used for login: roles are loaded in the same query (they are LAZY). */
    @EntityGraph(attributePaths = "roles")
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
