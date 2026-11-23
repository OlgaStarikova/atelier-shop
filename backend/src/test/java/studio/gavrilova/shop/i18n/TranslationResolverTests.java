package studio.gavrilova.shop.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

class TranslationResolverTests {

    private static final Name EN = new Name("en", "Dress");
    private static final Name RU = new Name("ru", "Платье");

    private final TranslationResolver resolver =
            new TranslationResolver(new I18nProperties(List.of("en", "ru", "lv"), "en"));

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void returnsRequestedLanguage() {
        assertThat(resolver.resolve(List.of(EN, RU), "ru")).contains(RU);
    }

    @Test
    void fallsBackToDefaultLanguage() {
        assertThat(resolver.resolve(List.of(RU, EN), "lv")).contains(EN);
    }

    @Test
    void isEmptyWithoutRequestedAndDefaultLanguage() {
        assertThat(resolver.resolve(List.of(RU), "lv")).isEmpty();
        assertThat(resolver.resolve(List.<Name>of(), "en")).isEmpty();
    }

    @Test
    void usesLanguageOfCurrentRequest() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("ru"));

        assertThat(resolver.currentLocale()).isEqualTo("ru");
        assertThat(resolver.resolve(List.of(EN, RU))).contains(RU);
    }

    @Test
    void unsupportedCurrentLocaleMeansDefault() {
        // outside a request LocaleContextHolder falls back to the JVM locale
        LocaleContextHolder.setLocale(Locale.GERMANY);

        assertThat(resolver.currentLocale()).isEqualTo("en");
    }

    private record Name(String locale, String name) implements Translation {

        @Override
        public String getLocale() {
            return locale;
        }
    }
}
