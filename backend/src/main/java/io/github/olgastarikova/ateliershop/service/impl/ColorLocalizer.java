package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.color.ColorDto;
import io.github.olgastarikova.ateliershop.i18n.TranslationResolver;
import io.github.olgastarikova.ateliershop.model.Color;
import io.github.olgastarikova.ateliershop.model.ColorTranslation;
import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Names and display order of colors in the request language: one rule for every list. */
@Component
@RequiredArgsConstructor
class ColorLocalizer {

    private final TranslationResolver translationResolver;

    /** By sort order, then name, then code. */
    Comparator<Color> displayOrder() {
        Collator collator =
                Collator.getInstance(Locale.forLanguageTag(translationResolver.currentLocale()));
        return Comparator.comparingInt(Color::getSortOrder)
                .thenComparing(this::name, collator)
                .thenComparing(Color::getCode);
    }

    ColorDto toDto(Color color) {
        return new ColorDto(color.getId(), color.getCode(), color.getHex(), name(color));
    }

    /** The code only if the data has no default translation. */
    private String name(Color color) {
        return translationResolver.resolve(color.getTranslations())
                .map(ColorTranslation::getName)
                .orElse(color.getCode());
    }
}
