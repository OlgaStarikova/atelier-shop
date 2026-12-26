package io.github.olgastarikova.ateliershop.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.firewall.RequestRejectedException;

class ShopLocaleResolverTests {

    private final ShopLocaleResolver resolver =
            new ShopLocaleResolver(new I18nProperties(List.of("en", "ru"), "en"));

    @ParameterizedTest(name = "lang={0}, Accept-Language={1} -> {2}")
    @CsvSource(delimiter = '|', nullValues = "null", value = {
        // nothing given -> default
        "null  | null                    | en",
        // Accept-Language: exact, region falls back to the language, order by q
        "null  | ru                      | ru",
        "null  | ru-RU                   | ru",
        "null  | de-DE,ru;q=0.5,en;q=0.4 | ru",
        "null  | en;q=0.3,ru;q=0.8       | ru",
        // unsupported only, q=0 means "not this one", malformed -> default
        "null  | de,fr                   | en",
        "null  | ru;q=0                  | en",
        "null  | ;;;not a header         | en",
        "null  | -                       | en",
        "null  | ru,-                    | en",
        // ?lang= wins over the header
        "ru    | en                      | ru",
        "RU    | en                      | ru",
        "en    | ru                      | en",
        // unsupported or empty ?lang= -> the header decides
        "de    | ru                      | ru",
        "''    | ru                      | ru",
        "de    | null                    | en",
        "-     | ru                      | ru"
    })
    void resolvesTag(String lang, String acceptLanguage, String expected) {
        assertThat(resolver.resolveTag(lang, acceptLanguage)).isEqualTo(expected);
    }

    @Test
    void resolvesLocaleFromRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "en-GB,en;q=0.9");
        request.setParameter(ShopLocaleResolver.LANG_PARAM, "ru");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.forLanguageTag("ru"));
    }

    @Test
    void setLocaleIsNotSupported() {
        assertThatThrownBy(() -> resolver.setLocale(new MockHttpServletRequest(),
                new MockHttpServletResponse(), Locale.ENGLISH))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    /** Tomcat does so for "?x=%ZZ": the language is asked while an error is being reported. */
    @Test
    void unreadableParametersCountAsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest() {
            @Override
            public String getParameter(String name) {
                throw new IllegalStateException("broken encoding");
            }
        };
        request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "ru");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.of("ru"));
    }

    /** Spring Security does so for a header with forbidden characters, e.g. Cyrillic. */
    @Test
    void unreadableHeaderCountsAsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest() {
            @Override
            public String getHeader(String name) {
                throw new RequestRejectedException("forbidden characters");
            }
        };
        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.ENGLISH);

        request.setParameter(ShopLocaleResolver.LANG_PARAM, "ru");
        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.of("ru"));
    }

    /** The JDK lookup time grows with the cube of the length: seconds for 4000 characters. */
    @Test
    void tooLongLanguageCountsAsMissing() {
        String tooLong = "ru" + "-ru".repeat(200);

        assertThat(resolver.resolveTag(tooLong, null)).isEqualTo("en");
        assertThat(resolver.resolveTag(null, tooLong)).isEqualTo("en");
        assertThat(resolver.resolveTag(tooLong, "ru")).isEqualTo("ru");
    }
}
