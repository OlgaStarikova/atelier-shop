package io.github.olgastarikova.ateliershop.i18n;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.olgastarikova.ateliershop.validation.SupportedTranslations;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The pieces wired into Spring MVC: our LocaleResolver and the Spring-created validator. */
@WebMvcTest(controllers = I18nWebTests.EchoController.class)
@Import({I18nConfig.class, I18nWebTests.EchoController.class})
@WithMockUser
class I18nWebTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void controllerGetsResolvedLanguage() throws Exception {
        mockMvc.perform(get("/test/locale").header(HttpHeaders.ACCEPT_LANGUAGE, "ru-RU,ru;q=0.9"))
                .andExpect(status().isOk())
                .andExpect(content().string("ru"));
        mockMvc.perform(get("/test/locale").param("lang", "ru")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(content().string("ru"));
        mockMvc.perform(get("/test/locale").header(HttpHeaders.ACCEPT_LANGUAGE, "de"))
                .andExpect(content().string("en"));
    }

    @Test
    void validTranslationsAreAccepted() throws Exception {
        mockMvc.perform(post("/test/translations").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"translations\": {\"en\": {\"name\": \"Dress\"}}}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void unsupportedLanguageIs400WithField() throws Exception {
        mockMvc.perform(post("/test/translations").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"translations\": {\"en\": {\"name\": \"Dress\"},"
                                + " \"de\": {\"name\": \"Kleid\"}}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("translations"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("unsupported language 'de', supported: en, ru"));
    }

    @Test
    void missingDefaultLanguageIs400() throws Exception {
        mockMvc.perform(post("/test/translations").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"translations\": {\"ru\": {\"name\": \"Платье\"}}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message")
                        .value("translation for the default language 'en' is required"));
    }

    @RestController
    static class EchoController {

        @GetMapping("/test/locale")
        String locale(Locale locale) {
            return locale.toLanguageTag();
        }

        @PostMapping("/test/translations")
        @ResponseStatus(HttpStatus.NO_CONTENT)
        void translations(@Valid @RequestBody Request request) {
        }
    }

    record Name(@NotBlank String name) {
    }

    record Request(@SupportedTranslations Map<String, @Valid Name> translations) {
    }
}
