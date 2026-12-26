package io.github.olgastarikova.ateliershop.i18n;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.LocaleResolver;

@Configuration
@EnableConfigurationProperties(I18nProperties.class)
public class I18nConfig {

    /**
     * Under the name DispatcherServlet looks for, so it replaces Spring Boot's default:
     * controllers get the language as a {@code Locale} parameter or from LocaleContextHolder.
     */
    @Bean(name = DispatcherServlet.LOCALE_RESOLVER_BEAN_NAME)
    public LocaleResolver localeResolver(I18nProperties properties) {
        return new ShopLocaleResolver(properties);
    }

    @Bean
    public Messages messages(MessageSource messageSource) {
        return new Messages(messageSource);
    }
}
