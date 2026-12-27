package io.github.olgastarikova.ateliershop.i18n;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Language of a request: {@code ?lang=} → {@code Accept-Language} → default language.
 * Always one of the supported languages, so the rest of the code never sees "de" or "en-US".
 * Stateless (no cookie, no session): the frontend sends the language with every request.
 */
public class ShopLocaleResolver implements LocaleResolver {

    public static final String LANG_PARAM = "lang";

    /**
     * Longer values are ignored: the JDK lookup time grows with the cube of the length, so
     * one request with a tag of 7000 characters would take a thread for many seconds.
     */
    private static final int MAX_LENGTH = 500;

    private final I18nProperties properties;

    public ShopLocaleResolver(I18nProperties properties) {
        this.properties = properties;
    }

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        return Locale.forLanguageTag(resolveTag(
                langParam(request),
                readable(() -> request.getHeader(HttpHeaders.ACCEPT_LANGUAGE))));
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        throw new UnsupportedOperationException(
                "the language comes from each request: use ?lang= or Accept-Language");
    }

    /**
     * After a rejected upload (too large) Tomcat has no parameters at all, not even those of
     * the address, so the address is read directly.
     */
    private static String langParam(HttpServletRequest request) {
        String value = readable(() -> request.getParameter(LANG_PARAM));
        if (value != null || request.getQueryString() == null) {
            return value;
        }
        return UriComponentsBuilder.newInstance().query(request.getQueryString()).build()
                .getQueryParams().getFirst(LANG_PARAM);
    }

    /**
     * What cannot be read counts as missing: Tomcat throws if any parameter is badly encoded
     * ("?x=%ZZ"), Spring Security if a header has forbidden characters. Error responses need
     * a language too, so an exception here would turn a 401 or 404 into a 500.
     */
    private static String readable(Supplier<String> value) {
        try {
            return value.get();
        } catch (IllegalStateException | RequestRejectedException unreadable) {
            return null;
        }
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
        if (ranges == null || ranges.isBlank() || ranges.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        try {
            List<Locale.LanguageRange> parsed = Locale.LanguageRange.parse(ranges);
            return Optional.ofNullable(Locale.lookupTag(parsed, properties.locales()));
        } catch (IllegalArgumentException | IndexOutOfBoundsException malformed) {
            // a broken header is the client's problem: answer in the default language
            // (the JDK parser fails on "-" with IndexOutOfBounds)
            return Optional.empty();
        }
    }
}
