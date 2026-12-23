package io.github.olgastarikova.ateliershop.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import io.github.olgastarikova.ateliershop.exception.ConstraintViolations;
import io.github.olgastarikova.ateliershop.model.Category;
import io.github.olgastarikova.ateliershop.model.Product;
import java.math.BigDecimal;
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
class ProductRepositoryTests {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void duplicateSlugIsReportedAsTheSlugIndex() {
        Long categoryId = insertCategory();
        jdbcTemplate.update(
                "insert into products (category_id, slug, base_price) values (?, 'taken', 10)",
                categoryId);

        DataIntegrityViolationException e = catchThrowableOfType(
                DataIntegrityViolationException.class,
                () -> productRepository.saveAndFlush(product(categoryId, "taken")));

        assertThat(ConstraintViolations.isViolated(e, "ux_products_slug")).isTrue();
    }

    @Test
    void missingCategoryIsNotReportedAsTheSlugIndex() {
        DataIntegrityViolationException e = catchThrowableOfType(
                DataIntegrityViolationException.class,
                () -> productRepository.saveAndFlush(product(999_999L, "free-slug")));

        assertThat(ConstraintViolations.isViolated(e, "ux_products_slug")).isFalse();
        assertThat(ConstraintViolations.isViolated(e, "fk_products_category")).isTrue();
    }

    private Long insertCategory() {
        return jdbcTemplate.queryForObject(
                "insert into categories (slug) values ('repo-test') returning id", Long.class);
    }

    private Product product(Long categoryId, String slug) {
        Product product = new Product();
        product.setCategory(
                entityManager.getEntityManager().getReference(Category.class, categoryId));
        product.setSlug(slug);
        product.setBasePrice(new BigDecimal("10.00"));
        return product;
    }

}
