package io.github.olgastarikova.ateliershop.config;

import io.github.olgastarikova.ateliershop.i18n.I18nProperties;
import io.github.olgastarikova.ateliershop.i18n.Localized;
import io.github.olgastarikova.ateliershop.i18n.ShopLocaleResolver;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger UI: /swagger-ui.html. "Authorize" takes the token from POST /auth/login
 * (paste it without the "Bearer " prefix).
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH = "BearerAuth";

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Atelier Shop API")
                        .version("v1")
                        .description("Online shop: catalogue, cart, orders, payments"))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                // every endpoint needs the token unless it opts out with @SecurityRequirements()
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }

    /** The optional ?lang= parameter on endpoints marked with @Localized. */
    @Bean
    public OperationCustomizer languageParameter(I18nProperties i18n) {
        return (operation, handlerMethod) -> {
            if (handlerMethod.hasMethodAnnotation(Localized.class)) {
                StringSchema schema = new StringSchema();
                i18n.locales().forEach(schema::addEnumItem);
                operation.addParametersItem(new Parameter()
                        .in("query")
                        .name(ShopLocaleResolver.LANG_PARAM)
                        .required(false)
                        .description("Language of the texts. Without it the Accept-Language"
                                + " header is used, then '" + i18n.defaultLocale()
                                + "'. A text missing in the language comes in '"
                                + i18n.defaultLocale() + "'.")
                        .schema(schema));
            }
            return operation;
        };
    }
}
