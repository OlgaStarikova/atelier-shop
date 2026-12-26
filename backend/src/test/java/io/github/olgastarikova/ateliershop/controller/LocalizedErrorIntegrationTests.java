package io.github.olgastarikova.ateliershop.controller;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import java.util.UUID;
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

/** Error texts in the request language. The English ones are checked by the other tests. */
@SpringBootTest(properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LocalizedErrorIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    private String adminToken;

    @BeforeEach
    void logInAsAdmin() throws Exception {
        adminToken = login("admin@test.local", "admin-password");
    }

    // === which language ===

    @Test
    void languageComesFromTheParameterThenFromTheHeader() throws Exception {
        expectDetail(get("/products/nema").param("lang", "ru"), "Товар не найден: nema")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"));
        expectDetail(accept(get("/products/nema"), "ru-RU"), "Товар не найден: nema");
        expectDetail(accept(get("/products/nema").param("lang", "en"), "ru"),
                "Product not found: nema");
        expectDetail(get("/products/nema").param("lang", "de"), "Product not found: nema");
        expectDetail(accept(get("/products/nema").param("lang", "de"), "ru"),
                "Товар не найден: nema");
    }

    /** Raised before DispatcherServlet, where only our LocaleResolver knows about lang. */
    @Test
    void missingTokenIsReportedInTheRequestLanguage() throws Exception {
        expectDetail(get("/products/1/admin").param("lang", "ru"), "Войдите в систему")
                .andExpect(status().isUnauthorized());
        expectDetail(accept(get("/products/1/admin"), "ru"), "Войдите в систему");
        expectDetail(accept(get("/products/1/admin").param("lang", "en"), "ru"),
                "Authentication required");
    }

    @Test
    void wrongRoleAndWrongPasswordAreReportedInTheRequestLanguage() throws Exception {
        expectDetail(withToken(get("/products/1/admin").param("lang", "ru"), registerAndLogin()),
                "Недостаточно прав для этого действия")
                .andExpect(status().isForbidden());
        expectDetail(russian(post("/auth/login"),
                "{\"email\": \"admin@test.local\", \"password\": \"wrong\"}"),
                "Неверный email или пароль")
                .andExpect(status().isUnauthorized());
    }

    // === business errors ===

    @Test
    void idsAreWrittenWithoutGrouping() throws Exception {
        expectDetail(asAdmin(get("/categories/999999/admin").param("lang", "ru")),
                "Категория не найдена: 999999");
    }

    @Test
    void publishingAndLinkingAreExplainedInRussian() throws Exception {
        String prefix = "ru-" + UUID.randomUUID().toString().substring(0, 8);
        long category = create("/categories", """
                {"slug": "%s", "translations": {"en": {"name": "Dresses"}}}
                """.formatted(prefix));
        long[] ids = new long[4];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = create("/products", """
                    {"categoryId": %d, "slug": "%s-%d", "basePrice": 89, "translations": {"en":
                      {"title": "Dress", "description": "Loose fit", "fabric": "Linen"}}}
                    """.formatted(category, prefix, i));
        }
        expectDetail(asAdmin(post("/products/" + ids[0] + "/publish").param("lang", "ru")),
                "Чтобы опубликовать товар, добавьте хотя бы один вариант (размер и цвет)")
                .andExpect(status().isConflict());

        link(ids[0], ids[1]).andExpect(status().isOk());
        link(ids[2], ids[3]).andExpect(status().isOk());
        link(ids[0], ids[2]).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("Нельзя связать " + prefix + "-0 и " + prefix + "-2: каждый уже объединён"
                        + " с другими товарами одной модели. Если вы выбрали не тот товар,"
                        + " выберите другой. Если это действительно одна модель, сначала"
                        + " отсоедините один из них от его текущих товаров, а затем свяжите"
                        + " снова"));
    }

    // === fields ===

    @Test
    void wrongColorIsExplainedInRussian() throws Exception {
        expectDetail(asAdmin(russian(post("/colors"), """
                {"code": "sand", "hex": "green", "translations": {"en": {"name": "Sand"}}}
                """)), "Проверьте заполнение полей")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("hex"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("укажите цвет в формате #RRGGBB, например #046307"));
    }

    @Test
    void wrongProductIsExplainedInRussian() throws Exception {
        expectMessage(product(""), "basePrice", "заполните это поле");
        expectMessage(product("\"basePrice\": 0,"), "basePrice", "не может быть меньше 0.01");
        expectMessage(product("\"basePrice\": 9, \"productionDaysMin\": 3,"), "productionDays",
                "срок пошива (productionDaysMin, productionDaysMax): заполните оба поля или"
                        + " оставьте оба пустыми; «от» не больше «до»");
    }

    @Test
    void wrongRegistrationIsExplainedInRussian() throws Exception {
        expectMessage(russian(post("/auth/register"), registration("abc", "abc")),
                "password", "допустимая длина: от 8 до 72 символов");
        expectMessage(russian(post("/auth/register"), registration("password-1", "password-2")),
                "repeatPassword", "пароли не совпадают");
    }

    @Test
    void valueFromTheRequestIsShownAsIs() throws Exception {
        String body = """
                {"code": "sand", "hex": "#D8C3A5",
                 "translations": {"en": {"name": "Sand"}, "${7*7}{x}'": {"name": "x"}}}
                """;
        expectMessage(asAdmin(russian(post("/colors"), body)), "translations",
                "язык «${7*7}{x}'» не поддерживается, доступны: en, ru");
        expectMessage(asAdmin(post("/colors").content(body)), "translations",
                "unsupported language '${7*7}{x}'', supported: en, ru");
        expectMessage(asAdmin(russian(post("/colors"), """
                {"code": "sand", "hex": "#D8C3A5", "translations": {"ru": {"name": "Песок"}}}
                """)), "translations",
                "нужен перевод на основном языке сайта: английский (en)");
    }

    // === errors of Spring itself ===

    @Test
    void springErrorsKeepTheEnglishTextInBrackets() throws Exception {
        expectDetail(russian(post("/auth/login"), "{"),
                "Некорректный запрос (Failed to read request)")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Bad Request"));
        expectDetail(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{"),
                "Failed to read request");
        mockMvc.perform(accept(get("/auth/login"), "ru"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.detail").value(allOf(
                        startsWith("Это действие здесь не поддерживается ("),
                        containsString("GET"))));
        mockMvc.perform(asAdmin(get("/nowhere").param("lang", "ru")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(startsWith("Такого адреса нет (")));
    }

    // === helpers ===

    private ResultActions expectDetail(MockHttpServletRequestBuilder request, String detail)
            throws Exception {
        return mockMvc.perform(request).andExpect(jsonPath("$.detail").value(detail));
    }

    private void expectMessage(MockHttpServletRequestBuilder request, String field, String message)
            throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field == '" + field + "')].message")
                        .value(message));
    }

    private static MockHttpServletRequestBuilder accept(MockHttpServletRequestBuilder request,
                                                        String language) {
        return request.header(HttpHeaders.ACCEPT_LANGUAGE, language);
    }

    private static MockHttpServletRequestBuilder russian(MockHttpServletRequestBuilder request,
                                                         String body) {
        return accept(request, "ru").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder product(String fields) {
        return asAdmin(post("/products").param("lang", "ru")).content("""
                {"categoryId": 1, "slug": "dress", %s "translations": {"en":
                  {"title": "Dress", "description": "Loose fit", "fabric": "Linen"}}}
                """.formatted(fields));
    }

    private static String registration(String password, String repeated) {
        return """
                {"email": "ru@test.local", "password": "%s", "repeatPassword": "%s",
                 "firstName": "Anna", "lastName": "Test"}
                """.formatted(password, repeated);
    }

    private ResultActions link(long id, long otherId) throws Exception {
        return mockMvc.perform(asAdmin(post("/products/" + id + "/group").param("lang", "ru"))
                .content("{\"productId\": " + otherId + "}"));
    }

    private long create(String path, String body) throws Exception {
        String response = mockMvc.perform(asAdmin(post(path)).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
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
