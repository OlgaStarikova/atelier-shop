package io.github.olgastarikova.ateliershop.i18n;

import java.util.Arrays;
import java.util.Locale;
import org.springframework.context.MessageSource;

/** Texts of messages*.properties in a given language, English if it has no text of its own. */
public class Messages {

    private final MessageSource messageSource;

    public Messages(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    /**
     * Arguments are inserted as they are: numbers without grouping ("999999"). A Locale
     * becomes the name of that language in the language of the text ("английский").
     */
    public String get(String key, Locale locale, Object... args) {
        Object[] texts = Arrays.stream(args)
                .map(arg -> arg instanceof Locale language
                        ? language.getDisplayName(locale)
                        : String.valueOf(arg))
                .toArray();
        return messageSource.getMessage(key, texts, locale);
    }

    /** Null if there is no such text either in this language or in English. */
    public String find(String key, Locale locale) {
        return messageSource.getMessage(key, null, null, locale);
    }
}
