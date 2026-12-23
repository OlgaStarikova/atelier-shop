package io.github.olgastarikova.ateliershop.i18n;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.LocaleResolver;

/**
 * Language of a request: {@code ?lang=} → {@code Accept-Language} → default language.
 * Always one of the supported languages, so the rest of the code never sees "de" or "en-US".
 * Stateless (no cookie, no session): the frontend sends the language with every request.
 */
public class ShopLocaleResolver implements LocaleResolver {

    public static final String LANG_PARAM = "lang";

    private final I18nProperties properties;

    public ShopLocaleResolver(I18nProperties properties) {
        this.properties = properties;
    }

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        return Locale.forLanguageTag(resolveTag(
                request.getParameter(LANG_PARAM),
                request.getHeader(HttpHeaders.ACCEPT_LANGUAGE)));
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        throw new UnsupportedOperationException(
                "the language comes from each request: use ?lang= or Accept-Language");
    }

    String resolveTag(String langParam, String acceptLanguage) {
        return match(langParam)
                .or(() -> match(acceptLanguage))
                .orElse(properties.defaultLocale());
    }

    /**
     * Best supported language for a language-range list ("ru-RU,ru;q=0.9,en;q=0.8").
     * RFC 4647 lookup: "ru-RU" falls back to "ru"; ranges with q=0 are skipped.
     */
    private Optional<String> match(String ranges) {
        if (ranges == null || ranges.isBlank()) {
            return Optional.empty();
        }
        try {
            List<Locale.LanguageRange> parsed = Locale.LanguageRange.parse(ranges);
            return Optional.ofNullable(Locale.lookupTag(parsed, properties.locales()));
        } catch (IllegalArgumentException malformed) {
            // a broken header is the client's problem: answer in the default language
            return Optional.empty();
        }
    }
}
