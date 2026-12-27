package io.github.olgastarikova.ateliershop;

import org.springframework.jdbc.core.JdbcTemplate;

/** For tests that are not about photos but need one to publish a product. */
public final class TestPhotos {

    private TestPhotos() {
    }

    /** A row without a file, only if the product has no photos yet. */
    public static void ensurePhoto(JdbcTemplate jdbcTemplate, long productId) {
        jdbcTemplate.update("""
                insert into product_images (product_id, storage_key, sort_order)
                select ?, 'products/' || gen_random_uuid() || '.jpg', 0
                where not exists (select 1 from product_images where product_id = ?)
                """, productId, productId);
    }
}
