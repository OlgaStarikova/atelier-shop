package io.github.olgastarikova.ateliershop.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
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
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The shared database also has the sizes of other tests: compare only own codes and the seed. */
@SpringBootTest(properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SizeIntegrationTests {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;
    private static final String CODE_MESSAGE =
            "must be uppercase Latin letters and digits separated by"
            + " underscores, up to 20 characters";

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
    void listIsPublicWithSeededSizesInOrder() throws Exception {
        List<String> seeded = List.of("S", "M", "L", "XL", "ONE_SIZE");

        mockMvc.perform(get("/sizes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(aMapWithSize(2)))
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].code").isString());

        assertThat(codes().stream().filter(seeded::contains)).containsExactlyElementsOf(seeded);
    }

    @Test
    void newSizeTakesItsPlaceBySortOrder() throws Exception {
        long id = create("XS", 5);

        List<String> codes = codes();
        assertThat(codes.indexOf("XS")).isNotNegative().isLessThan(codes.indexOf("S"));

        mockMvc.perform(asAdmin(delete("/sizes/" + id))).andExpect(status().isNoContent());
    }

    @Test
    void sizesWithTheSameSortOrderAreOrderedByCode() throws Exception {
        String prefix = code("");
        // '_' goes after letters and digits, unlike in many database collations
        create(prefix + "X_L", 500);
        create(prefix + "XL2", 500);

        assertThat(codes().stream().filter(code -> code.startsWith(prefix)))
                .containsExactly(prefix + "XL2", prefix + "X_L");
    }

    @Test
    void listIsReadWithOneQuery() throws Exception {
        assertThat(codes()).hasSizeGreaterThanOrEqualTo(3);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/sizes")).andExpect(status().isOk());

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    // === admin CRUD ===

    @Test
    void adminReadsReordersAndDeletes() throws Exception {
        String first = code("A");
        String second = code("B");
        long id = create(first, 600);
        create(second, 601);

        mockMvc.perform(asAdmin(get("/sizes/" + id + "/admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(first))
                .andExpect(jsonPath("$.sortOrder").value(600));
        update(id, first, 602)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sortOrder").value(602));
        assertThat(codes()).containsSubsequence(second, first);

        mockMvc.perform(asAdmin(delete("/sizes/" + id))).andExpect(status().isNoContent());
        assertThat(codes()).doesNotContain(first).contains(second);
    }

    @Test
    void deletedSizeIsGoneAndFreesItsCode() throws Exception {
        String code = code("DEL");
        long id = create(code, 700);
        mockMvc.perform(asAdmin(delete("/sizes/" + id))).andExpect(status().isNoContent());

        mockMvc.perform(get("/sizes"))
                .andExpect(jsonPath("$[?(@.code == '" + code + "')]").value(empty()));
        mockMvc.perform(asAdmin(get("/sizes/" + id + "/admin"))).andExpect(status().isNotFound());
        update(id, code, 700).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(delete("/sizes/" + id))).andExpect(status().isNotFound());

        assertThat(create(code, 700)).isNotEqualTo(id);
    }

    @Test
    void unknownIdIs404() throws Exception {
        mockMvc.perform(asAdmin(get("/sizes/999999/admin")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Size not found: 999999"));
        update(999999, code("X"), 1).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(delete("/sizes/999999"))).andExpect(status().isNotFound());
    }

    // === rules ===

    @Test
    void duplicateCodeIs409() throws Exception {
        String code = code("DUP");
        create(code, 800);

        mockMvc.perform(asAdmin(post("/sizes")).content(request("\"" + code + "\"", 801)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Code is already used by another size: " + code));
    }

    @Test
    void codeCannotBeChanged() throws Exception {
        String code = code("FIX");
        long id = create(code, 900);

        update(id, code("OTHER"), 901)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The code of an existing size cannot be"
                        + " changed (current code: " + code + ")"));

        mockMvc.perform(asAdmin(get("/sizes/" + id + "/admin")))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.sortOrder").value(900));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"xl\"", "\"ONE SIZE\"", "\"ABCDEFGHIJKLMNOPQRSTU\""})
    void invalidCodeIs400(String codeJson) throws Exception {
        expectFieldError(request(codeJson, 1), "code")
                .andExpect(jsonPath("$.errors[0].message").value(CODE_MESSAGE));
    }

    @Test
    void missingOrNegativeSortOrderIs400() throws Exception {
        expectFieldError(request("\"" + code("SORT") + "\"", null), "sortOrder");
        expectFieldError(request("\"" + code("SORT") + "\"", -1), "sortOrder");
    }

    // === access ===

    @Test
    void customerCannotUseAdminEndpoints() throws Exception {
        long id = create(code("ACC"), 1000);
        String userToken = registerAndLogin();
        String body = request("\"" + code("NEW") + "\"", 1);

        mockMvc.perform(withToken(get("/sizes/" + id + "/admin"), userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(post("/sizes"), userToken).content(body))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(withToken(put("/sizes/" + id), userToken).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/sizes/" + id), userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotUseAdminEndpoints() throws Exception {
        long id = create(code("ACC"), 1000);
        String body = request("\"" + code("NEW") + "\"", 1);

        mockMvc.perform(get("/sizes/" + id + "/admin")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/sizes").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/sizes/" + id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/sizes/" + id)).andExpect(status().isUnauthorized());
    }

    // === helpers ===

    private long create(String code, int sortOrder) throws Exception {
        String body = mockMvc.perform(asAdmin(post("/sizes"))
                        .content(request("\"" + code + "\"", sortOrder)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions update(long id, String code, int sortOrder) throws Exception {
        return mockMvc.perform(asAdmin(put("/sizes/" + id))
                .content(request("\"" + code + "\"", sortOrder)));
    }

    /** Exactly one error, for this field. */
    private ResultActions expectFieldError(String body, String field) throws Exception {
        return mockMvc.perform(asAdmin(post("/sizes")).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(field)));
    }

    private List<String> codes() throws Exception {
        String body = mockMvc.perform(get("/sizes"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$[*].code");
    }

    private static String request(String codeJson, Integer sortOrder) {
        return "{\"code\": %s, \"sortOrder\": %s}".formatted(codeJson, sortOrder);
    }

    private static String code(String prefix) {
        return prefix + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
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
