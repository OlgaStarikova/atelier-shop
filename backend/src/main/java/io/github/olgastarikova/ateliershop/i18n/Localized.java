package io.github.olgastarikova.ateliershop.i18n;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an endpoint whose texts depend on the request language. Only for the docs:
 * Swagger shows the {@code lang} parameter on it. The language itself is resolved
 * for every request by {@link ShopLocaleResolver}.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Localized {
}
