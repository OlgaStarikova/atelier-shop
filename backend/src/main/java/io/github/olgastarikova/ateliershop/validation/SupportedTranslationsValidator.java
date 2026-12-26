package io.github.olgastarikova.ateliershop.validation;

import io.github.olgastarikova.ateliershop.i18n.I18nProperties;
import io.github.olgastarikova.ateliershop.i18n.Messages;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.i18n.LocaleContextHolder;

/** Spring creates the validator, so the supported languages come from the config. */
public class SupportedTranslationsValidator
        implements ConstraintValidator<SupportedTranslations, Map<String, ?>> {

    static final String UNSUPPORTED = "validation.translations.unsupported";
    static final String NULL_VALUE = "validation.translations.null";
    static final String DEFAULT_REQUIRED = "validation.translations.default-required";

    private final I18nProperties properties;
    private final Messages messages;

    public SupportedTranslationsValidator(I18nProperties properties, Messages messages) {
        this.properties = properties;
        this.messages = messages;
    }

    @Override
    public boolean isValid(Map<String, ?> translations, ConstraintValidatorContext context) {
        if (translations == null) {
            return true;
        }
        String error = findError(translations);
        if (error == null) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(escape(error)).addConstraintViolation();
        return false;
    }

    private String findError(Map<String, ?> translations) {
        for (Map.Entry<String, ?> entry : translations.entrySet()) {
            if (!properties.isSupported(entry.getKey())) {
                return text(UNSUPPORTED, entry.getKey(), String.join(", ", properties.locales()));
            }
            if (entry.getValue() == null) {
                return text(NULL_VALUE, entry.getKey());
            }
        }
        if (!translations.containsKey(properties.defaultLocale())) {
            return text(DEFAULT_REQUIRED, properties.defaultLocale(),
                    Locale.forLanguageTag(properties.defaultLocale()));
        }
        return null;
    }

    private String text(String key, Object... args) {
        return messages.get(key, LocaleContextHolder.getLocale(), args);
    }

    /** The key comes from the request: keep "{" and "$" from being read as EL / message keys. */
    private static String escape(String message) {
        return message.replace("\\", "\\\\")
                .replace("{", "\\{")
                .replace("}", "\\}")
                .replace("$", "\\$");
    }
}
