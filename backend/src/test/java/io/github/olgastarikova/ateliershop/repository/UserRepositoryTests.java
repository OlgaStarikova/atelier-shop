package io.github.olgastarikova.ateliershop.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import io.github.olgastarikova.ateliershop.model.Role.RoleName;
import io.github.olgastarikova.ateliershop.model.User;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class UserRepositoryTests {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void rolesAreSeededByMigration() {
        assertThat(roleRepository.findByName(RoleName.USER)).isPresent();
        assertThat(roleRepository.findByName(RoleName.ADMIN)).isPresent();
    }

    @Test
    void savedUserIsFoundByEmailWithRolesAndTimestamps() {
        userRepository.save(newUser("anna@example.com", RoleName.USER, RoleName.ADMIN));
        entityManager.flush();
        entityManager.clear();

        User found = userRepository.findByEmail("anna@example.com").orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isNotNull();
        assertThat(Hibernate.isInitialized(found.getRoles())).isTrue();
        assertThat(found.getAuthorities())
                .extracting("authority")
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN");
        assertThat(userRepository.existsByEmail("anna@example.com")).isTrue();
        assertThat(userRepository.existsByEmail("nobody@example.com")).isFalse();
    }

    @Test
    void severalUsersCanShareTheSameRole() {
        userRepository.save(newUser("first@example.com", RoleName.USER));
        userRepository.save(newUser("second@example.com", RoleName.USER));

        entityManager.flush();

        assertThat(userRepository.count()).isEqualTo(2);
    }

    @Test
    void duplicateActiveEmailIsRejected() {
        userRepository.save(newUser("same@example.com", RoleName.USER));
        entityManager.flush();

        User duplicate = newUser("same@example.com", RoleName.USER);

        // IDENTITY ids: Hibernate inserts right on save(), not on flush()
        assertThatThrownBy(() -> {
            userRepository.save(duplicate);
            entityManager.flush();
        }).hasStackTraceContaining("ux_users_email");
    }

    @Test
    void softDeletedUserIsHiddenAndFreesTheEmail() {
        User user = userRepository.save(newUser("gone@example.com", RoleName.USER));
        entityManager.flush();

        userRepository.delete(user);
        entityManager.flush();
        entityManager.clear();

        assertThat(userRepository.findByEmail("gone@example.com")).isEmpty();
        Boolean deletedInDb = jdbcTemplate.queryForObject(
                "select is_deleted from users where email = 'gone@example.com'", Boolean.class);
        assertThat(deletedInDb).isTrue();

        userRepository.save(newUser("gone@example.com", RoleName.USER));
        entityManager.flush();
    }

    @Test
    void unknownRoleNameIsRejectedByCheckConstraint() {
        assertThatThrownBy(() -> jdbcTemplate.update("insert into roles (name) values ('MANAGER')"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_roles_name");
    }

    private User newUser(String email, RoleName... roleNames) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("{noop}password");
        user.setFirstName("Anna");
        user.setLastName("Berzina");
        user.setRoles(Arrays.stream(roleNames)
                .map(name -> roleRepository.findByName(name).orElseThrow())
                .collect(Collectors.toSet()));
        return user;
    }
}
