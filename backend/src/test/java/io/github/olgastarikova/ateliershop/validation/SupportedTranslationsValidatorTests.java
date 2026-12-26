package io.github.olgastarikova.ateliershop.validation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.olgastarikova.ateliershop.i18n.I18nProperties;
import io.github.olgastarikova.ateliershop.i18n.Messages;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorFactory;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

class SupportedTranslationsValidatorTests {

    private static final I18nProperties PROPERTIES =
            new I18nProperties(List.of("en", "ru"), "en");

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        // the same as Spring does: the validator gets its parts through the constructor
        var configuration = Validation.byDefaultProvider().configure();
        ConstraintValidatorFactory defaults = configuration.getDefaultConstraintValidatorFactory();
        factory = configuration.constraintValidatorFactory(new ConstraintValidatorFactory() {
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ConstraintValidator<?, ?>> T getInstance(Class<T> key) {
                return key == SupportedTranslationsValidator.class
                        ? (T) new SupportedTranslationsValidator(PROPERTIES, errorTexts())
                        : defaults.getInstance(key);
            }

            @Override
            public void releaseInstance(ConstraintValidator<?, ?> instance) {
                defaults.releaseInstance(instance);
            }
        }).buildValidatorFactory();
        validator = factory.getValidator();
    }

    private static Messages errorTexts() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return new Messages(source);
    }

    @BeforeEach
    void useEnglish() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
    }

    @AfterEach
    void resetLanguage() {
        LocaleContextHolder.resetLocaleContext();
    }

    @AfterAll
    static void closeFactory() {
        factory.close();
    }

    @Test
    void acceptsDefaultLanguageAlone() {
        assertThat(validate(Map.of("en", new Name("Dress")))).isEmpty();
    }

    @Test
    void acceptsAllSupportedLanguages() {
        assertThat(validate(Map.of("en", new Name("Dress"), "ru", new Name("Платье")))).isEmpty();
    }

    @Test
    void acceptsNullMap() {
        assertThat(validate(null)).isEmpty();
    }

    @Test
    void requiresDefaultLanguage() {
        assertThat(messages(validate(Map.of("ru", new Name("Платье")))))
                .containsExactly("translation for the default language 'en' is required");
    }

    @Test
    void rejectsUnsupportedLanguage() {
        assertThat(messages(validate(Map.of("en", new Name("Dress"), "de", new Name("Kleid")))))
                .containsExactly("unsupported language 'de', supported: en, ru");
    }

    @Test
    void rejectsNullTranslation() {
        Map<String, Name> translations = new HashMap<>();
        translations.put("en", new Name("Dress"));
        translations.put("ru", null);

        assertThat(messages(validate(translations)))
                .containsExactly("translation 'ru' must not be null");
    }

    @Test
    void languageFromRequestIsNotInterpolated() {
        assertThat(messages(validate(Map.of("en", new Name("Dress"), "${1+1}", new Name("x")))))
                .containsExactly("unsupported language '${1+1}', supported: en, ru");
    }

    @Test
    void valuesAreValidatedToo() {
        assertThat(validate(Map.of("en", new Name(" "))))
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("translations[en].name");
    }

    private static Set<ConstraintViolation<Dto>> validate(Map<String, Name> translations) {
        return validator.validate(new Dto(translations));
    }

    private static List<String> messages(Set<ConstraintViolation<Dto>> violations) {
        return violations.stream().map(ConstraintViolation::getMessage).toList();
    }

    private record Name(@NotBlank String name) {
    }

    private record Dto(@SupportedTranslations Map<String, @Valid Name> translations) {
    }
}
