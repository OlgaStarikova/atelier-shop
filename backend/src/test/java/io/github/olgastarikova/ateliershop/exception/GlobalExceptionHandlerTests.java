package io.github.olgastarikova.ateliershop.exception;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.olgastarikova.ateliershop.i18n.I18nConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// only the test controller: the real ones need services this slice does not create
@WebMvcTest(controllers = GlobalExceptionHandlerTests.ThrowingController.class)
@Import({I18nConfig.class, GlobalExceptionHandlerTests.ThrowingController.class})
@WithMockUser
class GlobalExceptionHandlerTests {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void entityNotFoundReturns404Problem() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("Product not found: 42"))
                .andExpect(jsonPath("$.instance").value("/test/not-found"));
    }

    @Test
    void invalidBodyReturns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/test/validation")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "not-an-email", "name": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Validation failed"))
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("email", "name")))
                .andExpect(jsonPath("$.errors[*].message").isNotEmpty());
    }

    @Test
    void conflictReturns409Problem() throws Exception {
        mockMvc.perform(get("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The category has products:"
                        + " move or delete them first"));
    }

    @Test
    void unexpectedErrorReturns500WithoutDetails() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Internal server error"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void unexpectedErrorInRussianHasNoDetailsEither() throws Exception {
        mockMvc.perform(get("/test/boom").param("lang", "ru"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.detail")
                        .value("Внутренняя ошибка сервера. Попробуйте ещё раз позже"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    /** Nested in a test class, so component scanning of other tests does not pick it up. */
    @RestController
    static class ThrowingController {

        @GetMapping("/test/not-found")
        void notFound() {
            throw new EntityNotFoundException(ErrorMessage.PRODUCT_NOT_FOUND, 42);
        }

        @GetMapping("/test/conflict")
        void conflict() {
            throw new ConflictException(ErrorMessage.CATEGORY_HAS_PRODUCTS);
        }

        @GetMapping("/test/boom")
        void boom() {
            throw new IllegalStateException("secret connection string");
        }

        @PostMapping("/test/validation")
        void validation(@Valid @RequestBody SampleRequest request) {
        }
    }

    record SampleRequest(@Email String email, @NotBlank String name) {
    }
}
