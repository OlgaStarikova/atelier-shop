package studio.gavrilova.shop.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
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
                        .title("Gavrilova Studio Shop API")
                        .version("v1")
                        .description("Online shop: catalogue, cart, orders, payments"))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                // every endpoint needs the token unless it opts out with @SecurityRequirements()
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
