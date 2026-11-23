package studio.gavrilova.shop.i18n;

import java.util.Collection;
import java.util.Optional;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/**
 * Picks the translation to show: the requested language, otherwise the default one.
 * Used by mappers of public DTOs; admin DTOs return all translations as they are.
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

    public <T extends Translation> Optional<T> resolve(Collection<T> translations) {
        return resolve(translations, currentLocale());
    }

    /**
     * Empty only if there is no default-language translation either,
     * which validation on write does not allow.
     */
    public <T extends Translation> Optional<T> resolve(Collection<T> translations, String locale) {
        return find(translations, locale)
                .or(() -> find(translations, properties.defaultLocale()));
    }

    private static <T extends Translation> Optional<T> find(Collection<T> translations,
                                                            String locale) {
        return translations.stream()
                .filter(translation -> translation.getLocale().equals(locale))
                .findFirst();
    }
}
