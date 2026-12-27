package io.github.olgastarikova.ateliershop.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.olgastarikova.ateliershop.TestPhotos;
import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.util.UUID;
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

/**
 * The database is shared by all tests of the context, so every test uses its own slugs
 * and looks for its own products in a list instead of comparing the whole list.
 */
@SpringBootTest(properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password",
    "app.shop.dispatch-days-min=2",
    "app.shop.dispatch-days-max=4"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductIntegrationTests {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String adminToken;

    @BeforeEach
    void logInAsAdmin() throws Exception {
        adminToken = login("admin@test.local", "admin-password");
    }

    // === public reading ===

    @Test
    void listAndCardArePublicInRequestedLanguageWithFallback() throws Exception {
        long categoryId = leafCategory(true);
        String slug = slug("shirt");
        publish(createProduct(product(slug, categoryId).build()));
        String enOnly = slug("scarf");
        publish(createProduct(product(enOnly, categoryId)
                .translations(texts("Scarf", null)).build()));

        mockMvc.perform(get("/products").param("lang", "ru").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(card(slug) + ".title").value(contains("Рубашка")))
                .andExpect(jsonPath(card(slug) + ".price").value(contains(89.0)))
                // no Russian texts: the English ones
                .andExpect(jsonPath(card(enOnly) + ".title").value(contains("Scarf")));

        mockMvc.perform(get("/products/" + slug).param("lang", "ru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Рубашка"))
                .andExpect(jsonPath("$.description").value("Свободная"))
                .andExpect(jsonPath("$.fabric").value("100% лён"))
                .andExpect(jsonPath("$.care").isEmpty())
                .andExpect(jsonPath("$.price").value(89.0))
                .andExpect(jsonPath("$.breadcrumbs[*].id").value(hasItem((int) categoryId)))
                .andExpect(jsonPath("$.dispatchDays.min").value(2))
                .andExpect(jsonPath("$.dispatchDays.max").value(4));
        mockMvc.perform(get("/products/" + slug).header(HttpHeaders.ACCEPT_LANGUAGE, "de"))
                .andExpect(jsonPath("$.title").value("Shirt"));
    }

    @Test
    void cardShowsBreadcrumbsFromTheRoot() throws Exception {
        String root = slug("women");
        long rootId = createCategory(root, null, true);
        String leaf = slug("shirts");
        long leafId = createCategory(leaf, rootId, true);
        String slug = slug("shirt");
        publish(createProduct(product(slug, leafId).build()));

        mockMvc.perform(get("/products/" + slug).param("lang", "ru"))
                .andExpect(jsonPath("$.breadcrumbs[*].slug").value(contains(root, leaf)))
                .andExpect(jsonPath("$.breadcrumbs[*].name").value(contains("Корень", "Корень")));
    }

    @Test
    void listIsPagedNewestFirst() throws Exception {
        long categoryId = leafCategory(true);
        String older = slug("older");
        publish(createProduct(product(older, categoryId).build()));
        String newer = slug("newer");
        publish(createProduct(product(newer, categoryId).build()));

        mockMvc.perform(get("/products").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].slug").value(contains(newer, older)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2));
        mockMvc.perform(get("/products").param("size", "1").param("page", "1"))
                .andExpect(jsonPath("$.content[*].slug").value(contains(older)));
    }

    @Test
    void defaultPageSizeIs20AndAbove100Is400() throws Exception {
        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20));
        mockMvc.perform(get("/products").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(get("/products").param("page", "-1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tooLargePageNumberIs400() throws Exception {
        mockMvc.perform(get("/products").param("page", "10000").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value(empty()));
        // page * size does not fit into an int
        mockMvc.perform(get("/products").param("page", "200000000"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(get("/products").param("page", "10001"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listQueryCountDoesNotGrowWithPageSize() throws Exception {
        long categoryId = leafCategory(true);
        for (int i = 0; i < 3; i++) {
            publish(createProduct(product(slug("item"), categoryId).build()));
        }

        long onePerPage = statementsFor("1");
        long threePerPage = statementsFor("3");

        // page, count, texts of the page, variants, photos, category tree: no query per product
        assertThat(threePerPage).isEqualTo(onePerPage).isLessThanOrEqualTo(6);
    }

    @Test
    void unknownSlugIs404() throws Exception {
        mockMvc.perform(get("/products/" + slug("missing")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM_JSON));
    }

    // === drafts and publication ===

    @Test
    void draftIsHiddenUntilPublishedAndUnpublishKeepsTheFirstDate() throws Exception {
        long categoryId = leafCategory(true);
        String slug = slug("draft");
        long id = createProduct(product(slug, categoryId).build());
        addVariant(id);
        TestPhotos.ensurePhoto(jdbcTemplate, id);

        mockMvc.perform(asAdmin(get("/products/" + id + "/admin")))
                .andExpect(jsonPath("$.published").value(false))
                .andExpect(jsonPath("$.publishedAt").isEmpty());
        mockMvc.perform(get("/products/" + slug)).andExpect(status().isNotFound());
        mockMvc.perform(get("/products").param("size", "100"))
                .andExpect(jsonPath(card(slug)).value(empty()));

        String published = mockMvc.perform(asAdmin(post("/products/" + id + "/publish")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(true))
                .andReturn().getResponse().getContentAsString();
        String firstDate = JsonPath.read(published, "$.publishedAt");
        mockMvc.perform(get("/products/" + slug)).andExpect(status().isOk());

        mockMvc.perform(asAdmin(post("/products/" + id + "/unpublish")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(false))
                .andExpect(jsonPath("$.publishedAt").value(firstDate));
        mockMvc.perform(get("/products/" + slug)).andExpect(status().isNotFound());

        // publishing again does not move the product to "new arrivals"
        mockMvc.perform(asAdmin(post("/products/" + id + "/publish")))
                .andExpect(jsonPath("$.publishedAt").value(firstDate));
    }

    @Test
    void publishWithoutDefaultLanguageTextsIs409() throws Exception {
        long id = createProduct(product(slug("no-en"), leafCategory(true)).build());
        // not possible through the API, but happens when the default language is changed
        jdbcTemplate.update(
                "delete from product_translations where product_id = ? and locale = 'en'", id);

        mockMvc.perform(asAdmin(post("/products/" + id + "/publish")))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(asAdmin(get("/products/" + id + "/admin")))
                .andExpect(jsonPath("$.published").value(false))
                .andExpect(jsonPath("$.publishedAt").isEmpty());
    }

    @Test
    void deletedProductIsHiddenAndFreesItsSlug() throws Exception {
        long categoryId = leafCategory(true);
        String slug = slug("gone");
        long id = createProduct(product(slug, categoryId).build());
        publish(id);

        mockMvc.perform(asAdmin(delete("/products/" + id))).andExpect(status().isNoContent());

        mockMvc.perform(get("/products/" + slug)).andExpect(status().isNotFound());
        mockMvc.perform(get("/products").param("size", "100"))
                .andExpect(jsonPath(card(slug)).value(empty()));
        mockMvc.perform(asAdmin(get("/products/" + id + "/admin")))
                .andExpect(status().isNotFound());
        createProduct(product(slug, categoryId).build());
    }

    // === made to order, times and custom measurements ===

    @Test
    void madeToOrderProductShowsProductionDaysAndCustomSize() throws Exception {
        long categoryId = leafCategory(true);
        String slug = slug("coat");
        publish(createProduct(product(slug, categoryId).madeToOrder(7, 14)
                .customSize(20, 30, "25.50").build()));

        mockMvc.perform(get("/products/" + slug))
                .andExpect(jsonPath("$.madeToOrder").value(true))
                .andExpect(jsonPath("$.productionDays.min").value(7))
                .andExpect(jsonPath("$.productionDays.max").value(14))
                .andExpect(jsonPath("$.customSize.allowed").value(true))
                .andExpect(jsonPath("$.customSize.priceFrom").value(114.5))
                .andExpect(jsonPath("$.customSize.productionDays.min").value(20))
                .andExpect(jsonPath("$.customSize.productionDays.max").value(30));
    }

    @Test
    void customSizeWithoutOwnDaysOrSurchargeUsesTheStandardOnes() throws Exception {
        long categoryId = leafCategory(true);
        String slug = slug("dress");
        publish(createProduct(product(slug, categoryId).madeToOrder(7, 14)
                .customSize(null, null, null).build()));

        mockMvc.perform(get("/products/" + slug))
                .andExpect(jsonPath("$.customSize.priceFrom").value(89.0))
                .andExpect(jsonPath("$.customSize.productionDays.min").value(7))
                .andExpect(jsonPath("$.customSize.productionDays.max").value(14));
    }

    @Test
    void inStockProductHasNoProductionDaysAndNoCustomSize() throws Exception {
        long categoryId = leafCategory(true);
        String slug = slug("ready");
        // custom size without made to order is ignored
        publish(createProduct(product(slug, categoryId).customSize(null, null, "10").build()));

        mockMvc.perform(get("/products/" + slug))
                .andExpect(jsonPath("$.madeToOrder").value(false))
                .andExpect(jsonPath("$.productionDays").isEmpty())
                .andExpect(jsonPath("$.customSize.allowed").value(false))
                .andExpect(jsonPath("$.customSize.priceFrom").isEmpty());
    }

    @Test
    void categoryWithMadeToOrderDisabledSwitchesItOffForItsProducts() throws Exception {
        String root = slug("home");
        long rootId = createCategory(root, null, false);
        long leafId = createCategory(slug("bedding"), rootId, true);
        String slug = slug("duvet");
        long id = createProduct(product(slug, leafId).madeToOrder(7, 14)
                .customSize(null, null, null).build());
        publish(id);

        mockMvc.perform(get("/products/" + slug))
                .andExpect(jsonPath("$.madeToOrder").value(false))
                .andExpect(jsonPath("$.productionDays").isEmpty())
                .andExpect(jsonPath("$.customSize.allowed").value(false));
        mockMvc.perform(get("/products").param("size", "100"))
                .andExpect(jsonPath(card(slug) + ".madeToOrder").value(contains(false)));
        mockMvc.perform(asAdmin(get("/products/" + id + "/admin")))
                .andExpect(jsonPath("$.madeToOrder").value(true))
                .andExpect(jsonPath("$.madeToOrderEffective").value(false))
                .andExpect(jsonPath("$.madeToOrderBlockedBy[*].slug").value(contains(root)));
    }

    @Test
    void movingProductToAnotherCategoryChangesEffectiveMadeToOrder() throws Exception {
        long blocked = leafCategory(false);
        long open = leafCategory(true);
        String slug = slug("move");
        ProductBuilder builder = product(slug, blocked).madeToOrder(7, 14);
        long id = createProduct(builder.build());
        publish(id);
        mockMvc.perform(get("/products/" + slug)).andExpect(jsonPath("$.madeToOrder").value(false));

        mockMvc.perform(asAdmin(put("/products/" + id)).content(builder.category(open).build()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value(open))
                .andExpect(jsonPath("$.madeToOrderEffective").value(true))
                .andExpect(jsonPath("$.madeToOrderBlockedBy").value(empty()));
        mockMvc.perform(get("/products/" + slug)).andExpect(jsonPath("$.madeToOrder").value(true));
    }

    // === admin CRUD and access ===

    @Test
    void adminCreatesReadsUpdatesAndDeletes() throws Exception {
        long categoryId = leafCategory(true);
        String slug = slug("blouse");
        String body = mockMvc.perform(asAdmin(post("/products"))
                        .content(product(slug, categoryId).madeToOrder(5, 10).build()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value(slug))
                .andExpect(jsonPath("$.categoryId").value(categoryId))
                .andExpect(jsonPath("$.basePrice").value(89.0))
                .andExpect(jsonPath("$.madeToOrder").value(true))
                .andExpect(jsonPath("$.productionDaysMin").value(5))
                .andExpect(jsonPath("$.translations.ru.title").value("Рубашка"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();

        mockMvc.perform(asAdmin(get("/products/" + id + "/admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.translations.en.fabric").value("100% linen"));

        String renamed = slug("silk-blouse");
        mockMvc.perform(asAdmin(put("/products/" + id)).content(product(renamed, categoryId)
                        .price("120.00").translations(texts("Silk blouse", null)).build()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value(renamed))
                .andExpect(jsonPath("$.basePrice").value(120.0))
                .andExpect(jsonPath("$.madeToOrder").value(false))
                .andExpect(jsonPath("$.translations.en.title").value("Silk blouse"))
                // PUT replaces: the Russian texts are gone
                .andExpect(jsonPath("$.translations").value(not(hasKey("ru"))));

        mockMvc.perform(asAdmin(delete("/products/" + id))).andExpect(status().isNoContent());
    }

    @Test
    void unknownIdIs404() throws Exception {
        long categoryId = leafCategory(true);
        mockMvc.perform(asAdmin(get("/products/999999/admin"))).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(put("/products/999999"))
                        .content(product(slug("x"), categoryId).build()))
                .andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(delete("/products/999999"))).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(post("/products/999999/publish"))).andExpect(status().isNotFound());
    }

    @Test
    void customerCannotChangeProducts() throws Exception {
        long categoryId = leafCategory(true);
        long id = createProduct(product(slug("own"), categoryId).build());
        String token = registerAndLogin();
        String body = product(slug("other"), categoryId).build();

        mockMvc.perform(withToken(post("/products"), token).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(put("/products/" + id), token).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/products/" + id), token))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(post("/products/" + id + "/publish"), token))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/products/" + id + "/admin"), token))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotChangeProductsOrSeeAdminView() throws Exception {
        long categoryId = leafCategory(true);
        long id = createProduct(product(slug("own"), categoryId).build());

        mockMvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON)
                        .content(product(slug("other"), categoryId).build()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/products/" + id + "/publish"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/products/" + id + "/admin"))
                .andExpect(status().isUnauthorized());
    }

    // === rules (TZ 2.3.8) ===

    @Test
    void productOnlyInLeafCategory() throws Exception {
        long parentId = createCategory(slug("women"), null, true);
        createCategory(slug("sport"), parentId, true);

        mockMvc.perform(asAdmin(post("/products")).content(product(slug("x"), parentId).build()))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(PROBLEM_JSON));
    }

    @Test
    void categoryWithProductsGetsNoSubcategoryAndCannotBeDeleted() throws Exception {
        long categoryId = leafCategory(true);
        createProduct(product(slug("x"), categoryId).build());

        mockMvc.perform(asAdmin(post("/categories")).content(categoryRequest(
                        slug("child"), categoryId, true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("has products")));
        mockMvc.perform(asAdmin(delete("/categories/" + categoryId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("The category has products: move or delete them first"));
    }

    @Test
    void categoryIsFreeAgainWhenItsProductsAreDeleted() throws Exception {
        long categoryId = leafCategory(true);
        long id = createProduct(product(slug("x"), categoryId).build());
        mockMvc.perform(asAdmin(delete("/products/" + id))).andExpect(status().isNoContent());

        mockMvc.perform(asAdmin(delete("/categories/" + categoryId)))
                .andExpect(status().isNoContent());
    }

    @Test
    void duplicateSlugIs409() throws Exception {
        long categoryId = leafCategory(true);
        String taken = slug("taken");
        createProduct(product(taken, categoryId).build());
        String free = slug("free");
        long other = createProduct(product(free, categoryId).build());

        mockMvc.perform(asAdmin(post("/products")).content(product(taken, categoryId).build()))
                .andExpect(status().isConflict());
        mockMvc.perform(asAdmin(put("/products/" + other))
                        .content(product(taken, categoryId).build()))
                .andExpect(status().isConflict());
        // its own slug is not a conflict
        mockMvc.perform(asAdmin(put("/products/" + other))
                        .content(product(free, categoryId).build()))
                .andExpect(status().isOk());
    }

    @Test
    void invalidRequestsAre400() throws Exception {
        long categoryId = leafCategory(true);
        String slug = slug("bad");

        expectFieldErrors(product(slug, categoryId).price("-1").build(), "basePrice");
        expectFieldErrors(product(slug, categoryId).price("0").build(), "basePrice");
        expectFieldErrors(product(slug, categoryId).madeToOrder(14, 7).build(), "productionDays");
        expectFieldErrors(product(slug, categoryId).madeToOrder(null, null).build(),
                "madeToOrderDays");
        expectFieldErrors(product(slug, categoryId).madeToOrder(7, 14)
                .customSize(30, null, null).build(), "customProductionDays");
        expectFieldErrors(product(slug, categoryId).madeToOrder(7, 14)
                .customSize(null, null, "-5").build(), "customSizeSurcharge");
        expectFieldErrors(product("Bad Slug", categoryId).build(), "slug");
        expectFieldErrors(product(slug, categoryId)
                .translations("{\"ru\": {\"title\": \"Т\", \"description\": \"О\","
                        + " \"fabric\": \"Лён\"}}").build(), "translations");
        expectFieldErrors(product(slug, categoryId)
                .translations("{\"en\": {\"title\": \" \", \"description\": \"D\","
                        + " \"fabric\": \"F\"}}").build(), "translations[en].title");

        mockMvc.perform(asAdmin(post("/products")).content(product(slug, 999999L).build()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Category not found: 999999"));
    }

    // === helpers ===

    private void expectFieldErrors(String body, String field) throws Exception {
        mockMvc.perform(asAdmin(post("/products")).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem(field)));
    }

    private long statementsFor(String pageSize) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mockMvc.perform(get("/products").param("size", pageSize))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(Integer.parseInt(pageSize)));
        return statistics.getPrepareStatementCount();
    }

    private long leafCategory(boolean madeToOrderAllowed) throws Exception {
        return createCategory(slug("cat"), null, madeToOrderAllowed);
    }

    private long createCategory(String slug, Long parentId, boolean madeToOrderAllowed)
            throws Exception {
        String body = mockMvc.perform(asAdmin(post("/categories"))
                        .content(categoryRequest(slug, parentId, madeToOrderAllowed)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private static String categoryRequest(String slug, Long parentId, boolean madeToOrder) {
        return """
                {"slug": "%s", "parentId": %s, "madeToOrderAllowed": %s,
                 "translations": {"en": {"name": "Root"}, "ru": {"name": "Корень"}}}
                """.formatted(slug, parentId, madeToOrder);
    }

    private long createProduct(String body) throws Exception {
        String response = mockMvc.perform(asAdmin(post("/products")).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    /** Out of stock, in a standard size and a color of its own. */
    private void addVariant(long productId) throws Exception {
        String color = mockMvc.perform(asAdmin(post("/colors")).content("""
                        {"code": "%s", "hex": "#046307",
                         "translations": {"en": {"name": "Emerald"}}}
                        """.formatted(slug("color"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long sizeId = jdbcTemplate.queryForObject(
                "select id from sizes where code = 'M' and not is_deleted", Long.class);
        mockMvc.perform(asAdmin(post("/products/" + productId + "/variants")).content(
                        "{\"sizeId\": %d, \"colorId\": %s, \"stock\": 0}"
                                .formatted(sizeId, JsonPath.read(color, "$.id").toString())))
                .andExpect(status().isCreated());
    }

    private ResultActions publish(long id) throws Exception {
        addVariant(id);
        TestPhotos.ensurePhoto(jdbcTemplate, id);
        return mockMvc.perform(asAdmin(post("/products/" + id + "/publish")))
                .andExpect(status().isOk());
    }

    private static ProductBuilder product(String slug, long categoryId) {
        return new ProductBuilder(slug, categoryId);
    }

    /** en and, if given, ru texts; ru without care to check that it is optional. */
    private static String texts(String enTitle, String ruTitle) {
        String en = "\"en\": {\"title\": \"%s\", \"description\": \"Loose fit\","
                .formatted(enTitle) + " \"fabric\": \"100% linen\", \"care\": \"Hand wash\"}";
        if (ruTitle == null) {
            return "{" + en + "}";
        }
        return "{" + en + ", \"ru\": {\"title\": \"%s\", \"description\": \"Свободная\","
                .formatted(ruTitle) + " \"fabric\": \"100% лён\", \"care\": \" \"}}";
    }

    /** JsonPath to a card in the list by slug (the result is a list). */
    private static String card(String slug) {
        return "$.content[?(@.slug == '" + slug + "')]";
    }

    private static String slug(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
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

    /** A valid request by default: in stock, 89.00, en + ru texts. */
    private static final class ProductBuilder {
        private final String slug;
        private long categoryId;
        private String price = "89.00";
        private boolean madeToOrder;
        private Integer daysMin;
        private Integer daysMax;
        private boolean customSize;
        private Integer customMin;
        private Integer customMax;
        private String surcharge;
        private String translations = texts("Shirt", "Рубашка");

        private ProductBuilder(String slug, long categoryId) {
            this.slug = slug;
            this.categoryId = categoryId;
        }

        ProductBuilder category(long id) {
            categoryId = id;
            return this;
        }

        ProductBuilder price(String value) {
            price = value;
            return this;
        }

        ProductBuilder madeToOrder(Integer min, Integer max) {
            madeToOrder = true;
            daysMin = min;
            daysMax = max;
            return this;
        }

        ProductBuilder customSize(Integer min, Integer max, String extra) {
            customSize = true;
            customMin = min;
            customMax = max;
            surcharge = extra;
            return this;
        }

        ProductBuilder translations(String json) {
            translations = json;
            return this;
        }

        String build() {
            return """
                    {"categoryId": %d, "slug": "%s", "basePrice": %s,
                     "madeToOrder": %s, "productionDaysMin": %s, "productionDaysMax": %s,
                     "customSizeAllowed": %s, "customProductionDaysMin": %s,
                     "customProductionDaysMax": %s, "customSizeSurcharge": %s,
                     "translations": %s}
                    """.formatted(categoryId, slug, price, madeToOrder, daysMin, daysMax,
                    customSize, customMin, customMax, surcharge, translations);
        }
    }
}
