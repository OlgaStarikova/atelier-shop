package io.github.olgastarikova.ateliershop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class LiquibaseMigrationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void liquibaseCreatesItsServiceTablesOnStartup() {
        List<String> tables = jdbcTemplate.queryForList("""
                select table_name
                from information_schema.tables
                where table_schema = 'public'
                  and table_name in ('databasechangelog', 'databasechangeloglock')
                """, String.class);

        assertThat(tables)
                .containsExactlyInAnyOrder("databasechangelog", "databasechangeloglock");
    }

    @Test
    void productDayRangesMustBeSetAsAWholePair() {
        Long categoryId = jdbcTemplate.queryForObject(
                "insert into categories (slug) values ('ck-days-test') returning id", Long.class);
        String insert = """
                insert into products (category_id, slug, base_price, made_to_order,
                    production_days_min, production_days_max,
                    custom_production_days_min, custom_production_days_max)
                values (?, ?, 10, ?, ?, ?, ?, ?)
                """;
        try {
            assertThatThrownBy(() -> jdbcTemplate.update(insert,
                    categoryId, "half-a", false, 5, null, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_products_production_days");
            assertThatThrownBy(() -> jdbcTemplate.update(insert,
                    categoryId, "half-b", false, null, -3, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_products_production_days");
            assertThatThrownBy(() -> jdbcTemplate.update(insert,
                    categoryId, "half-c", false, null, null, 5, null))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_products_custom_production_days");
            assertThatThrownBy(() -> jdbcTemplate.update(insert,
                    categoryId, "reversed", false, 7, 5, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_products_production_days");
            assertThatThrownBy(() -> jdbcTemplate.update(insert,
                    categoryId, "no-days", true, null, null, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_products_made_to_order_days");
            assertThat(jdbcTemplate.update(insert,
                    categoryId, "whole-pair", true, 5, 7, 10, 14)).isEqualTo(1);
        } finally {
            jdbcTemplate.update("delete from products where category_id = ?", categoryId);
            jdbcTemplate.update("delete from categories where id = ?", categoryId);
        }
    }

}
