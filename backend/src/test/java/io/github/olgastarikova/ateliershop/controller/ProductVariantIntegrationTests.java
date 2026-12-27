package io.github.olgastarikova.ateliershop.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.olgastarikova.ateliershop.TestPhotos;
import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import io.github.olgastarikova.ateliershop.dto.product.ProductRequestDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductTranslationDto;
import io.github.olgastarikova.ateliershop.dto.product.VariantRequestDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.service.ColorService;
import io.github.olgastarikova.ateliershop.service.ProductService;
import io.github.olgastarikova.ateliershop.service.ProductVariantService;
import io.github.olgastarikova.ateliershop.service.SizeService;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** The database is shared by all tests of the context, so every test makes its own data. */
@SpringBootTest(properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductVariantIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductVariantService variantService;

    @Autowired
    private ColorService colorService;

    @Autowired
    private SizeService sizeService;

    private String adminToken;

    @BeforeEach
    void logInAsAdmin() throws Exception {
        adminToken = login("admin@test.local", "admin-password");
    }

    // === public reading ===

    @Test
    void cardShowsVariantsWithoutStockAndSku() throws Exception {
        Item item = item(false);
        long color = color("sand", 0);
        long small = createVariant(item.id, size("S"), color, 0, sku());
        long medium = createVariant(item.id, size("M"), color, 2, sku());
        publish(item.id);

        String body = mockMvc.perform(get("/products/" + item.slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                // sold out: shown, but cannot be bought
                .andExpect(jsonPath("$.variants[0].id").value(small))
                .andExpect(jsonPath("$.variants[0].available").value(false))
                .andExpect(jsonPath("$.variants[0].inStock").value(false))
                .andExpect(jsonPath("$.variants[1].id").value(medium))
                .andExpect(jsonPath("$.variants[1].sizeId").value(size("M")))
                .andExpect(jsonPath("$.variants[1].colorId").value(color))
                .andExpect(jsonPath("$.variants[1].price").value(89.0))
                .andExpect(jsonPath("$.variants[1].available").value(true))
                .andExpect(jsonPath("$.variants[1].inStock").value(true))
                .andExpect(jsonPath("$.colors[*].id").value(contains((int) color)))
                .andExpect(jsonPath("$.colors[0].hex").value("#D8C3A5"))
                .andExpect(jsonPath("$.sizes[*].code").value(contains("S", "M")))
                .andReturn().getResponse().getContentAsString();

        Map<String, Object> variant = JsonPath.read(body, "$.variants[0]");
        assertThat(variant).containsOnlyKeys(
                "id", "sizeId", "colorId", "price", "available", "inStock");
        assertThat(body).doesNotContain("\"stock\"", "\"sku\"");
    }

    @Test
    void madeToOrderIsAvailableWithoutStockUntilTheCategoryDisablesIt() throws Exception {
        Item item = item(true);
        createVariant(item.id, size("S"), color("sand", 0), 0, null);
        publish(item.id);

        mockMvc.perform(get("/products/" + item.slug))
                .andExpect(jsonPath("$.variants[0].inStock").value(false))
                .andExpect(jsonPath("$.variants[0].available").value(true))
                .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(asAdmin(put("/categories/" + item.categoryId))
                        .content(category(item.categorySlug, false)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/products/" + item.slug))
                .andExpect(jsonPath("$.variants[0].available").value(false))
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void soldOutProductStaysInTheCatalog() throws Exception {
        Item item = item(false);
        long size = size("S");
        long color = color("sand", 0);
        final long variant = createVariant(item.id, size, color, 0, null);
        publish(item.id);

        mockMvc.perform(get("/products").param("size", "100"))
                .andExpect(jsonPath(card(item) + ".available").value(contains(false)))
                .andExpect(jsonPath(card(item) + ".colors[*].id").value(contains((int) color)));
        mockMvc.perform(get("/products/" + item.slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));

        updateVariant(item.id, variant, size, color, 1, null).andExpect(status().isOk());

        mockMvc.perform(get("/products").param("size", "100"))
                .andExpect(jsonPath(card(item) + ".available").value(contains(true)));
        mockMvc.perform(get("/products/" + item.slug))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void colorNamesComeInTheRequestLanguage() throws Exception {
        Item item = item(false);
        createVariant(item.id, size("S"), color("sand", 0), 1, null);
        publish(item.id);

        for (String[] expected : new String[][] {{"ru", "Имя sand"}, {"en", "Name sand"}}) {
            mockMvc.perform(get("/products").param("size", "100").param("lang", expected[0]))
                    .andExpect(jsonPath(card(item) + ".price").value(contains(89.0)))
                    .andExpect(jsonPath(card(item) + ".colors[0].name")
                            .value(contains(expected[1])));
            mockMvc.perform(get("/products/" + item.slug).param("lang", expected[0]))
                    .andExpect(jsonPath("$.colors[0].name").value(expected[1]));
        }
    }

    @Test
    void variantsGoByColorThenBySize() throws Exception {
        Item item = item(false);
        // created last to first: ids must not give the expected order by themselves
        final int third = (int) color("aaa", 2);
        final int second = (int) color("zzz", 1);
        int first = (int) color("aaa", 1);
        final int small = (int) size("S");
        int medium = (int) size("M");
        createVariant(item.id, medium, third, 0, null);
        createVariant(item.id, medium, second, 0, null);
        createVariant(item.id, medium, first, 0, null);
        createVariant(item.id, small, first, 0, null);
        publish(item.id);

        mockMvc.perform(get("/products/" + item.slug))
                .andExpect(jsonPath("$.colors[*].id").value(contains(first, second, third)))
                .andExpect(jsonPath("$.sizes[*].id").value(contains(small, medium)))
                .andExpect(jsonPath("$.variants[*].colorId")
                        .value(contains(first, first, second, third)))
                .andExpect(jsonPath("$.variants[*].sizeId")
                        .value(contains(small, medium, medium, medium)));
        adminView(item.id)
                .andExpect(jsonPath("$.variants[*].colorId")
                        .value(contains(first, first, second, third)))
                .andExpect(jsonPath("$.variants[*].sizeId")
                        .value(contains(small, medium, medium, medium)));
    }

    @Test
    void oldPublishedProductWithoutVariantsIsShownAsUnavailable() throws Exception {
        Item item = item(true);
        // possible only for data older than variants
        jdbcTemplate.update("update products set is_published = true, published_at = now()"
                + " where id = ?", item.id);

        mockMvc.perform(get("/products").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(card(item) + ".available").value(contains(false)))
                .andExpect(jsonPath(card(item) + ".colors").value(contains(empty())));
        mockMvc.perform(get("/products/" + item.slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.colors").value(empty()))
                .andExpect(jsonPath("$.sizes").value(empty()))
                .andExpect(jsonPath("$.variants").value(empty()));
        expectNotReady(item.id);
        adminView(item.id).andExpect(jsonPath("$.published").value(true));
    }

    @Test
    void queryCountDoesNotDependOnProductsAndVariants() throws Exception {
        long[] colors = {color("aaa", 0), color("bbb", 0)};
        for (int i = 0; i < 5; i++) {
            Item item = item(false);
            for (long color : colors) {
                createVariant(item.id, size("S"), color, 1, null);
                createVariant(item.id, size("M"), color, 1, null);
            }
            publish(item.id);
        }
        // page, count, texts, variants, photos, category tree
        assertThat(statements("/products?size=5"))
                .isEqualTo(statements("/products?size=2")).isLessThanOrEqualTo(6);

        Item one = item(false);
        createVariant(one.id, size("S"), colors[0], 1, null);
        publish(one.id);
        Item four = item(false);
        for (long color : colors) {
            createVariant(four.id, size("S"), color, 1, null);
            createVariant(four.id, size("M"), color, 1, null);
        }
        publish(four.id);

        // product with texts, variants, photos, category tree
        assertThat(statements("/products/" + four.slug))
                .isEqualTo(statements("/products/" + one.slug)).isLessThanOrEqualTo(4);
    }

    // === admin writing ===

    @Test
    void adminAddsChangesAndDeletesAVariant() throws Exception {
        Item item = item(false);
        long color = color("sand", 0);
        createVariant(item.id, size("S"), color, 1, null);
        publish(item.id);
        long size = size("M");
        String sku = sku();

        String body = postVariant(item.id, size, color, 4, sku)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sizeId").value(size))
                .andExpect(jsonPath("$.sizeCode").value("M"))
                .andExpect(jsonPath("$.colorId").value(color))
                .andExpect(jsonPath("$.colorCode").value(colorCode(color)))
                .andExpect(jsonPath("$.stock").value(4))
                .andExpect(jsonPath("$.sku").value(sku))
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> fields = JsonPath.read(body, "$");
        assertThat(fields).containsOnlyKeys(
                "id", "sizeId", "sizeCode", "colorId", "colorCode", "stock", "sku");
        long id = id(body);
        adminView(item.id).andExpect(jsonPath(
                "$.variants[?(@.id == " + id + ")].stock").value(contains(4)));

        String newSku = sku();
        updateVariant(item.id, id, size, color, 0, newSku)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(0))
                .andExpect(jsonPath("$.sku").value(newSku));
        // PUT replaces: no SKU in the request clears it
        mockMvc.perform(asAdmin(put("/products/" + item.id + "/variants/" + id)).content(
                        "{\"sizeId\": %d, \"colorId\": %d, \"stock\": 0}"
                                .formatted(size, color)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").isEmpty());

        deleteVariant(item.id, id).andExpect(status().isNoContent());
        adminView(item.id).andExpect(jsonPath("$.variants[*].id").value(not(hasItem((int) id))));
        mockMvc.perform(get("/products/" + item.slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants[*].id").value(not(hasItem((int) id))));
        assertThat(isVariantDeletedInDb(id)).isTrue();
    }

    @Test
    void invalidVariantIs400() throws Exception {
        Item item = item(false);
        long size = size("S");
        long color = color("sand", 0);

        expectFieldError(item.id, "{\"colorId\": %d, \"stock\": 1}".formatted(color), "sizeId");
        expectFieldError(item.id, "{\"sizeId\": %d, \"stock\": 1}".formatted(size), "colorId");
        expectFieldError(item.id,
                "{\"sizeId\": %d, \"colorId\": %d}".formatted(size, color), "stock");
        expectFieldError(item.id, variant(size, color, -1, null), "stock");
        expectFieldError(item.id, variant(size, color, 1, "x".repeat(65)), "sku");
    }

    @Test
    void skuIsStrippedAndBlankMeansNone() throws Exception {
        Item item = item(false);
        long color = color("sand", 0);
        String longest = (sku() + "x".repeat(64)).substring(0, 64);
        String plain = sku();

        postVariant(item.id, size("S"), color, 1, "  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").isEmpty());
        postVariant(item.id, size("M"), color, 1, " " + plain + " ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(plain));
        postVariant(item.id, size("L"), color, 1, " " + longest + " ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(longest));
    }

    @Test
    void unknownOrDeletedSizeAndColorAre400() throws Exception {
        Item item = item(false);
        final long size = size("S");
        long color = color("sand", 0);
        long deletedSize = createSize();
        mockMvc.perform(asAdmin(delete("/sizes/" + deletedSize)))
                .andExpect(status().isNoContent());
        long deletedColor = color("gone", 0);
        mockMvc.perform(asAdmin(delete("/colors/" + deletedColor)))
                .andExpect(status().isNoContent());

        for (long id : new long[] {999_999, deletedSize}) {
            postVariant(item.id, id, color, 1, null).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Size not found: " + id));
        }
        for (long id : new long[] {999_999, deletedColor}) {
            postVariant(item.id, size, id, 1, null).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Color not found: " + id));
        }
    }

    @Test
    void unknownProductOrVariantIs404() throws Exception {
        long size = size("S");
        long color = color("sand", 0);
        Item gone = item(false);
        mockMvc.perform(asAdmin(delete("/products/" + gone.id)))
                .andExpect(status().isNoContent());
        for (long id : new long[] {999_999, gone.id}) {
            postVariant(id, size, color, 1, null).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Product not found: " + id));
        }

        Item item = item(false);
        Item other = item(false);
        long othersVariant = createVariant(other.id, size, color, 5, null);
        long deleted = createVariant(item.id, size, color, 1, null);
        deleteVariant(item.id, deleted).andExpect(status().isNoContent());
        for (long id : new long[] {999_999, deleted, othersVariant}) {
            updateVariant(item.id, id, size, color, 9, null).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Variant not found: " + id));
            deleteVariant(item.id, id).andExpect(status().isNotFound());
        }
        adminView(other.id).andExpect(jsonPath("$.variants[*].stock").value(contains(5)));
    }

    @Test
    void sizeAndColorPairIsUniqueInAProduct() throws Exception {
        Item item = item(false);
        long size = size("S");
        long color = color("sand", 0);
        long first = createVariant(item.id, size, color, 1, null);

        postVariant(item.id, size, color, 1, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The product already has a variant with"
                        + " size S and color " + colorCode(color)));
        createVariant(item(false).id, size, color, 1, null);

        deleteVariant(item.id, first).andExpect(status().isNoContent());
        assertThat(createVariant(item.id, size, color, 1, null)).isNotEqualTo(first);
    }

    @Test
    void skuIsUniqueAcrossProducts() throws Exception {
        long size = size("S");
        long color = color("sand", 0);
        Item owner = item(false);
        String taken = sku();
        long holder = createVariant(owner.id, size, color, 1, taken);
        Item item = item(false);
        long variant = createVariant(item.id, size, color, 1, null);
        String message = "SKU is already used by another variant: " + taken;

        postVariant(item.id, size("M"), color, 1, taken).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(message));
        updateVariant(item.id, variant, size, color, 1, taken).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(message));
        // its own SKU is not a conflict
        updateVariant(owner.id, holder, size, color, 2, taken).andExpect(status().isOk());

        deleteVariant(owner.id, holder).andExpect(status().isNoContent());
        createVariant(item.id, size("M"), color, 1, taken);
    }

    @Test
    void sizeAndColorOfAVariantCannotBeChanged() throws Exception {
        Item item = item(false);
        long size = size("S");
        long color = color("sand", 0);
        String sku = sku();
        long id = createVariant(item.id, size, color, 3, sku);
        String message = "The size and color of an existing variant cannot be changed"
                + " (current: size S, color " + colorCode(color) + ")";

        updateVariant(item.id, id, size("M"), color, 9, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(message));
        updateVariant(item.id, id, size, color("other", 0), 9, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(message));
        adminView(item.id)
                .andExpect(jsonPath("$.variants[0].stock").value(3))
                .andExpect(jsonPath("$.variants[0].sku").value(sku));
    }

    @Test
    void onlyAdminWritesVariants() throws Exception {
        Item item = item(false);
        long size = size("S");
        long color = color("sand", 0);
        String path = "/products/" + item.id + "/variants";
        String onePath = path + "/" + createVariant(item.id, size, color, 1, null);
        String body = variant(size, color, 1, null);
        String customer = registerAndLogin();

        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(onePath).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(onePath)).andExpect(status().isUnauthorized());
        mockMvc.perform(withToken(post(path), customer).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(put(onePath), customer).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete(onePath), customer)).andExpect(status().isForbidden());
    }

    // === publication and deletion ===

    @Test
    void publishNeedsAVariantButNotStock() throws Exception {
        Item item = item(false);
        expectNotReady(item.id);
        long color = color("sand", 0);
        long only = createVariant(item.id, size("S"), color, 1, null);
        deleteVariant(item.id, only).andExpect(status().isNoContent());
        expectNotReady(item.id);
        adminView(item.id).andExpect(jsonPath("$.published").value(false));

        createVariant(item.id, size("S"), color, 0, null);
        publish(item.id);
    }

    @Test
    void deletingTheLastVariantUnpublishesTheProduct() throws Exception {
        Item item = item(false);
        long color = color("sand", 0);
        long first = createVariant(item.id, size("S"), color, 1, null);
        final long second = createVariant(item.id, size("M"), color, 1, null);
        publish(item.id);
        String publishedAt = JsonPath.read(adminView(item.id)
                .andReturn().getResponse().getContentAsString(), "$.publishedAt");

        deleteVariant(item.id, first).andExpect(status().isNoContent());
        adminView(item.id).andExpect(jsonPath("$.published").value(true));

        deleteVariant(item.id, second).andExpect(status().isNoContent());
        adminView(item.id)
                .andExpect(jsonPath("$.published").value(false))
                .andExpect(jsonPath("$.publishedAt").value(publishedAt));
        mockMvc.perform(get("/products/" + item.slug)).andExpect(status().isNotFound());

        createVariant(item.id, size("S"), color, 1, null);
        adminView(item.id).andExpect(jsonPath("$.published").value(false));
    }

    @Test
    void deletedProductTakesItsVariantsAlong() throws Exception {
        Item item = item(false);
        long color = color("sand", 0);
        String sku = sku();
        long first = createVariant(item.id, size("S"), color, 1, sku);
        long second = createVariant(item.id, size("M"), color, 1, null);

        mockMvc.perform(asAdmin(delete("/products/" + item.id)))
                .andExpect(status().isNoContent());

        assertThat(isVariantDeletedInDb(first)).isTrue();
        assertThat(isVariantDeletedInDb(second)).isTrue();
        createVariant(item(false).id, size("S"), color, 1, sku);
    }

    @Test
    void usedColorAndSizeCannotBeDeleted() throws Exception {
        for (boolean deleteProduct : new boolean[] {false, true}) {
            Item draft = item(false);
            long color = color("used", 0);
            long size = createSize();
            final long variant = createVariant(draft.id, size, color, 0, null);

            mockMvc.perform(asAdmin(delete("/colors/" + color))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("The color is used in product variants"
                            + " or photos and cannot be deleted: " + colorCode(color)));
            mockMvc.perform(asAdmin(delete("/sizes/" + size))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("The size is used in product variants"
                            + " and cannot be deleted: " + sizeCode(size)));
            mockMvc.perform(get("/colors"))
                    .andExpect(jsonPath("$[*].id").value(hasItem((int) color)));
            mockMvc.perform(get("/sizes"))
                    .andExpect(jsonPath("$[*].id").value(hasItem((int) size)));

            if (deleteProduct) {
                mockMvc.perform(asAdmin(delete("/products/" + draft.id)))
                        .andExpect(status().isNoContent());
            } else {
                deleteVariant(draft.id, variant).andExpect(status().isNoContent());
            }
            mockMvc.perform(asAdmin(delete("/colors/" + color)))
                    .andExpect(status().isNoContent());
            mockMvc.perform(asAdmin(delete("/sizes/" + size))).andExpect(status().isNoContent());
        }
    }

    // === concurrent requests ===

    @Test
    void colorOrSizeOfAVariantBeingCreatedCannotBeDeleted() throws Exception {
        Item item = item(false);
        long size = createSize();
        long color = color("race", 0);
        Runnable createVariant = () -> variantService.create(
                item.id, new VariantRequestDto(size, color, 1, null));

        assertThat(secondWaitsForFirst(createVariant, () -> colorService.delete(color)))
                .isInstanceOf(ConflictException.class);

        long otherSize = createSize();
        long otherColor = color("race", 0);
        assertThat(secondWaitsForFirst(
                () -> variantService.create(
                        item.id, new VariantRequestDto(otherSize, otherColor, 1, null)),
                () -> sizeService.delete(otherSize)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void variantCannotUseAColorOrSizeBeingDeleted() throws Exception {
        Item item = item(false);
        long size = createSize();
        long color = color("race", 0);
        VariantRequestDto request = new VariantRequestDto(size, color, 1, null);

        assertThat(secondWaitsForFirst(() -> colorService.delete(color),
                () -> variantService.create(item.id, request)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("color.not-found [" + color + "]");
        assertThat(secondWaitsForFirst(() -> sizeService.delete(size),
                () -> variantService.create(item.id, request)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("size.not-found [" + size + "]");
    }

    @Test
    void deletingTheLastTwoVariantsAtOnceUnpublishesTheProduct() throws Exception {
        Item item = item(false);
        long color = color("race", 0);
        long first = createVariant(item.id, size("S"), color, 1, null);
        long second = createVariant(item.id, size("M"), color, 1, null);
        publish(item.id);

        assertThat(secondWaitsForFirst(() -> variantService.delete(item.id, first),
                () -> variantService.delete(item.id, second))).isNull();

        adminView(item.id)
                .andExpect(jsonPath("$.variants").value(empty()))
                .andExpect(jsonPath("$.published").value(false));
    }

    @Test
    void productUpdateDoesNotBringBackThePublicationJustRemoved() throws Exception {
        Item item = item(false);
        long only = createVariant(item.id, size("S"), color("race", 0), 1, null);
        publish(item.id);
        ProductRequestDto changed = new ProductRequestDto(item.categoryId, item.slug,
                new BigDecimal("95.00"), false, null, null, false, null, null, null,
                Map.of("en", new ProductTranslationDto("Shirt", "Loose fit", "Linen", null)));

        assertThat(secondWaitsForFirst(() -> variantService.delete(item.id, only),
                () -> productService.update(item.id, changed))).isNull();

        adminView(item.id)
                .andExpect(jsonPath("$.basePrice").value(95.0))
                .andExpect(jsonPath("$.published").value(false));
    }

    @Test
    void publishFailsWhenTheLastVariantIsBeingDeleted() throws Exception {
        Item item = item(false);
        long only = createVariant(item.id, size("S"), color("race", 0), 1, null);
        publish(item.id);

        assertThat(secondWaitsForFirst(() -> variantService.delete(item.id, only),
                () -> productService.publish(item.id))).isInstanceOf(ConflictException.class);

        adminView(item.id).andExpect(jsonPath("$.published").value(false));
    }

    /**
     * Runs the first action and keeps its transaction open until the second one, in another
     * thread, waits for a lock; then commits. Returns what the second one threw, or null.
     */
    private Throwable secondWaitsForFirst(Runnable first, Runnable second) throws Exception {
        CompletableFuture<Throwable> result = new TransactionTemplate(transactionManager)
                .execute(status -> {
                    first.run();
                    CompletableFuture<Throwable> started = CompletableFuture.supplyAsync(() -> {
                        try {
                            second.run();
                            return null;
                        } catch (RuntimeException e) {
                            return e;
                        }
                    });
                    awaitLockWait(started);
                    return started;
                });
        return result.get(10, TimeUnit.SECONDS);
    }

    private void awaitLockWait(CompletableFuture<Throwable> second) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (jdbcTemplate.queryForObject(
                "select count(*) from pg_locks where not granted", Integer.class) == 0) {
            assertThat(second).as("the second request must wait, not finish").isNotDone();
            assertThat(Instant.now()).as("no lock wait within 10 s").isBefore(deadline);
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }

    // === helpers ===

    private record Item(long id, String slug, long categoryId, String categorySlug) {
    }

    /** A draft in a category of its own, 89 EUR. */
    private Item item(boolean madeToOrder) throws Exception {
        String categorySlug = unique("cat");
        long categoryId = create("/categories", category(categorySlug, true));
        String slug = unique("item");
        long id = create("/products", """
                {"categoryId": %d, "slug": "%s", "basePrice": 89.00, "madeToOrder": %s,
                 "productionDaysMin": 7, "productionDaysMax": 14,
                 "translations": {"en": {"title": "Shirt", "description": "Loose fit",
                                         "fabric": "100%% linen"}}}
                """.formatted(categoryId, slug, madeToOrder));
        return new Item(id, slug, categoryId, categorySlug);
    }

    private static String category(String slug, boolean madeToOrderAllowed) {
        return """
                {"slug": "%s", "madeToOrderAllowed": %s,
                 "translations": {"en": {"name": "Category"}}}
                """.formatted(slug, madeToOrderAllowed);
    }

    private long color(String name, int sortOrder) throws Exception {
        return create("/colors", """
                {"code": "%s", "hex": "#D8C3A5", "sortOrder": %d,
                 "translations": {"en": {"name": "Name %s"}, "ru": {"name": "Имя %s"}}}
                """.formatted(unique(name), sortOrder, name, name));
    }

    private String colorCode(long id) {
        return jdbcTemplate.queryForObject(
                "select code from colors where id = ?", String.class, id);
    }

    /** A size of its own for tests that delete it; the standard ones are shared. */
    private long createSize() throws Exception {
        return create("/sizes", "{\"code\": \"%s\", \"sortOrder\": 900}"
                .formatted(unique("v").replace('-', '_').toUpperCase(Locale.ROOT)));
    }

    private String sizeCode(long id) {
        return jdbcTemplate.queryForObject(
                "select code from sizes where id = ?", String.class, id);
    }

    private long size(String code) {
        return jdbcTemplate.queryForObject(
                "select id from sizes where code = ? and not is_deleted", Long.class, code);
    }

    private static String variant(long sizeId, long colorId, int stock, String sku) {
        return "{\"sizeId\": %d, \"colorId\": %d, \"stock\": %d, \"sku\": %s}"
                .formatted(sizeId, colorId, stock, sku == null ? null : "\"" + sku + "\"");
    }

    private ResultActions postVariant(long productId, long sizeId, long colorId, int stock,
                                      String sku) throws Exception {
        return mockMvc.perform(asAdmin(post("/products/" + productId + "/variants"))
                .content(variant(sizeId, colorId, stock, sku)));
    }

    private long createVariant(long productId, long sizeId, long colorId, int stock,
                               String sku) throws Exception {
        return id(postVariant(productId, sizeId, colorId, stock, sku)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private ResultActions updateVariant(long productId, long id, long sizeId, long colorId,
                                        int stock, String sku) throws Exception {
        return mockMvc.perform(asAdmin(put("/products/" + productId + "/variants/" + id))
                .content(variant(sizeId, colorId, stock, sku)));
    }

    private ResultActions deleteVariant(long productId, long id) throws Exception {
        return mockMvc.perform(asAdmin(delete("/products/" + productId + "/variants/" + id)));
    }

    private boolean isVariantDeletedInDb(long id) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select is_deleted from product_variants where id = ?", Boolean.class, id));
    }

    private void expectFieldError(long productId, String body, String field) throws Exception {
        mockMvc.perform(asAdmin(post("/products/" + productId + "/variants")).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(field)));
    }

    private void expectNotReady(long productId) throws Exception {
        mockMvc.perform(asAdmin(post("/products/" + productId + "/publish")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The product needs at least one variant"
                        + " (size and color) to be published"));
    }

    private void publish(long productId) throws Exception {
        TestPhotos.ensurePhoto(jdbcTemplate, productId);
        mockMvc.perform(asAdmin(post("/products/" + productId + "/publish")))
                .andExpect(status().isOk());
    }

    private ResultActions adminView(long productId) throws Exception {
        return mockMvc.perform(asAdmin(get("/products/" + productId + "/admin")))
                .andExpect(status().isOk());
    }

    /** JsonPath to the product in the list (the result is a list). */
    private static String card(Item item) {
        return "$.content[?(@.slug == '" + item.slug + "')]";
    }

    private long statements(String url) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mockMvc.perform(get(url)).andExpect(status().isOk());
        return statistics.getPrepareStatementCount();
    }

    private long create(String path, String body) throws Exception {
        return id(mockMvc.perform(asAdmin(post(path)).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private static long id(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String sku() {
        return unique("SKU");
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return withToken(request, adminToken);
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request,
                                                           String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private String registerAndLogin() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "secret-password",
                                 "repeatPassword": "secret-password",
                                 "firstName": "Anna", "lastName": "Berzina"}
                                """.formatted(email)))
                .andExpect(status().isCreated());
        return login(email, "secret-password");
    }

    private String login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"%s\"}"
                                .formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }
}
