package io.github.olgastarikova.ateliershop.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The database is shared by all tests of the context, so every test uses its own slugs
 * and looks for its own nodes in the tree instead of comparing the whole tree.
 */
@SpringBootTest(properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CategoryIntegrationTests {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private String adminToken;

    @BeforeEach
    void logInAsAdmin() throws Exception {
        adminToken = login("admin@test.local", "admin-password");
    }

    // === public reading ===

    @Test
    void treeIsPublicNestedAndOrdered() throws Exception {
        String root = slug("women");
        long rootId = create(root, null, 0, true, names("Women", "Женщинам"));
        String second = slug("sport");
        String first = slug("classic");
        create(second, rootId, 1, true, names("Sport", "Спорт"));
        create(first, rootId, 0, true, names("Classic", "Классика"));

        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(node(root) + ".name").value(contains("Women")))
                .andExpect(jsonPath(node(root) + ".children[*].slug")
                        .value(contains(first, second)))
                // the result of a filter is a list: one node, whose children list is empty
                .andExpect(jsonPath(node(root) + ".children[0].children")
                        .value(contains(empty())));
    }

    @Test
    void siblingsWithTheSameSortOrderAreOrderedByName() throws Exception {
        String root = slug("home");
        long rootId = create(root, null, 0, true, names("Home", "Дом"));
        String bedroom = slug("bedroom");
        String kitchen = slug("kitchen");
        create(kitchen, rootId, 0, true, names("Kitchen", "Кухня"));
        create(bedroom, rootId, 0, true, names("Bedroom", "Спальня"));

        mockMvc.perform(get("/categories").param("lang", "ru"))
                .andExpect(jsonPath(node(root) + ".children[*].slug")
                        .value(contains(kitchen, bedroom)));
        mockMvc.perform(get("/categories").param("lang", "en"))
                .andExpect(jsonPath(node(root) + ".children[*].slug")
                        .value(contains(bedroom, kitchen)));
    }

    @Test
    void namesComeInRequestedLanguageWithFallback() throws Exception {
        String root = slug("men");
        long rootId = create(root, null, 0, true, names("Men", "Мужчинам"));
        create(slug("suits"), rootId, 0, true, "{\"en\": {\"name\": \"Suits\"}}");

        mockMvc.perform(get("/categories").param("lang", "ru"))
                .andExpect(jsonPath(node(root) + ".name").value(contains("Мужчинам")))
                // no Russian name: the English one
                .andExpect(jsonPath(node(root) + ".children[0].name").value(contains("Suits")));
        mockMvc.perform(get("/categories").header(HttpHeaders.ACCEPT_LANGUAGE, "ru-RU,ru"))
                .andExpect(jsonPath(node(root) + ".name").value(contains("Мужчинам")));
        mockMvc.perform(get("/categories").header(HttpHeaders.ACCEPT_LANGUAGE, "de"))
                .andExpect(jsonPath(node(root) + ".name").value(contains("Men")));
    }

    @Test
    void categoryPageHasBreadcrumbsAndChildren() throws Exception {
        String root = slug("women");
        long rootId = create(root, null, 0, true, names("Women", "Женщинам"));
        String sport = slug("sport");
        long sportId = create(sport, rootId, 0, true, names("Sport", "Спорт"));
        String running = slug("running");
        create(running, sportId, 0, true, names("Running", "Бег"));

        mockMvc.perform(get("/categories/" + sport).param("lang", "ru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sportId))
                .andExpect(jsonPath("$.name").value("Спорт"))
                .andExpect(jsonPath("$.breadcrumbs[*].slug").value(contains(root, sport)))
                .andExpect(jsonPath("$.breadcrumbs[*].name").value(contains("Женщинам", "Спорт")))
                .andExpect(jsonPath("$.children[*].slug").value(contains(running)));
    }

    @Test
    void unknownSlugIs404() throws Exception {
        mockMvc.perform(get("/categories/" + slug("missing")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM_JSON));
    }

    @Test
    void treeIsReadWithOneQuery() throws Exception {
        long rootId = create(slug("root"), null, 0, true, names("Root", "Корень"));
        create(slug("child"), rootId, 0, true, names("Child", "Ребёнок"));
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/categories")).andExpect(status().isOk());

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    // === made to order ===

    @Test
    void disabledMadeToOrderIsInheritedBySubtree() throws Exception {
        String root = slug("home");
        long rootId = create(root, null, 0, false, names("Home", "Дом"));
        long childId = create(slug("bedding"), rootId, 0, true, names("Bedding", "Постель"));

        mockMvc.perform(get("/categories"))
                .andExpect(jsonPath(node(root) + ".madeToOrderAllowed").value(contains(false)))
                .andExpect(jsonPath(node(root) + ".children[0].madeToOrderAllowed")
                        .value(contains(false)));
        // the child keeps its own setting, it just does not apply
        mockMvc.perform(asAdmin(get("/categories/" + childId + "/admin")))
                .andExpect(jsonPath("$.madeToOrderAllowed").value(true))
                .andExpect(jsonPath("$.madeToOrderEffective").value(false));

        update(rootId, root, null, true, names("Home", "Дом")).andExpect(status().isOk());

        mockMvc.perform(asAdmin(get("/categories/" + childId + "/admin")))
                .andExpect(jsonPath("$.madeToOrderEffective").value(true));
    }

    // === admin CRUD ===

    @Test
    void adminCreatesReadsUpdatesAndDeletes() throws Exception {
        String slug = slug("dresses");
        long id = create(slug, null, 3, true, names("Dresses", "Платья"));

        mockMvc.perform(asAdmin(get("/categories/" + id + "/admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value(slug))
                .andExpect(jsonPath("$.parentId").isEmpty())
                .andExpect(jsonPath("$.sortOrder").value(3))
                .andExpect(jsonPath("$.translations.en.name").value("Dresses"))
                .andExpect(jsonPath("$.translations.ru.name").value("Платья"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        String renamed = slug("evening-dresses");
        update(id, renamed, null, true, "{\"en\": {\"name\": \" Evening dresses \"}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value(renamed))
                .andExpect(jsonPath("$.sortOrder").value(0))
                .andExpect(jsonPath("$.translations.en.name").value("Evening dresses"))
                // not in the request: removed
                .andExpect(jsonPath("$.translations").value(not(hasKey("ru"))));

        mockMvc.perform(asAdmin(delete("/categories/" + id)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/categories/" + renamed)).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(get("/categories/" + id + "/admin")))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletedCategoryFreesItsSlug() throws Exception {
        String slug = slug("sale");
        long id = create(slug, null, 0, true, names("Sale", "Распродажа"));
        mockMvc.perform(asAdmin(delete("/categories/" + id))).andExpect(status().isNoContent());

        create(slug, null, 0, true, names("Sale", "Распродажа"));
    }

    @Test
    void unknownIdIs404() throws Exception {
        mockMvc.perform(asAdmin(delete("/categories/999999"))).andExpect(status().isNotFound());
        update(999999, slug("x"), null, true, names("X", "X")).andExpect(status().isNotFound());
    }

    // === access ===

    @Test
    void customerCannotChangeCategories() throws Exception {
        long id = create(slug("kids"), null, 0, true, names("Kids", "Детям"));
        String userToken = registerAndLogin();
        String body = request(slug("other"), null, 0, true, names("Other", "Другое"));

        mockMvc.perform(withToken(post("/categories"), userToken).content(body))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(withToken(put("/categories/" + id), userToken).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/categories/" + id), userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(get("/categories/" + id + "/admin"), userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotChangeOrSeeAdminView() throws Exception {
        long id = create(slug("kids"), null, 0, true, names("Kids", "Детям"));

        mockMvc.perform(post("/categories").contentType(MediaType.APPLICATION_JSON)
                        .content(request(slug("other"), null, 0, true, names("Other", "Другое"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/categories/" + id)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/categories/" + id + "/admin")).andExpect(status().isUnauthorized());
    }

    // === rules ===

    @Test
    void categoryCannotBeMovedUnderItselfOrItsDescendant() throws Exception {
        String root = slug("women");
        long rootId = create(root, null, 0, true, names("Women", "Женщинам"));
        long childId = create(slug("sport"), rootId, 0, true, names("Sport", "Спорт"));
        long grandchildId = create(slug("yoga"), childId, 0, true, names("Yoga", "Йога"));

        update(rootId, root, grandchildId, true, names("Women", "Женщинам"))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(PROBLEM_JSON));
        update(rootId, root, rootId, true, names("Women", "Женщинам"))
                .andExpect(status().isConflict());
    }

    @Test
    void categoryCanBeMovedToAnotherBranch() throws Exception {
        long women = create(slug("women"), null, 0, true, names("Women", "Женщинам"));
        long men = create(slug("men"), null, 0, true, names("Men", "Мужчинам"));
        String sport = slug("sport");
        long sportId = create(sport, women, 0, true, names("Sport", "Спорт"));

        update(sportId, sport, men, true, names("Sport", "Спорт"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentId").value(men));
    }

    @Test
    void duplicateSlugIs409() throws Exception {
        String taken = slug("taken");
        create(taken, null, 0, true, names("Taken", "Занято"));
        String free = slug("free");
        long otherId = create(free, null, 0, true, names("Free", "Свободно"));

        mockMvc.perform(asAdmin(post("/categories"))
                        .content(request(taken, null, 0, true, names("Copy", "Копия"))))
                .andExpect(status().isConflict());
        update(otherId, taken, null, true, names("Free", "Свободно"))
                .andExpect(status().isConflict());
        // keeping its own slug is fine
        update(otherId, free, null, true, names("Free", "Свободно"))
                .andExpect(status().isOk());
    }

    @Test
    void categoryWithSubcategoriesCannotBeDeleted() throws Exception {
        long rootId = create(slug("women"), null, 0, true, names("Women", "Женщинам"));
        create(slug("sport"), rootId, 0, true, names("Sport", "Спорт"));

        mockMvc.perform(asAdmin(delete("/categories/" + rootId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("The category has subcategories: move or delete them first"));
    }

    @Test
    void invalidRequestsAre400() throws Exception {
        // slug format and default-language name; then an unknown language
        String onlyRussian = "{\"ru\": {\"name\": \"Нет\"}}";
        mockMvc.perform(asAdmin(post("/categories"))
                        .content(request("Bad Slug!", null, 0, true, onlyRussian)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(
                        containsInAnyOrder("slug", "translations")));
        mockMvc.perform(asAdmin(post("/categories")).content(request(slug("de"), null, 0, true,
                        "{\"en\": {\"name\": \"A\"}, \"de\": {\"name\": \"B\"}}")))
                .andExpect(status().isBadRequest());
        // blank name, negative sort order
        mockMvc.perform(asAdmin(post("/categories"))
                        .content(request(slug("blank"), null, -1, true, names(" ", "Имя"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(
                        containsInAnyOrder("translations[en].name",
                                "sortOrder")));
        // unknown parent: 400, not 404 (the URL itself is fine)
        mockMvc.perform(asAdmin(post("/categories"))
                        .content(request(slug("orphan"), 999999L, 0, true, names("O", "O"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Parent category not found: 999999"));
    }

    // === helpers ===

    private long create(String slug, Long parentId, int sortOrder, boolean madeToOrder,
                        String translations) throws Exception {
        String body = mockMvc.perform(asAdmin(post("/categories"))
                        .content(request(slug, parentId, sortOrder, madeToOrder, translations)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions update(long id, String slug, Long parentId, boolean madeToOrder,
                                 String translations) throws Exception {
        return mockMvc.perform(asAdmin(put("/categories/" + id))
                .content(request(slug, parentId, null, madeToOrder, translations)));
    }

    private static String request(String slug, Long parentId, Integer sortOrder,
                                  boolean madeToOrder, String translations) {
        return """
                {"slug": "%s", "parentId": %s, "sortOrder": %s,
                 "madeToOrderAllowed": %s, "translations": %s}
                """.formatted(slug, parentId, sortOrder, madeToOrder, translations);
    }

    private static String names(String en, String ru) {
        return "{\"en\": {\"name\": \"%s\"}, \"ru\": {\"name\": \"%s\"}}".formatted(en, ru);
    }

    /** JsonPath to a node of the tree at any depth, by slug (the result is a list). */
    private static String node(String slug) {
        return "$..[?(@.slug == '" + slug + "')]";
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
}
