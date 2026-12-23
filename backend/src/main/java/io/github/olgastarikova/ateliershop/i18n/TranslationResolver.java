package io.github.olgastarikova.ateliershop.i18n;

import java.util.Map;
import java.util.Optional;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/**
 * Picks the translation to show: the requested language, otherwise the default one.
 * Entities keep translations as a map "language tag → texts" (the *_translations table).
 * Used for public DTOs; admin DTOs return all translations as they are.
 */
@Component
public class TranslationResolver {

    private final I18nProperties properties;

    public TranslationResolver(I18nProperties properties) {
        this.properties = properties;
    }

    /** Language of the current request; the default language outside of a request. */
    public String currentLocale() {
        String tag = LocaleContextHolder.getLocale().toLanguageTag();
        return properties.isSupported(tag) ? tag : properties.defaultLocale();
    }

    public <T> Optional<T> resolve(Map<String, T> translations) {
        return resolve(translations, currentLocale());
    }

    /**
     * Empty only if there is no default-language translation either,
     * which validation on write does not allow.
     */
    public <T> Optional<T> resolve(Map<String, T> translations, String locale) {
        return Optional.ofNullable(translations.get(locale))
                .or(() -> Optional.ofNullable(translations.get(properties.defaultLocale())));
    }
}
