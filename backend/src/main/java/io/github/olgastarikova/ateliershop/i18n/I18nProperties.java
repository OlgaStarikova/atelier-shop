package io.github.olgastarikova.ateliershop.i18n;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Site languages. A new language is one more entry in {@code app.i18n.locales},
 * no migration: catalog texts live in *_translations tables keyed by this tag.
 * Invalid settings fail the startup instead of surfacing later as missing texts.
 *
 * @param locales language tags the site supports, e.g. {@code en, ru}
 * @param defaultLocale the fallback language; its translation is required everywhere
 */
@ConfigurationProperties(prefix = "app.i18n")
public record I18nProperties(List<String> locales, String defaultLocale) {

    /** Language, optionally with a region: en, ru, pt-BR. */
    private static final Pattern TAG = Pattern.compile("^[a-z]{2,3}(-[A-Z]{2})?$");

    public I18nProperties {
        if (locales == null || locales.isEmpty()) {
            throw new IllegalArgumentException("app.i18n.locales must not be empty");
        }
        if (defaultLocale == null || defaultLocale.isBlank()) {
            throw new IllegalArgumentException("app.i18n.default-locale must be set");
        }
        locales = locales.stream().map(I18nProperties::normalize).distinct().toList();
        defaultLocale = normalize(defaultLocale);
        if (!locales.contains(defaultLocale)) {
            throw new IllegalArgumentException("app.i18n.default-locale '" + defaultLocale
                    + "' is not in app.i18n.locales " + locales);
        }
    }

    public boolean isSupported(String tag) {
        return tag != null && locales.contains(tag);
    }

    /** "RU" and " ru " become "ru", "pt_br" becomes "pt-BR". */
    private static String normalize(String tag) {
        String normalized = Locale.forLanguageTag(tag.strip().replace('_', '-')).toLanguageTag();
        if (!TAG.matcher(normalized).matches()) {
            throw new IllegalArgumentException("invalid language tag in app.i18n: '" + tag + "'");
        }
        return normalized;
    }
}
