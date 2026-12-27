package io.github.olgastarikova.ateliershop.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.olgastarikova.ateliershop.TestPhotos;
import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.service.ProductRecommendationService;
import io.github.olgastarikova.ateliershop.service.ProductService;
import jakarta.persistence.EntityManagerFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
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

/**
 * New arrivals and "you may also like". The database is shared by all tests of the context, so
 * every test makes its own data and hides the products of the others: the lists are global.
 */
@SpringBootTest(properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductRecommendationIntegrationTests {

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
    private ProductRecommendationService recommendationService;

    private String adminToken;
    private long parentId;
    private long categoryId;

    @BeforeEach
    void logInAndHideOtherProducts() throws Exception {
        adminToken = login("admin@test.local", "admin-password");
        jdbcTemplate.update("update products set is_published = false where is_published");
        parentId = category(null);
        categoryId = category(parentId);
    }

    // === new arrivals ===

    @Test
    void newMarkIsInTheListOnThePageAndInNewArrivals() throws Exception {
        long old = published();
        publishedDaysAgo(old, 31);
        final long fresh = published();

        for (String url : new String[] {"/products", "/products/new"}) {
            String cards = url.endsWith("new") ? "$" : "$.content";
            mockMvc.perform(get(url)).andExpect(status().isOk())
                    .andExpect(jsonPath(cards + "[*].id").value(contains((int) fresh, (int) old)))
                    .andExpect(jsonPath(cards + "[*].isNew").value(contains(true, false)));
        }
        mockMvc.perform(get("/products/" + slug(fresh)))
                .andExpect(jsonPath("$.isNew").value(true));
        mockMvc.perform(get("/products/" + slug(old)))
                .andExpect(jsonPath("$.isNew").value(false));
        String body = mockMvc.perform(get("/products/new"))
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> card = JsonPath.read(body, "$[0]");
        assertThat(card).containsOnlyKeys("id", "slug", "title", "price", "madeToOrder",
                "available", "isNew", "imageUrl", "colors");
    }

    @Test
    void newArrivalsShowPublishedProductsNewestFirst() throws Exception {
        long first = published();
        long soldOut = published(categoryId, 0, false);
        long sameTimeA = published();
        long sameTimeB = published();
        publishedDaysAgo(first, 1);
        publishedDaysAgo(soldOut, 5);
        jdbcTemplate.update("update products set published_at = now() - interval '3 days'"
                + " where id in (?, ?)", sameTimeA, sameTimeB);
        product(categoryId, false);
        final long unpublished = published();
        final long deleted = published();
        mockMvc.perform(asAdmin(post("/products/" + unpublished + "/unpublish")))
                .andExpect(status().isOk());
        deleteProduct(deleted);

        expectNew(first, sameTimeB, sameTimeA, soldOut);
        mockMvc.perform(get("/products/new"))
                .andExpect(jsonPath("$[*].available").value(contains(true, true, true, false)));
    }

    @Test
    void newArrivalsShowTheNewestProductOfAModel() throws Exception {
        long a = published();
        long b = published();
        long c = published();
        final long alone = published();
        link(a, b);
        link(b, c);
        publishedDaysAgo(a, 2);
        publishedDaysAgo(b, 1);
        publishedDaysAgo(c, 3);
        publishedDaysAgo(alone, 4);

        expectNew(b, alone);
        mockMvc.perform(asAdmin(post("/products/" + b + "/unpublish"))).andExpect(status().isOk());
        expectNew(a, alone);
    }

    @Test
    void olderModelsFillUpNewArrivals() throws Exception {
        long older = published();
        long oldest = published();
        final long fresh = published();
        publishedDaysAgo(older, 40);
        publishedDaysAgo(oldest, 400);

        expectNew(fresh, older, oldest);
        mockMvc.perform(get("/products/new"))
                .andExpect(jsonPath("$[*].isNew").value(contains(true, false, false)));
    }

    @Test
    void limitIsFrom1To24AndEightByDefault() throws Exception {
        long id = published();
        for (int i = 0; i < 9; i++) {
            published();
        }
        for (String url : List.of("/products/new", recommendationsUrl(id))) {
            mockMvc.perform(get(url).param("limit", "0")).andExpect(status().isBadRequest());
            mockMvc.perform(get(url).param("limit", "25")).andExpect(status().isBadRequest());
            mockMvc.perform(get(url).param("limit", "24")).andExpect(status().isOk());
            mockMvc.perform(get(url)).andExpect(jsonPath("$.length()").value(8));
        }
    }

    @Test
    void slugNewIsReservedForProductsOnly() throws Exception {
        long id = product(categoryId, false);
        String body = request("new", categoryId, false);

        for (MockHttpServletRequestBuilder request : List.of(
                post("/products"), put("/products/" + id))) {
            mockMvc.perform(asAdmin(request).content(body)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(contains("slug")))
                    .andExpect(jsonPath("$.errors[0].message").value(
                            "this address is reserved by the site, choose another one"));
        }
        for (MockHttpServletRequestBuilder request : List.of(
                post("/products"), put("/products/" + id))) {
            mockMvc.perform(asAdmin(request).param("lang", "ru").content(body))
                    .andExpect(jsonPath("$.errors[0].message").value(
                            "этот адрес страницы (slug) занят самим сайтом, выберите другой"));
        }
        mockMvc.perform(asAdmin(post("/products"))
                        .content(request(unique("new"), categoryId, false)))
                .andExpect(status().isCreated());
        long category = create("/categories",
                "{\"slug\": \"new\", \"translations\": {\"en\": {\"name\": \"New\"}}}");
        mockMvc.perform(asAdmin(delete("/categories/" + category)))
                .andExpect(status().isNoContent());
    }

    // === what is recommended ===

    @Test
    void pickedComeFirstThenTheCategoryThenItsSiblings() throws Exception {
        final long page = published();
        final long outside = published(category(null), 1, false);
        long branch = category(parentId);
        final long sibling = published(category(parentId), 1, false);
        final long deepSibling = published(category(branch), 1, false);
        final long sameOld = published();
        final long sameNew = published();
        final long b = published(category(null), 1, false);
        final long c = published();
        save(page, b, c);

        expectRecommended(page, b, c, sameNew, sameOld, deepSibling, sibling);
        mockMvc.perform(get(recommendationsUrl(page)).param("limit", "1"))
                .andExpect(jsonPath("$[*].id").value(contains((int) b)));
        // a root category has no siblings
        long root = category(null);
        long inRoot = published(root, 1, false);
        long neighbor = published(root, 1, false);
        expectRecommended(inRoot, neighbor);
        expectRecommended(outside);
    }

    @Test
    void onlyWhatCanBeBoughtIsRecommended() throws Exception {
        final long page = published();
        final long sameModel = published();
        link(page, sameModel);
        final long draft = product(categoryId, false);
        addVariant(draft, 1);
        final long soldOut = published(categoryId, 0, false);
        final long madeToOrder = published(categoryId, 0, true);
        long blocked = category(parentId);
        jdbcTemplate.update(
                "update categories set made_to_order_allowed = false where id = ?", blocked);
        final long blockedMadeToOrder = published(blocked, 0, true);
        final long deleted = published();
        deleteProduct(deleted);

        expectRecommended(page, madeToOrder);
        save(page, sameModel, draft, soldOut, blockedMadeToOrder, madeToOrder);
        expectRecommended(page, madeToOrder);
    }

    @Test
    void madeToOrderSwitchedOffEverywhereStillWorks() throws Exception {
        final long page = published();
        final long inStock = published();
        published(categoryId, 0, true);
        List<Long> allowed = jdbcTemplate.queryForList(
                "select id from categories where made_to_order_allowed", Long.class);
        jdbcTemplate.update("update categories set made_to_order_allowed = false");
        try {
            expectRecommended(page, inStock);
        } finally {
            allowed.forEach(id -> jdbcTemplate.update(
                    "update categories set made_to_order_allowed = true where id = ?", id));
        }
    }

    @Test
    void modelIsRecommendedOnce() throws Exception {
        final long page = published();
        final long a = published();
        final long b = published();
        link(a, b);

        expectRecommended(page, b);
        save(page, a, b);
        expectRecommended(page, a);
        jdbcTemplate.update("update product_variants set stock = 0 where product_id = ?", a);
        expectRecommended(page, b);
    }

    @Test
    void fabricFromTheSameCategoryWinsOverANewerOneFromASibling() throws Exception {
        final long page = published();
        final long linen = published();
        final long other = published();
        final long silk = published(category(parentId), 1, false);
        link(linen, silk);

        expectRecommended(page, other, linen);
    }

    @Test
    void listBelongsToOneProductAndOneDirection() throws Exception {
        final long a = published();
        final long b = published();
        final long sameModel = published();
        link(a, sameModel);

        save(a, b);

        adminView(b).andExpect(jsonPath("$.recommendations").value(empty()));
        adminView(sameModel).andExpect(jsonPath("$.recommendations").value(empty()));
    }

    @Test
    void emptyBlockAndUnknownProduct() throws Exception {
        long alone = published();
        expectRecommended(alone);
        long deleted = published();
        final String deletedUrl = recommendationsUrl(deleted);
        deleteProduct(deleted);

        for (String url : List.of("/products/nema/recommendations", deletedUrl,
                recommendationsUrl(product(categoryId, false)))) {
            mockMvc.perform(get(url)).andExpect(status().isNotFound());
        }
    }

    @Test
    void cardsAreInTheRequestLanguage() throws Exception {
        final long page = published();
        final long english = published();
        long russian = create("/products", request(unique("item"), categoryId, false)
                .replace("\"translations\": {", "\"translations\": {\"ru\": {\"title\": \"Платье\","
                        + " \"description\": \"Свободное\", \"fabric\": \"Лён\"}, "));
        addVariant(russian, 1);
        publish(russian);
        publishedDaysAgo(page, 1);

        for (String url : List.of("/products/new", recommendationsUrl(page))) {
            mockMvc.perform(get(url).param("lang", "ru"))
                    .andExpect(jsonPath("$[0].id").value(russian))
                    .andExpect(jsonPath("$[0].title").value("Платье"))
                    .andExpect(jsonPath("$[1].id").value(english))
                    .andExpect(jsonPath("$[1].title").value("Dress"));
        }
    }

    // === saving ===

    @Test
    void savedListReplacesThePreviousOne() throws Exception {
        long a = product(categoryId, false);
        long b = published();
        long c = product(categoryId, false);
        final Instant updated = updatedAt(a);

        String body = save(a, c, b)
                .andExpect(jsonPath("$.id").value(a))
                .andExpect(jsonPath("$.recommendations[*].id").value(contains((int) c, (int) b)))
                .andExpect(jsonPath("$.recommendations[*].published")
                        .value(contains(false, true)))
                .andExpect(jsonPath("$.recommendations[1].slug").value(slug(b)))
                .andExpect(jsonPath("$.recommendations[1].title").value("Dress"))
                .andExpect(jsonPath("$.recommendations[1].fabric").value("Linen"))
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> first = JsonPath.read(body, "$.recommendations[0]");
        assertThat(first).containsOnlyKeys("id", "slug", "title", "fabric", "published",
                "imageUrl");

        save(a, b, c);
        expectSaved(a, b, c);
        save(a, b);
        expectSaved(a, b);
        save(a);
        expectSaved(a);
        assertThat(updatedAt(a)).isEqualTo(updated);
    }

    @Test
    void wrongListIs400AndChangesNothing() throws Exception {
        long a = product(categoryId, false);
        long b = product(categoryId, false);
        final long c = product(categoryId, false);
        long deleted = product(categoryId, false);
        deleteProduct(deleted);
        save(a, b);

        String tooMany = "{\"productIds\": ["
                + "1,".repeat(24) + "1]}";
        for (String body : List.of("{}", "{\"productIds\": [null]}", tooMany)) {
            putList(a, body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.length()").value(1));
        }
        putList(a, tooMany).andExpect(jsonPath("$.errors[0].message")
                .value("no more than 24 products"));
        expectRejected(a, "A product cannot be recommended on its own page: " + a, c, c, a);
        expectRejected(a, "The product is in the list twice: " + c, 999_999, c, c);
        expectRejected(a, "Product not found: 999999", c, 999_999, deleted);
        expectRejected(a, "Product not found: " + deleted, c, deleted, 999_999);
        mockMvc.perform(asAdmin(put("/products/" + a + "/recommendations")).param("lang", "ru")
                        .content(list(a)))
                .andExpect(jsonPath("$.detail")
                        .value("Товар нельзя рекомендовать на его же странице: " + a));
        mockMvc.perform(asAdmin(put("/products/" + a + "/recommendations")).param("lang", "ru")
                        .content(list(c, c)))
                .andExpect(jsonPath("$.detail").value("Товар указан в списке дважды: " + c));
        mockMvc.perform(asAdmin(put("/products/" + a + "/recommendations")).param("lang", "ru")
                        .content(tooMany))
                .andExpect(jsonPath("$.errors[0].message").value("не больше 24 товаров"));
        expectSaved(a, b);
    }

    @Test
    void wrongProductInThePathAndWrongRole() throws Exception {
        long a = product(categoryId, false);
        long deleted = product(categoryId, false);
        deleteProduct(deleted);

        for (long id : new long[] {999_999, deleted}) {
            putList(id, list(a)).andExpect(status().isNotFound());
        }
        MockHttpServletRequestBuilder anonymous = put("/products/" + a + "/recommendations")
                .contentType(MediaType.APPLICATION_JSON).content(list());
        mockMvc.perform(anonymous).andExpect(status().isUnauthorized());
        mockMvc.perform(withToken(put("/products/" + a + "/recommendations"),
                registerAndLogin()).content(list())).andExpect(status().isForbidden());
    }

    @Test
    void draftIsSavedAndShownOncePublished() throws Exception {
        long page = published();
        long draft = product(category(null), false);
        addVariant(draft, 1);
        save(page, draft);
        expectRecommended(page);

        publish(draft);

        expectRecommended(page, draft);
    }

    @Test
    void deletedProductLeavesAllLists() throws Exception {
        long a = product(categoryId, false);
        long b = product(categoryId, false);
        long c = product(categoryId, false);
        save(a, b, c);
        save(b, a, c);

        deleteProduct(b);

        expectSaved(a, c);
        assertThat(rowsWith(b)).isZero();
    }

    // === concurrent requests ===

    @Test
    void oppositeListsDoNotBlockEachOtherForever() throws Exception {
        long a = product(categoryId, false);
        long b = product(categoryId, false);

        assertThat(secondWaitsForFirst(() -> recommendationService.replace(a, List.of(b)),
                () -> recommendationService.replace(b, List.of(a)))).isNull();

        expectSaved(a, b);
        expectSaved(b, a);
    }

    @Test
    void productBeingDeletedIsNotSaved() throws Exception {
        long a = product(categoryId, false);
        long b = product(categoryId, false);

        assertThat(secondWaitsForFirst(() -> productService.delete(b),
                () -> recommendationService.replace(a, List.of(b))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("product.not-found [" + b + "]");
        expectSaved(a);
    }

    @Test
    void deletingRemovesAListRowSavedAtTheSameMoment() throws Exception {
        long a = product(categoryId, false);
        long b = product(categoryId, false);

        assertThat(secondWaitsForFirst(() -> recommendationService.replace(a, List.of(b)),
                () -> productService.delete(b))).isNull();

        assertThat(rowsWith(b)).isZero();
    }

    @Test
    void lastSavedListWinsAsAWhole() throws Exception {
        long a = product(categoryId, false);
        long b = product(categoryId, false);
        long c = product(categoryId, false);

        assertThat(secondWaitsForFirst(() -> recommendationService.replace(a, List.of(b)),
                () -> recommendationService.replace(a, List.of(c)))).isNull();

        expectSaved(a, c);
    }

    // === queries ===

    @Test
    void queryCountDoesNotDependOnTheNumberOfCards() throws Exception {
        long page = published();
        link(page, published());
        published();
        published();
        final long few = statements(recommendationsUrl(page), 2);
        final long fewNew = statements("/products/new", 3); // one card for the group
        for (int i = 0; i < 6; i++) {
            published();
        }

        assertThat(statements(recommendationsUrl(page), 8)).isEqualTo(few).isLessThanOrEqualTo(7);
        assertThat(statements("/products/new", 8)).isEqualTo(fewNew).isLessThanOrEqualTo(5);
        save(page, published());
        assertThat(statements(recommendationsUrl(page), 8)).isLessThanOrEqualTo(7);
    }

    /**
     * Runs the first action and keeps its transaction open until the second one, in another
     * thread, waits for a lock; then commits. Returns what the second one threw, or null.
     */
    private Throwable secondWaitsForFirst(Runnable first, Runnable second)
            throws Exception {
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

    private void expectNew(long... ids) throws Exception {
        mockMvc.perform(get("/products/new")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(equalTo(ints(ids))));
    }

    private void expectRecommended(long page, long... ids) throws Exception {
        mockMvc.perform(get(recommendationsUrl(page))).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(equalTo(ints(ids))));
    }

    private void expectSaved(long id, long... ids) throws Exception {
        adminView(id).andExpect(jsonPath("$.recommendations[*].id").value(equalTo(ints(ids))));
    }

    private void expectRejected(long id, String detail, long... ids) throws Exception {
        putList(id, list(ids)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(detail));
    }

    private static List<Integer> ints(long... ids) {
        return Arrays.stream(ids).mapToObj(id -> (int) id).toList();
    }

    private ResultActions save(long id, long... ids) throws Exception {
        return putList(id, list(ids)).andExpect(status().isOk());
    }

    private ResultActions putList(long id, String body) throws Exception {
        return mockMvc.perform(
                asAdmin(put("/products/" + id + "/recommendations")).content(body));
    }

    private static String list(long... ids) {
        return "{\"productIds\": " + Arrays.toString(ids) + "}";
    }

    private String recommendationsUrl(long id) {
        return "/products/" + slug(id) + "/recommendations";
    }

    private ResultActions adminView(long id) throws Exception {
        return mockMvc.perform(asAdmin(get("/products/" + id + "/admin")))
                .andExpect(status().isOk());
    }

    private void link(long id, long otherId) throws Exception {
        mockMvc.perform(asAdmin(post("/products/" + id + "/group"))
                .content("{\"productId\": " + otherId + "}")).andExpect(status().isOk());
    }

    private void deleteProduct(long id) throws Exception {
        mockMvc.perform(asAdmin(delete("/products/" + id))).andExpect(status().isNoContent());
    }

    private void publishedDaysAgo(long id, int days) {
        jdbcTemplate.update("update products set published_at = now() - make_interval(days => ?)"
                + " where id = ?", days, id);
    }

    private int rowsWith(long id) {
        return jdbcTemplate.queryForObject("select count(*) from product_recommendations"
                + " where product_id = ? or recommended_product_id = ?", Integer.class, id, id);
    }

    private long statements(String url, int cards) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mockMvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(cards));
        return statistics.getPrepareStatementCount();
    }

    private Instant updatedAt(long id) {
        return jdbcTemplate.queryForObject("select updated_at from products where id = ?",
                java.sql.Timestamp.class, id).toInstant();
    }

    private String slug(long id) {
        return jdbcTemplate.queryForObject(
                "select slug from products where id = ?", String.class, id);
    }

    private long category(Long parent) throws Exception {
        return create("/categories", """
                {"slug": "%s", "parentId": %s, "translations": {"en": {"name": "Category"}}}
                """.formatted(unique("cat"), parent));
    }

    private long product(long category, boolean madeToOrder) throws Exception {
        return create("/products", request(unique("item"), category, madeToOrder));
    }

    private long published() throws Exception {
        return published(categoryId, 1, false);
    }

    private long published(long category, int stock, boolean madeToOrder) throws Exception {
        long id = product(category, madeToOrder);
        addVariant(id, stock);
        publish(id);
        return id;
    }

    private void addVariant(long productId, int stock) throws Exception {
        long color = create("/colors", """
                {"code": "%s", "hex": "#D8C3A5", "translations": {"en": {"name": "Sand"}}}
                """.formatted(unique("color")));
        Long size = jdbcTemplate.queryForObject(
                "select id from sizes where code = 'M' and not is_deleted", Long.class);
        create("/products/" + productId + "/variants",
                "{\"sizeId\": %d, \"colorId\": %d, \"stock\": %d}".formatted(size, color, stock));
    }

    private void publish(long productId) throws Exception {
        TestPhotos.ensurePhoto(jdbcTemplate, productId);
        mockMvc.perform(asAdmin(post("/products/" + productId + "/publish")))
                .andExpect(status().isOk());
    }

    private static String request(String slug, long categoryId, boolean madeToOrder) {
        return """
                {"categoryId": %d, "slug": "%s", "basePrice": 89.00, "madeToOrder": %s,
                 "productionDaysMin": 7, "productionDaysMax": 14,
                 "translations": {"en": {"title": "Dress", "description": "Loose fit",
                                         "fabric": "Linen"}}}
                """.formatted(categoryId, slug, madeToOrder);
    }

    private long create(String path, String body) throws Exception {
        String response = mockMvc.perform(asAdmin(post(path)).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private static String unique(String prefix) {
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
}
