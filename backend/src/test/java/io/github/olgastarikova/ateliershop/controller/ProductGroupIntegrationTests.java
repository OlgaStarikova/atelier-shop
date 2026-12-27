package io.github.olgastarikova.ateliershop.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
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
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.service.ProductGroupService;
import io.github.olgastarikova.ateliershop.service.ProductService;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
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

/** The database is shared by all tests of the context, so every test makes its own data. */
@SpringBootTest(properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductGroupIntegrationTests {

    private static final Runnable NOTHING = () -> { };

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
    private ProductGroupService groupService;

    private String adminToken;
    private long categoryId;

    @BeforeEach
    void logInAsAdminAndCreateCategory() throws Exception {
        adminToken = login("admin@test.local", "admin-password");
        categoryId = category();
    }

    // === linking ===

    @Test
    void twoProductsSeeEachOther() throws Exception {
        long a = product();
        long b = product();
        final Instant updatedA = updatedAt(a);
        final Instant updatedB = updatedAt(b);

        String body = link(a, b).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(a))
                .andExpect(jsonPath("$.otherFabrics[0].id").value(b))
                .andExpect(jsonPath("$.otherFabrics[0].slug").value(slug(b)))
                .andExpect(jsonPath("$.otherFabrics[0].title").value("Dress"))
                .andExpect(jsonPath("$.otherFabrics[0].fabric").value("Linen"))
                .andExpect(jsonPath("$.otherFabrics[0].published").value(false))
                .andReturn().getResponse().getContentAsString();

        Map<String, Object> other = JsonPath.read(body, "$.otherFabrics[0]");
        assertThat(other).containsOnlyKeys("id", "slug", "title", "fabric", "published",
                "imageUrl");
        expectLinked(a, b);
        assertThat(updatedAt(a)).isEqualTo(updatedA);
        assertThat(updatedAt(b)).isEqualTo(updatedB);
    }

    @Test
    void newProductJoinsTheGroupFromEitherSide() throws Exception {
        long a = product();
        long b = product();
        long c = product();
        final long d = product();
        link(a, b).andExpect(status().isOk());

        link(c, b).andExpect(status().isOk());
        link(a, d).andExpect(status().isOk());

        expectLinked(a, b, c, d);
    }

    @Test
    void linkingAgainChangesNothing() throws Exception {
        long a = product();
        long b = product();
        link(a, b).andExpect(status().isOk());
        final Long group = groupId(a);

        link(a, b).andExpect(status().isOk());
        link(b, a).andExpect(status().isOk());

        expectLinked(a, b);
        assertThat(groupId(a)).isEqualTo(group);
    }

    @Test
    void differentGroupsAreNotMerged() throws Exception {
        long a = product();
        long b = product();
        long c = product();
        final long d = product();
        link(a, b).andExpect(status().isOk());
        link(c, d).andExpect(status().isOk());

        link(a, c).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cannot link " + slug(a) + " and "
                        + slug(c) + ": each is already linked to other products as the same model."
                        + " If you chose the wrong product, pick another one. If they really are"
                        + " the same model, unlink one of them from its current products first,"
                        + " then link them again"));

        expectLinked(a, b);
        expectLinked(c, d);
    }

    @Test
    void wrongOtherProductIs400() throws Exception {
        long a = product();
        long deleted = product();
        mockMvc.perform(asAdmin(delete("/products/" + deleted))).andExpect(status().isNoContent());

        mockMvc.perform(asAdmin(post("/products/" + a + "/group")).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains("productId")));
        link(a, a).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("A product cannot be linked to itself: " + a));
        for (long id : new long[] {999_999, deleted}) {
            link(a, id).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Product not found: " + id));
        }
    }

    @Test
    void wrongProductInThePathIs404() throws Exception {
        long a = product();
        long deleted = product();
        mockMvc.perform(asAdmin(delete("/products/" + deleted))).andExpect(status().isNoContent());

        for (long id : new long[] {999_999, deleted}) {
            link(id, a).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Product not found: " + id));
            unlink(id).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Product not found: " + id));
        }
        unlink(a).andExpect(status().isNotFound()).andExpect(jsonPath("$.detail")
                .value("The product is not linked to other fabrics: " + a));
    }

    @Test
    void onlyAdminChangesGroups() throws Exception {
        String path = "/products/" + product() + "/group";
        String body = "{\"productId\": " + product() + "}";
        String customer = registerAndLogin();

        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(withToken(post(path), customer).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete(path), customer)).andExpect(status().isForbidden());
    }

    // === leaving ===

    @Test
    void restOfTheGroupStaysLinked() throws Exception {
        long a = product();
        long b = product();
        long c = product();
        link(a, b).andExpect(status().isOk());
        link(b, c).andExpect(status().isOk());
        final List<Instant> updated = List.of(updatedAt(a), updatedAt(b), updatedAt(c));

        unlink(a).andExpect(status().isNoContent());

        expectAlone(a);
        expectLinked(b, c);
        assertThat(List.of(updatedAt(a), updatedAt(b), updatedAt(c))).isEqualTo(updated);
    }

    @Test
    void groupOfOneDisappears() throws Exception {
        long a = product();
        long b = product();
        link(a, b).andExpect(status().isOk());
        final Long group = groupId(a);
        final List<Instant> updated = List.of(updatedAt(a), updatedAt(b));

        unlink(a).andExpect(status().isNoContent());

        expectAlone(a);
        expectAlone(b);
        assertThat(groupExists(group)).isFalse();
        assertThat(List.of(updatedAt(a), updatedAt(b))).isEqualTo(updated);
        long c = product();
        link(b, c).andExpect(status().isOk());
        expectLinked(b, c);
    }

    @Test
    void deletedProductLeavesItsGroup() throws Exception {
        long a = product();
        long b = product();
        long c = product();
        link(a, b).andExpect(status().isOk());
        link(b, c).andExpect(status().isOk());
        final Long group = groupId(a);
        final List<Instant> updated = List.of(updatedAt(b), updatedAt(c));

        mockMvc.perform(asAdmin(delete("/products/" + a))).andExpect(status().isNoContent());
        expectLinked(b, c);
        assertThat(groupId(a)).isNull();
        assertThat(List.of(updatedAt(b), updatedAt(c))).isEqualTo(updated);

        mockMvc.perform(asAdmin(delete("/products/" + b))).andExpect(status().isNoContent());
        expectAlone(c);
        assertThat(groupExists(group)).isFalse();
        assertThat(updatedAt(c)).isEqualTo(updated.get(1));
    }

    @Test
    void editingAndPublicationKeepTheGroup() throws Exception {
        long a = published(1);
        long b = product();
        link(a, b).andExpect(status().isOk());

        mockMvc.perform(asAdmin(put("/products/" + a))
                        .content(request(slug(a), category(), "Silk", null, false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otherFabrics[*].id").value(contains((int) b)));
        expectLinked(a, b);
        mockMvc.perform(asAdmin(post("/products/" + a + "/unpublish"))).andExpect(status().isOk());
        expectLinked(a, b);
        publish(a);
        expectLinked(a, b);
    }

    // === what is shown ===

    @Test
    void cardShowsOtherFabricsInTheRequestLanguage() throws Exception {
        long a = published(1);
        long russian = create("/products",
                request(unique("item"), categoryId, "Silk", "Шёлк", false)
                        .replace("89.00", "149.00"));
        addVariant(russian, 1);
        publish(russian);
        final long englishOnly = published(1);
        link(a, russian).andExpect(status().isOk());
        link(a, englishOnly).andExpect(status().isOk());

        String body = card(a, "ru").andExpect(status().isOk())
                .andExpect(jsonPath("$.otherFabrics[*].id")
                        .value(contains((int) englishOnly, (int) russian)))
                .andExpect(jsonPath("$.otherFabrics[0].title").value("Dress"))
                .andExpect(jsonPath("$.otherFabrics[0].fabric").value("Linen"))
                .andExpect(jsonPath("$.otherFabrics[1].title").value("Платье"))
                .andExpect(jsonPath("$.otherFabrics[1].fabric").value("Шёлк"))
                .andExpect(jsonPath("$.otherFabrics[1].price").value(149.0))
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> other = JsonPath.read(body, "$.otherFabrics[0]");
        assertThat(other).containsOnlyKeys(
                "id", "slug", "title", "fabric", "price", "available", "imageUrl");
        card(a, "en").andExpect(jsonPath("$.otherFabrics[1].fabric").value("Silk"));
    }

    @Test
    void draftIsShownToTheAdminOnly() throws Exception {
        long a = published(1);
        long draft = product();
        addVariant(draft, 1);
        link(a, draft).andExpect(status().isOk());

        adminView(a).andExpect(jsonPath("$.otherFabrics[0].published").value(false));
        card(a, "en").andExpect(jsonPath("$.otherFabrics").value(empty()));

        publish(draft);
        adminView(a).andExpect(jsonPath("$.otherFabrics[0].published").value(true));
        card(a, "en").andExpect(jsonPath("$.otherFabrics[*].id").value(contains((int) draft)));

        mockMvc.perform(asAdmin(post("/products/" + draft + "/unpublish")))
                .andExpect(status().isOk());
        card(a, "en").andExpect(jsonPath("$.otherFabrics").value(empty()));
    }

    @Test
    void customersSeeTheNewestFirstAndTheAdminTheLastCreated() throws Exception {
        long a = published(1);
        long first = product();
        long second = product();
        long third = product();
        // published in another order than created
        for (long id : new long[] {third, first, second}) {
            addVariant(id, 1);
            publish(id);
            link(a, id).andExpect(status().isOk());
        }

        card(a, "en").andExpect(jsonPath("$.otherFabrics[*].id")
                .value(contains((int) second, (int) first, (int) third)));
        adminView(a).andExpect(jsonPath("$.otherFabrics[*].id")
                .value(contains((int) third, (int) second, (int) first)));
    }

    @Test
    void soldOutFabricStaysAndMadeToOrderIsAvailable() throws Exception {
        long a = published(1);
        long soldOut = published(0);
        long madeToOrder = create("/products",
                request(unique("item"), categoryId, "Wool", null, true));
        addVariant(madeToOrder, 0);
        publish(madeToOrder);
        link(a, soldOut).andExpect(status().isOk());
        link(a, madeToOrder).andExpect(status().isOk());

        card(a, "en")
                .andExpect(jsonPath("$.otherFabrics[*].id")
                        .value(contains((int) madeToOrder, (int) soldOut)))
                .andExpect(jsonPath("$.otherFabrics[*].available").value(contains(true, false)));
    }

    @Test
    void productWithoutAGroupHasNoOtherFabrics() throws Exception {
        long a = published(1);

        expectAlone(a);
        card(a, "en").andExpect(jsonPath("$.otherFabrics").value(empty()));
        mockMvc.perform(get("/products").param("size", "1"))
                .andExpect(jsonPath("$.content[0]").value(not(hasKey("otherFabrics"))));
    }

    @Test
    void queryCountDoesNotDependOnTheGroupSize() throws Exception {
        long small = published(1);
        link(small, published(1)).andExpect(status().isOk());
        long big = published(1);
        for (int i = 0; i < 4; i++) {
            link(big, published(1)).andExpect(status().isOk());
        }

        // product, other fabrics, variants and photos of them all, category tree
        assertThat(cardStatements(big)).isEqualTo(cardStatements(small)).isLessThanOrEqualTo(5);
        assertThat(cardStatements(published(1))).isLessThanOrEqualTo(4);
    }

    // === concurrent requests ===

    @Test
    void productIsNotMovedSilentlyToAnotherGroup() throws Exception {
        long a = product();
        long b = product();
        long c = product();
        final long d = product();
        link(c, d).andExpect(status().isOk());

        assertThat(secondWaitsForFirst(() -> groupService.link(a, b), NOTHING,
                () -> groupService.link(c, b))).isInstanceOf(ConflictException.class);

        expectLinked(a, b);
        expectLinked(c, d);
    }

    @Test
    void productDoesNotJoinAGroupThatHasJustDisappeared() throws Exception {
        long a = product();
        long b = product();
        long c = product();
        link(a, b).andExpect(status().isOk());

        assertThat(secondWaitsForFirst(() -> groupService.unlink(a), NOTHING,
                () -> groupService.link(c, b))).isNull();

        expectLinked(b, c);
        expectAlone(a);
    }

    @Test
    void editingDoesNotBringBackARemovedLink() throws Exception {
        long a = product();
        long b = product();
        link(a, b).andExpect(status().isOk());
        ProductRequestDto changed = changedPrice(b);

        assertThat(secondWaitsForFirst(() -> groupService.unlink(a), NOTHING,
                () -> productService.update(b, changed))).isNull();

        adminView(b).andExpect(jsonPath("$.basePrice").value(95.0));
        expectAlone(b);
    }

    @Test
    void groupChangeDoesNotUndoAnEdit() throws Exception {
        long a = product();
        long b = product();
        link(a, b).andExpect(status().isOk());
        ProductRequestDto changed = changedPrice(b);

        assertThat(secondWaitsForFirst(() -> productService.update(b, changed), NOTHING,
                () -> groupService.unlink(a))).isNull();

        adminView(b).andExpect(jsonPath("$.basePrice").value(95.0));
        expectAlone(b);
    }

    @Test
    void productBeingDeletedCannotBeLinked() throws Exception {
        long a = product();
        long c = product();

        assertThat(secondWaitsForFirst(() -> productService.delete(a), NOTHING,
                () -> groupService.link(c, a)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("product.not-found [" + a + "]");
        expectAlone(c);
    }

    @Test
    void deletingAndLinkingDoNotWaitForEachOtherForever() throws Exception {
        long a = product();
        long x = product();
        long y = product();

        // the delete must not hold the row of A while it waits for the group lock
        assertThat(secondWaitsForFirst(() -> groupService.link(x, y),
                () -> groupService.link(x, a),
                () -> productService.delete(a))).isNull();

        expectLinked(x, y);
        mockMvc.perform(asAdmin(get("/products/" + a + "/admin")))
                .andExpect(status().isNotFound());
    }

    /**
     * Runs the first action and keeps its transaction open until the second one, in another
     * thread, waits for a lock; then runs firstContinues and commits. Returns what the second
     * one threw, or null.
     */
    private Throwable secondWaitsForFirst(Runnable first, Runnable firstContinues,
                                          Runnable second) throws Exception {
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
                    firstContinues.run();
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

    private ResultActions link(long id, long otherId) throws Exception {
        return mockMvc.perform(asAdmin(post("/products/" + id + "/group"))
                .content("{\"productId\": " + otherId + "}"));
    }

    private ResultActions unlink(long id) throws Exception {
        return mockMvc.perform(asAdmin(delete("/products/" + id + "/group")));
    }

    /** Each product sees all the others and nothing else; ids go up. */
    private void expectLinked(long... ids) throws Exception {
        for (long id : ids) {
            Integer[] others = Arrays.stream(ids).filter(other -> other != id)
                    .map(other -> -other).sorted().mapToObj(other -> (int) -other)
                    .toArray(Integer[]::new);
            adminView(id).andExpect(jsonPath("$.otherFabrics[*].id").value(contains(others)));
        }
    }

    private void expectAlone(long id) throws Exception {
        adminView(id).andExpect(jsonPath("$.otherFabrics").value(empty()));
        assertThat(groupId(id)).isNull();
    }

    private ResultActions adminView(long id) throws Exception {
        return mockMvc.perform(asAdmin(get("/products/" + id + "/admin")))
                .andExpect(status().isOk());
    }

    private ResultActions card(long id, String lang) throws Exception {
        return mockMvc.perform(get("/products/" + slug(id)).param("lang", lang));
    }

    private long cardStatements(long id) throws Exception {
        String url = "/products/" + slug(id);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mockMvc.perform(get(url)).andExpect(status().isOk());
        return statistics.getPrepareStatementCount();
    }

    private Long groupId(long id) {
        return jdbcTemplate.queryForObject(
                "select group_id from products where id = ?", Long.class, id);
    }

    private boolean groupExists(Long groupId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from product_groups where id = ?", Integer.class, groupId) > 0;
    }

    private Instant updatedAt(long id) {
        return jdbcTemplate.queryForObject("select updated_at from products where id = ?",
                java.sql.Timestamp.class, id).toInstant();
    }

    private String slug(long id) {
        return jdbcTemplate.queryForObject(
                "select slug from products where id = ?", String.class, id);
    }

    private long category() throws Exception {
        return create("/categories", """
                {"slug": "%s", "translations": {"en": {"name": "Category"}}}
                """.formatted(unique("cat")));
    }

    /** A linen draft without variants, 89 EUR, in English only, not made to order. */
    private long product() throws Exception {
        return create("/products", request(unique("item"), categoryId, "Linen", null, false));
    }

    private long published(int stock) throws Exception {
        long id = product();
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

    private static String request(String slug, long categoryId, String fabric,
                                  String ruFabric, boolean madeToOrder) {
        String ru = ruFabric == null ? "" : """
                , "ru": {"title": "Платье", "description": "Свободное", "fabric": "%s"}
                """.formatted(ruFabric);
        return """
                {"categoryId": %d, "slug": "%s", "basePrice": 89.00, "madeToOrder": %s,
                 "productionDaysMin": 7, "productionDaysMax": 14,
                 "translations": {"en": {"title": "Dress", "description": "Loose fit",
                                         "fabric": "%s"}%s}}
                """.formatted(categoryId, slug, madeToOrder, fabric, ru);
    }

    private ProductRequestDto changedPrice(long id) {
        return new ProductRequestDto(categoryId, slug(id), new BigDecimal("95.00"), false,
                null, null, false, null, null, null,
                Map.of("en", new ProductTranslationDto("Dress", "Loose fit", "Linen", null)));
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
