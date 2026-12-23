package io.github.olgastarikova.ateliershop.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

class TranslationResolverTests {

    private static final Map<String, String> EN_RU = Map.of("en", "Dress", "ru", "Платье");

    private final TranslationResolver resolver =
            new TranslationResolver(new I18nProperties(List.of("en", "ru", "lv"), "en"));

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void returnsRequestedLanguage() {
        assertThat(resolver.resolve(EN_RU, "ru")).contains("Платье");
    }

    @Test
    void fallsBackToDefaultLanguage() {
        assertThat(resolver.resolve(EN_RU, "lv")).contains("Dress");
    }

    @Test
    void isEmptyWithoutRequestedAndDefaultLanguage() {
        assertThat(resolver.resolve(Map.of("ru", "Платье"), "lv")).isEmpty();
        assertThat(resolver.resolve(Map.of(), "en")).isEmpty();
    }

    @Test
    void usesLanguageOfCurrentRequest() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("ru"));

        assertThat(resolver.currentLocale()).isEqualTo("ru");
        assertThat(resolver.resolve(EN_RU)).contains("Платье");
    }

    @Test
    void unsupportedCurrentLocaleMeansDefault() {
        // outside a request LocaleContextHolder falls back to the JVM locale
        LocaleContextHolder.setLocale(Locale.GERMANY);

        assertThat(resolver.currentLocale()).isEqualTo("en");
    }
}
