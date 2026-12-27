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

    @Test
    void standardSizesAreSeededAndDemoColorsAreNot() {
        assertThat(jdbcTemplate.queryForList(
                "select code from sizes order by sort_order", String.class))
                .containsExactly("S", "M", "L", "XL", "ONE_SIZE");
        assertThat(jdbcTemplate.queryForList("""
                select id from databasechangelog
                where id in ('011-create-sizes', '012-insert-dev-colors')
                """, String.class))
                .containsExactly("011-create-sizes");
    }

    @Test
    void databaseRejectsMalformedColorsAndSizes() {
        String color = "insert into colors (code, hex) values (?, ?)";
        assertThatThrownBy(() -> jdbcTemplate.update(color, "short-hex", "#12345"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_colors_hex");
        assertThatThrownBy(() -> jdbcTemplate.update(color, "lower-hex", "#abcdef"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_colors_hex");
        assertThatThrownBy(() -> jdbcTemplate.update(color, "Emerald", "#046307"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_colors_code");
        assertThatThrownBy(() -> jdbcTemplate.update("insert into sizes (code) values ('xl')"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_sizes_code");
    }

    @Test
    void productGroupMustExist() {
        Long categoryId = jdbcTemplate.queryForObject(
                "insert into categories (slug) values ('fk-group') returning id", Long.class);
        try {
            assertThatThrownBy(() -> jdbcTemplate.update("insert into products"
                    + " (category_id, slug, base_price, group_id) values (?, 'fk-group', 10, 0)",
                    categoryId))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("fk_products_group");
        } finally {
            jdbcTemplate.update("delete from categories where id = ?", categoryId);
        }
    }

    @Test
    void databaseRejectsWrongRecommendations() {
        Long categoryId = jdbcTemplate.queryForObject(
                "insert into categories (slug) values ('ck-recommend') returning id", Long.class);
        String product = "insert into products (category_id, slug, base_price)"
                + " values (?, ?, 10) returning id";
        final Long a = jdbcTemplate.queryForObject(product, Long.class, categoryId, "ck-rec-a");
        final Long b = jdbcTemplate.queryForObject(product, Long.class, categoryId, "ck-rec-b");
        String insert = "insert into product_recommendations"
                + " (product_id, recommended_product_id, sort_order) values (?, ?, 0)";
        try {
            jdbcTemplate.update(insert, a, b);
            assertThatThrownBy(() -> jdbcTemplate.update(insert, a, b))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("pk_product_recommendations");
            assertThatThrownBy(() -> jdbcTemplate.update(insert, a, a))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_product_recommendations_not_self");
            assertThatThrownBy(() -> jdbcTemplate.update(insert, a, 0))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("fk_product_recommendations_recommended");
            assertThatThrownBy(() -> jdbcTemplate.update(insert, 0, a))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("fk_product_recommendations_product");
        } finally {
            jdbcTemplate.update("delete from product_recommendations where product_id = ?", a);
            jdbcTemplate.update("delete from products where category_id = ?", categoryId);
            jdbcTemplate.update("delete from categories where id = ?", categoryId);
        }
    }

    @Test
    void variantsAreUniqueAmongNonDeletedOnesAndStockIsNotNegative() {
        Long categoryId = jdbcTemplate.queryForObject(
                "insert into categories (slug) values ('ck-variants') returning id", Long.class);
        Long productId = jdbcTemplate.queryForObject("insert into products"
                + " (category_id, slug, base_price) values (?, 'ck-variants', 10) returning id",
                Long.class, categoryId);
        Long colorId = jdbcTemplate.queryForObject("insert into colors (code, hex)"
                + " values ('ck-variants', '#000000') returning id", Long.class);
        String insert = """
                insert into product_variants (product_id, size_id, color_id, stock, sku, is_deleted)
                select ?, id, ?, ?, ?, ? from sizes where code = ?
                """;
        try {
            jdbcTemplate.update(insert, productId, colorId, 1, "CK-1", false, "S");
            assertThatThrownBy(() -> jdbcTemplate.update(
                    insert, productId, colorId, -1, null, false, "M"))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_product_variants_stock");
            assertThatThrownBy(() -> jdbcTemplate.update(
                    insert, productId, colorId, 1, null, false, "S"))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ux_product_variants_product_size_color");
            assertThatThrownBy(() -> jdbcTemplate.update(
                    insert, productId, colorId, 1, "CK-1", false, "M"))
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ux_product_variants_sku");
            // a deleted row holds neither the pair nor the SKU; no SKU is not a duplicate
            assertThat(jdbcTemplate.update(
                    insert, productId, colorId, 1, "CK-1", true, "S")).isEqualTo(1);
            assertThat(jdbcTemplate.update(
                    insert, productId, colorId, 1, null, false, "M")).isEqualTo(1);
            assertThat(jdbcTemplate.update(
                    insert, productId, colorId, 1, null, false, "L")).isEqualTo(1);
        } finally {
            jdbcTemplate.update("delete from product_variants where product_id = ?", productId);
            jdbcTemplate.update("delete from products where id = ?", productId);
            jdbcTemplate.update("delete from colors where id = ?", colorId);
            jdbcTemplate.update("delete from categories where id = ?", categoryId);
        }
    }

}
