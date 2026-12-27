package io.github.olgastarikova.ateliershop.config;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import io.github.olgastarikova.ateliershop.validation.ValidSlug;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void apiDocsArePublicAndDescribeJwtSecurity() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Atelier Shop API"))
                .andExpect(jsonPath("$.components.securitySchemes.BearerAuth.scheme")
                        .value("bearer"))
                // public endpoints opt out of the global requirement
                .andExpect(jsonPath("$.paths['/auth/login'].post.security").value(empty()))
                .andExpect(jsonPath("$.paths['/auth/register'].post.security").value(empty()))
                // protected endpoints keep it
                .andExpect(jsonPath("$.security[0]").value(hasKey("BearerAuth")))
                .andExpect(jsonPath("$.paths['/users/me'].get.security").doesNotExist());
    }

    @Test
    void catalogEndpointsAreDocumentedWithLanguageParameter() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                // public reading: no lock icon, ?lang= with the supported languages
                .andExpect(jsonPath("$.paths['/categories'].get.security").value(empty()))
                .andExpect(jsonPath("$.paths['/categories'].get.parameters[?(@.name == 'lang')]"
                        + ".schema.enum[*]").value(contains("en", "ru")))
                .andExpect(jsonPath("$.paths['/categories/{slug}'].get.security").value(empty()))
                // admin endpoints keep the global JWT requirement and have no ?lang=
                .andExpect(jsonPath("$.paths['/categories'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/categories/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/categories/{id}'].delete").exists())
                .andExpect(jsonPath("$.paths['/categories/{id}/admin'].get.parameters[*].name")
                        .value(contains("id")))
                // products: the same rules, the list also has page and size
                .andExpect(jsonPath("$.paths['/products'].get.security").value(empty()))
                .andExpect(jsonPath("$.paths['/products'].get.parameters[*].name")
                        .value(contains("page", "size", "lang")))
                .andExpect(jsonPath("$.paths['/products/{slug}'].get.security").value(empty()))
                .andExpect(jsonPath("$.paths['/products'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/products/{id}/publish'].post").exists())
                .andExpect(jsonPath("$.paths['/products/{id}/admin'].get.parameters[*].name")
                        .value(contains("id")));
    }

    @Test
    void dictionariesAreDocumentedAsPublicListsWithAdminWriting() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/colors'].get.security").value(empty()))
                .andExpect(jsonPath("$.paths['/colors'].get.parameters[*].name")
                        .value(contains("lang")))
                .andExpect(jsonPath("$.paths['/sizes'].get.security").value(empty()))
                // size codes are not translated
                .andExpect(jsonPath("$.paths['/sizes'].get.parameters").doesNotExist())
                .andExpect(jsonPath("$.paths['/colors'].post").exists())
                .andExpect(jsonPath("$.paths['/colors'].post.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/sizes'].post").exists())
                .andExpect(jsonPath("$.paths['/sizes'].post.security").doesNotExist());
    }

    @Test
    void variantEndpointsNeedATokenAndHaveNoLanguage() throws Exception {
        String variants = "$.paths['/products/{id}/variants']";
        String variant = "$.paths['/products/{id}/variants/{variantId}']";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(variants + ".post").exists())
                .andExpect(jsonPath(variants + ".post.security").doesNotExist())
                .andExpect(jsonPath(variants + ".post.parameters[*].name").value(contains("id")))
                .andExpect(jsonPath(variant + ".put.security").doesNotExist())
                .andExpect(jsonPath(variant + ".put.parameters[*].name")
                        .value(contains("id", "variantId")))
                .andExpect(jsonPath(variant + ".delete.security").doesNotExist())
                .andExpect(jsonPath(variant + ".delete.parameters[*].name")
                        .value(contains("id", "variantId")));
    }

    @Test
    void groupEndpointsNeedATokenAndHaveNoLanguage() throws Exception {
        String group = "$.paths['/products/{id}/group']";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(group + ".post.security").doesNotExist())
                .andExpect(jsonPath(group + ".post.parameters[*].name").value(contains("id")))
                .andExpect(jsonPath(group + ".delete.security").doesNotExist())
                .andExpect(jsonPath(group + ".delete.parameters[*].name").value(contains("id")));
    }

    @Test
    void newArrivalsAndRecommendationsArePublicAndSavingIsNot() throws Exception {
        String recommendations = "$.paths['/products/{slug}/recommendations'].get";
        String saving = "$.paths['/products/{id}/recommendations'].put";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/products/new'].get.security").value(empty()))
                .andExpect(jsonPath("$.paths['/products/new'].get.parameters[*].name")
                        .value(contains("limit", "lang")))
                .andExpect(jsonPath(recommendations + ".security").value(empty()))
                .andExpect(jsonPath(recommendations + ".parameters[*].name")
                        .value(contains("slug", "limit", "lang")))
                .andExpect(jsonPath(saving).exists())
                .andExpect(jsonPath(saving + ".security").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.ProductCardDto.properties.isNew")
                        .exists())
                .andExpect(jsonPath("$.components.schemas.ProductCardDto.properties.new")
                        .doesNotExist())
                // the format of a slug, not the check for the reserved word
                .andExpect(jsonPath("$.components.schemas.ProductRequestDto.properties.slug"
                        + ".pattern").value(ValidSlug.REGEXP));
    }

    @Test
    void photoEndpointsNeedATokenAndUploadTakesAFile() throws Exception {
        String images = "$.paths['/products/{id}/images']";
        String image = "$.paths['/products/{id}/images/{imageId}'].delete";
        String form = images + ".post.requestBody.content['multipart/form-data'].schema.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(images + ".post.security").doesNotExist())
                .andExpect(jsonPath(form + ".file.format").value("binary"))
                .andExpect(jsonPath(images + ".post.parameters[?(@.name == 'lang')]")
                        .value(empty()))
                .andExpect(jsonPath(images + ".put.security").doesNotExist())
                .andExpect(jsonPath(images + ".put.parameters[*].name").value(contains("id")))
                .andExpect(jsonPath(image + ".security").doesNotExist())
                .andExpect(jsonPath(image + ".parameters[*].name")
                        .value(contains("id", "imageId")));
    }

    @Test
    void swaggerUiIsPublic() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
