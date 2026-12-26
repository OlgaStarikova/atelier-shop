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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The database is shared by all tests of the context, so every test uses its own codes. */
@SpringBootTest(properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ColorIntegrationTests {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;
    private static final String CODE_MESSAGE =
            "must be lowercase Latin letters and digits separated by"
            + " hyphens, up to 50 characters";
    private static final String HEX_MESSAGE =
            "must be a color in the #RRGGBB format, e.g. #046307";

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
    void listIsPublicAndHasOnlyThePublicFields() throws Exception {
        String code = code("emerald");
        create(code, "#046307", 0, names("Emerald", "Изумрудный"));

        String body = mockMvc.perform(get("/colors"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> found = JsonPath.read(body, byCode(code));
        assertThat(found).hasSize(1);
        assertThat(found.getFirst()).containsOnlyKeys("id", "code", "hex", "name")
                .containsEntry("hex", "#046307")
                .containsEntry("name", "Emerald");
    }

    @Test
    void nameComesInRequestedLanguageWithFallback() throws Exception {
        String both = code("both");
        String onlyEnglish = code("only-en");
        create(both, "#046307", 0, names("Emerald", "Изумрудный"));
        create(onlyEnglish, "#D8C3A5", 0, "{\"en\": {\"name\": \"Sand\"}}");

        mockMvc.perform(get("/colors").param("lang", "ru"))
                .andExpect(jsonPath(byCode(both) + ".name").value(contains("Изумрудный")))
                .andExpect(jsonPath(byCode(onlyEnglish) + ".name").value(contains("Sand")));
        mockMvc.perform(get("/colors").param("lang", "de"))
                .andExpect(jsonPath(byCode(both) + ".name").value(contains("Emerald")));
        // an unsupported ?lang= gives way to the header, as everywhere in the shop
        mockMvc.perform(get("/colors").param("lang", "de")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "ru"))
                .andExpect(jsonPath(byCode(both) + ".name").value(contains("Изумрудный")));
    }

    @Test
    void colorWithoutDefaultLanguageNameShowsItsCode() throws Exception {
        // the API does not allow it: possible only after the default language is changed
        String code = code("only-ru");
        Long id = jdbcTemplate.queryForObject(
                "insert into colors (code, hex) values (?, '#046307') returning id",
                Long.class, code);
        jdbcTemplate.update("insert into color_translations (color_id, locale, name)"
                + " values (?, 'ru', 'Изумрудный')", id);

        mockMvc.perform(get("/colors").param("lang", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(byCode(code) + ".name").value(contains(code)));
    }

    @Test
    void colorsAreOrderedBySortOrderThenNameThenCode() throws Exception {
        String suffix = code("order");
        create("last-" + suffix, "#000000", 2, names("Aaa", "Ааа"));
        create("kitchen-" + suffix, "#000000", 1, names("Kitchen", "Кухня"));
        create("bedroom-" + suffix, "#000000", 1, names("Bedroom", "Спальня"));
        create("twin-b-" + suffix, "#000000", 0, names("Twin", "Двойник"));
        create("twin-a-" + suffix, "#000000", 0, names("Twin", "Двойник"));

        assertThat(codesEndingWith(suffix, "en")).containsExactly("twin-a-" + suffix,
                "twin-b-" + suffix, "bedroom-" + suffix, "kitchen-" + suffix, "last-" + suffix);
        assertThat(codesEndingWith(suffix, "ru")).containsExactly("twin-a-" + suffix,
                "twin-b-" + suffix, "kitchen-" + suffix, "bedroom-" + suffix, "last-" + suffix);
    }

    @Test
    void listIsReadWithOneQuery() throws Exception {
        for (int i = 0; i < 3; i++) {
            create(code("query"), "#000000", 0, names("Query", "Запрос"));
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/colors")).andExpect(status().isOk());

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    // === admin CRUD ===

    @Test
    void adminCreatesReadsUpdatesAndDeletes() throws Exception {
        String code = code("emerald");
        long id = create(code, "#046307", 3, names("Emerald", "Изумрудный"));

        mockMvc.perform(asAdmin(get("/colors/" + id + "/admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.hex").value("#046307"))
                .andExpect(jsonPath("$.sortOrder").value(3))
                .andExpect(jsonPath("$.translations.en.name").value("Emerald"))
                .andExpect(jsonPath("$.translations.ru.name").value("Изумрудный"));

        update(id, code, "#d8c3a5", null, "{\"en\": {\"name\": \" Sand \"}}")
                .andExpect(status().isOk());
        // read again: what was saved, not only what was answered
        mockMvc.perform(asAdmin(get("/colors/" + id + "/admin")))
                .andExpect(jsonPath("$.hex").value("#D8C3A5"))
                .andExpect(jsonPath("$.sortOrder").value(0))
                .andExpect(jsonPath("$.translations.en.name").value("Sand"))
                .andExpect(jsonPath("$.translations").value(not(hasKey("ru"))));

        mockMvc.perform(asAdmin(delete("/colors/" + id))).andExpect(status().isNoContent());
    }

    @Test
    void hexIsStoredInUpperCaseAndSortOrderDefaultsToZero() throws Exception {
        String code = code("sand");
        mockMvc.perform(asAdmin(post("/colors")).content("""
                        {"code": "%s", "hex": "#d8c3a5", "translations": {"en": {"name": "Sand"}}}
                        """.formatted(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hex").value("#D8C3A5"))
                .andExpect(jsonPath("$.sortOrder").value(0));
        mockMvc.perform(get("/colors"))
                .andExpect(jsonPath(byCode(code) + ".hex").value(contains("#D8C3A5")));
    }

    @Test
    void twoColorsCanShareOneHex() throws Exception {
        create(code("plain"), "#123456", 0, names("Plain", "Однотонный"));
        create(code("print"), "#123456", 0, names("Print", "Принт"));
    }

    @Test
    void deletedColorIsGoneFreesItsCodeAndKeepsItsTexts() throws Exception {
        String code = code("deleted");
        String translations = names("Deleted", "Удалён");
        long id = create(code, "#000000", 0, translations);
        mockMvc.perform(asAdmin(delete("/colors/" + id))).andExpect(status().isNoContent());

        mockMvc.perform(get("/colors")).andExpect(jsonPath(byCode(code)).value(empty()));
        mockMvc.perform(asAdmin(get("/colors/" + id + "/admin")))
                .andExpect(status().isNotFound());
        update(id, code, "#000000", 0, translations).andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(delete("/colors/" + id))).andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from color_translations where color_id = ?", Long.class, id))
                .isEqualTo(2);

        assertThat(create(code, "#000000", 0, translations)).isNotEqualTo(id);
    }

    @Test
    void unknownIdIs404() throws Exception {
        mockMvc.perform(asAdmin(get("/colors/999999/admin")))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Color not found: 999999"));
        update(999999, code("x"), "#000000", 0, names("X", "X"))
                .andExpect(status().isNotFound());
        mockMvc.perform(asAdmin(delete("/colors/999999"))).andExpect(status().isNotFound());
    }

    // === rules ===

    @Test
    void duplicateCodeIs409() throws Exception {
        String code = code("taken");
        create(code, "#000000", 0, names("Taken", "Занято"));

        mockMvc.perform(asAdmin(post("/colors"))
                        .content(request(code, "#FFFFFF", 0, names("Copy", "Копия"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Code is already used by another color: " + code));
    }

    @Test
    void codeCannotBeChanged() throws Exception {
        String code = code("fixed");
        long id = create(code, "#000000", 5, names("Fixed", "Постоянный"));

        update(id, code("other"), "#FFFFFF", 6, names("Other", "Другой"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The code of an existing color cannot be"
                        + " changed (current code: " + code + ")"));

        mockMvc.perform(asAdmin(get("/colors/" + id + "/admin")))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.hex").value("#000000"))
                .andExpect(jsonPath("$.sortOrder").value(5))
                .andExpect(jsonPath("$.translations.en.name").value("Fixed"))
                .andExpect(jsonPath("$.translations.ru.name").value("Постоянный"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\"#FFF\"", "\"046307\"", "\"#GGGGGG\""})
    void invalidHexIs400(String hexJson) throws Exception {
        expectFieldError("""
                {"code": "%s", "hex": %s, "translations": {"en": {"name": "A"}}}
                """.formatted(code("hex"), hexJson), "hex")
                .andExpect(jsonPath("$.errors[0].message").value(HEX_MESSAGE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"Emerald\"", "\"two words\"",
        "\"a23456789-123456789-123456789-123456789-123456789-1\""})
    void invalidCodeIs400(String codeJson) throws Exception {
        expectFieldError("""
                {"code": %s, "hex": "#000000", "translations": {"en": {"name": "A"}}}
                """.formatted(codeJson), "code")
                .andExpect(jsonPath("$.errors[0].message").value(CODE_MESSAGE));
    }

    @Test
    void otherInvalidFieldsAre400() throws Exception {
        expectFieldError(request(code("sort"), "#000000", -1, names("A", "Б")), "sortOrder");
        for (String translations : List.of("null", "{\"ru\": {\"name\": \"Нет\"}}",
                "{\"en\": {\"name\": \"A\"}, \"de\": {\"name\": \"B\"}}")) {
            expectFieldError(request(code("lang"), "#000000", 0, translations), "translations");
        }
        for (String name : List.of("", "   ", "x".repeat(51))) {
            expectFieldError(request(code("name"), "#000000", 0, names(name, "Имя")),
                    "translations[en].name");
        }
    }

    // === access ===

    @Test
    void customerCannotUseAdminEndpoints() throws Exception {
        long id = create(code("access"), "#000000", 0, names("Access", "Доступ"));
        String userToken = registerAndLogin();
        String body = request(code("other"), "#000000", 0, names("Other", "Другой"));

        mockMvc.perform(withToken(get("/colors/" + id + "/admin"), userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(post("/colors"), userToken).content(body))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(PROBLEM_JSON));
        mockMvc.perform(withToken(put("/colors/" + id), userToken).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete("/colors/" + id), userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotUseAdminEndpoints() throws Exception {
        long id = create(code("access"), "#000000", 0, names("Access", "Доступ"));
        String body = request(code("other"), "#000000", 0, names("Other", "Другой"));

        mockMvc.perform(get("/colors/" + id + "/admin")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/colors").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/colors/" + id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/colors/" + id)).andExpect(status().isUnauthorized());
    }

    // === helpers ===

    private long create(String code, String hex, int sortOrder, String translations)
            throws Exception {
        String body = mockMvc.perform(asAdmin(post("/colors"))
                        .content(request(code, hex, sortOrder, translations)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions update(long id, String code, String hex, Integer sortOrder,
                                 String translations) throws Exception {
        return mockMvc.perform(asAdmin(put("/colors/" + id))
                .content(request(code, hex, sortOrder, translations)));
    }

    /** Exactly one error, for this field. */
    private ResultActions expectFieldError(String body, String field) throws Exception {
        return mockMvc.perform(asAdmin(post("/colors")).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(contains(field)));
    }

    private List<String> codesEndingWith(String suffix, String lang) throws Exception {
        String body = mockMvc.perform(get("/colors").param("lang", lang))
                .andReturn().getResponse().getContentAsString();
        List<String> codes = JsonPath.read(body, "$[*].code");
        return codes.stream().filter(code -> code.endsWith(suffix)).toList();
    }

    private static String request(String code, String hex, Integer sortOrder,
                                  String translations) {
        return """
                {"code": "%s", "hex": "%s", "sortOrder": %s, "translations": %s}
                """.formatted(code, hex, sortOrder, translations);
    }

    private static String names(String en, String ru) {
        return "{\"en\": {\"name\": \"%s\"}, \"ru\": {\"name\": \"%s\"}}".formatted(en, ru);
    }

    /** JsonPath to a color of the list by code (the result is a list). */
    private static String byCode(String code) {
        return "$[?(@.code == '" + code + "')]";
    }

    private static String code(String prefix) {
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
