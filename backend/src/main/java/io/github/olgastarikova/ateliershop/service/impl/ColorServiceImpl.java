package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.color.ColorAdminDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorRequestDto;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.ConstraintViolations;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.exception.ErrorMessage;
import io.github.olgastarikova.ateliershop.mapper.ColorMapper;
import io.github.olgastarikova.ateliershop.model.Color;
import io.github.olgastarikova.ateliershop.model.ColorTranslation;
import io.github.olgastarikova.ateliershop.repository.ColorRepository;
import io.github.olgastarikova.ateliershop.repository.ProductImageRepository;
import io.github.olgastarikova.ateliershop.repository.ProductVariantRepository;
import io.github.olgastarikova.ateliershop.service.ColorService;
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
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final ColorMapper colorMapper;
    private final ColorLocalizer colorLocalizer;

    @Override
    @Transactional(readOnly = true)
    public List<ColorDto> getAll() {
        return colorRepository.findAllWithTranslationsBy().stream()
                .sorted(colorLocalizer.displayOrder())
                .map(colorLocalizer::toDto)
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
            throw new ConflictException(ErrorMessage.COLOR_CODE_IMMUTABLE, color.getCode());
        }
        apply(color, request);
        return colorMapper.toAdminDto(color);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        // the flag, not repository.delete(): that would also remove the translation rows
        Color color = colorRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        if (variantRepository.existsByColorId(id) || imageRepository.existsByColorId(id)) {
            throw new ConflictException(ErrorMessage.COLOR_IN_USE, color.getCode());
        }
        color.setDeleted(true);
    }

    private Color findOrThrow(Long id) {
        return colorRepository.findWithTranslationsById(id)
                .orElseThrow(() -> notFound(id));
    }

    private static EntityNotFoundException notFound(Long id) {
        return new EntityNotFoundException(ErrorMessage.COLOR_NOT_FOUND, id);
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
        return new ConflictException(ErrorMessage.COLOR_CODE_TAKEN, code);
    }
}
