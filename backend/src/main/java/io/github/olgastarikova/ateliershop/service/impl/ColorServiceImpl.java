package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.color.ColorAdminDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorRequestDto;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.ConstraintViolations;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.i18n.TranslationResolver;
import io.github.olgastarikova.ateliershop.mapper.ColorMapper;
import io.github.olgastarikova.ateliershop.model.Color;
import io.github.olgastarikova.ateliershop.model.ColorTranslation;
import io.github.olgastarikova.ateliershop.repository.ColorRepository;
import io.github.olgastarikova.ateliershop.service.ColorService;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ColorServiceImpl implements ColorService {

    private final ColorRepository colorRepository;
    private final ColorMapper colorMapper;
    private final TranslationResolver translationResolver;

    @Override
    @Transactional(readOnly = true)
    public List<ColorDto> getAll() {
        Collator collator =
                Collator.getInstance(Locale.forLanguageTag(translationResolver.currentLocale()));
        return colorRepository.findAllWithTranslationsBy().stream()
                .sorted(Comparator.comparingInt(Color::getSortOrder)
                        .thenComparing(this::name, collator)
                        .thenComparing(Color::getCode))
                .map(color -> new ColorDto(
                        color.getId(), color.getCode(), color.getHex(), name(color)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ColorAdminDto getForAdmin(Long id) {
        return colorMapper.toAdminDto(findOrThrow(id));
    }

    @Override
    @Transactional
    public ColorAdminDto create(ColorRequestDto request) {
        if (colorRepository.existsByCode(request.code())) {
            throw codeTaken(request.code());
        }
        Color color = new Color();
        color.setCode(request.code());
        apply(color, request);
        saveAndFlush(color);
        return colorMapper.toAdminDto(color);
    }

    @Override
    @Transactional
    public ColorAdminDto update(Long id, ColorRequestDto request) {
        Color color = findOrThrow(id);
        if (!color.getCode().equals(request.code())) {
            throw new ConflictException("The code of an existing color cannot be changed"
                    + " (current code: " + color.getCode() + ")");
        }
        apply(color, request);
        return colorMapper.toAdminDto(color);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        // the flag, not repository.delete(): that would also remove the translation rows
        findOrThrow(id).setDeleted(true);
    }

    private Color findOrThrow(Long id) {
        return colorRepository.findWithTranslationsById(id)
                .orElseThrow(() -> new EntityNotFoundException("Color not found: " + id));
    }

    private static void apply(Color color, ColorRequestDto request) {
        // one spelling per color, the DB check accepts upper case only
        color.setHex(request.hex().toUpperCase(Locale.ROOT));
        color.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        // update in place: Hibernate then changes only the rows of languages that changed
        Map<String, ColorTranslation> translations = color.getTranslations();
        translations.keySet().retainAll(request.translations().keySet());
        request.translations().forEach((locale, dto) ->
                translations.put(locale, new ColorTranslation(dto.name())));
    }

    private void saveAndFlush(Color color) {
        try {
            colorRepository.saveAndFlush(color);
        } catch (DataIntegrityViolationException e) {
            // the same code saved at the same moment by another request: ux_colors_code wins;
            // any other violation is a real error, not a taken code
            if (ConstraintViolations.isViolated(e, "ux_colors_code")) {
                throw codeTaken(color.getCode());
            }
            throw e;
        }
    }

    private static ConflictException codeTaken(String code) {
        return new ConflictException("Code is already used by another color: " + code);
    }

    /** Name in the request language; the code only if the data has no default translation. */
    private String name(Color color) {
        return translationResolver.resolve(color.getTranslations())
                .map(ColorTranslation::getName)
                .orElse(color.getCode());
    }
}
