package io.github.olgastarikova.ateliershop.util;

import java.util.Locale;

/**
 * One form of an email everywhere:
 * "  Anna@Example.com " and "anna@example.com" are the same user.
 */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
