package io.github.olgastarikova.ateliershop.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class I18nPropertiesTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class);

    @Test
    void normalizesTagsAndRemovesDuplicates() {
        I18nProperties properties = new I18nProperties(List.of(" EN", "ru", "en", "pt_br"), "En");

        assertThat(properties.locales()).containsExactly("en", "ru", "pt-BR");
        assertThat(properties.defaultLocale()).isEqualTo("en");
        assertThat(properties.isSupported("ru")).isTrue();
        assertThat(properties.isSupported("de")).isFalse();
        assertThat(properties.isSupported(null)).isFalse();
    }

    @Test
    void defaultLocaleMustBeInTheList() {
        assertThatThrownBy(() -> new I18nProperties(List.of("en", "ru"), "lv"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'lv' is not in app.i18n.locales");
    }

    @Test
    void localesAndDefaultAreRequired() {
        assertThatThrownBy(() -> new I18nProperties(List.of(), "en"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new I18nProperties(null, "en"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new I18nProperties(List.of("en"), " "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidTag() {
        assertThatThrownBy(() -> new I18nProperties(List.of("en", "english"), "en"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'english'");
    }

    @Test
    void bindsFromProperties() {
        contextRunner
                .withPropertyValues("app.i18n.locales=en,ru", "app.i18n.default-locale=en")
                .run(context -> assertThat(context.getBean(I18nProperties.class).locales())
                        .containsExactly("en", "ru"));
    }

    @Test
    void appDoesNotStartWhenDefaultLocaleIsNotInTheList() {
        contextRunner
                .withPropertyValues("app.i18n.locales=en,ru", "app.i18n.default-locale=lv")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause()
                        .hasMessageContaining("'lv' is not in app.i18n.locales"));
    }

    @Configuration
    @EnableConfigurationProperties(I18nProperties.class)
    static class PropertiesConfig {
    }
}
