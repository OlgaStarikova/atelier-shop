package io.github.olgastarikova.ateliershop.validation;

import io.github.olgastarikova.ateliershop.i18n.I18nProperties;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Map;

/** Spring creates the validator, so the supported languages come from the config. */
public class SupportedTranslationsValidator
        implements ConstraintValidator<SupportedTranslations, Map<String, ?>> {

    private final I18nProperties properties;

    public SupportedTranslationsValidator(I18nProperties properties) {
        this.properties = properties;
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
                return "unsupported language '" + entry.getKey()
                        + "', supported: " + String.join(", ", properties.locales());
            }
            if (entry.getValue() == null) {
                return "translation '" + entry.getKey() + "' must not be null";
            }
        }
        if (!translations.containsKey(properties.defaultLocale())) {
            return "translation for the default language '"
                    + properties.defaultLocale() + "' is required";
        }
        return null;
    }

    /** The key comes from the request: keep "{" and "$" from being read as EL / message keys. */
    private static String escape(String message) {
        return message.replace("\\", "\\\\")
                .replace("{", "\\{")
                .replace("}", "\\}")
                .replace("$", "\\$");
    }
}
