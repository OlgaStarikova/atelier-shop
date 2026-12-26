package io.github.olgastarikova.ateliershop.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.olgastarikova.ateliershop.exception.ErrorMessage;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;

class MessagesTests {

    private static final Locale RUSSIAN = Locale.of("ru");

    @Test
    void textWithoutATranslationIsEnglish() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("fallback-test");
        source.setDefaultEncoding("UTF-8");
        Messages messages = new Messages(source);

        assertThat(messages.get("both", RUSSIAN, 1)).isEqualTo("Русский 1");
        assertThat(messages.get("english-only", RUSSIAN, 1)).isEqualTo("Only English 1");
    }

    /** With the settings of the app: by default Spring Boot falls back to the server language. */
    @Test
    void languageOfTheServerDoesNotMatter() {
        Locale saved = Locale.getDefault();
        Locale.setDefault(RUSSIAN);
        ResourceBundle.clearCache(getClass().getClassLoader());
        try {
            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withConfiguration(AutoConfigurations.of(MessageSourceAutoConfiguration.class))
                    .run(context -> {
                        Messages messages = new Messages(context.getBean(MessageSource.class));
                        String key = ErrorMessage.PRODUCT_NOT_FOUND.key();
                        assertThat(messages.get(key, Locale.ENGLISH, 7))
                                .isEqualTo("Product not found: 7");
                        assertThat(messages.get(key, RUSSIAN, 7)).isEqualTo("Товар не найден: 7");
                        // left to the English text of Hibernate Validator
                        assertThat(messages.find("jakarta.validation.constraints.NotNull.message",
                                Locale.ENGLISH)).isNull();
                    });
        } finally {
            Locale.setDefault(saved);
            ResourceBundle.clearCache(getClass().getClassLoader());
        }
    }
}
