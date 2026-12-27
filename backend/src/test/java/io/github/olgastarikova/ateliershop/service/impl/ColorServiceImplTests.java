package io.github.olgastarikova.ateliershop.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.olgastarikova.ateliershop.dto.color.ColorRequestDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorTranslationDto;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.mapper.ColorMapper;
import io.github.olgastarikova.ateliershop.repository.ColorRepository;
import io.github.olgastarikova.ateliershop.repository.ProductImageRepository;
import io.github.olgastarikova.ateliershop.repository.ProductVariantRepository;
import java.sql.SQLException;
import java.util.Map;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Two requests with one code at the same moment: the check passes, the unique index does not. */
class ColorServiceImplTests {

    private static final ColorRequestDto REQUEST = new ColorRequestDto("emerald", "#046307", 0,
            Map.of("en", new ColorTranslationDto("Emerald")));

    private final ColorRepository repository = mock(ColorRepository.class);
    private final ColorServiceImpl service = new ColorServiceImpl(
            repository, mock(ProductVariantRepository.class),
            mock(ProductImageRepository.class), mock(ColorMapper.class),
            mock(ColorLocalizer.class));

    @Test
    void codeTakenByAConcurrentRequestIsAConflict() {
        when(repository.saveAndFlush(any())).thenThrow(violation("ux_colors_code"));

        assertThatThrownBy(() -> service.create(REQUEST))
                .isInstanceOf(ConflictException.class)
                .hasMessage("color.code-taken [" + REQUEST.code() + "]");
    }

    @Test
    void anotherViolationIsNotHidden() {
        DataIntegrityViolationException other = violation("ck_colors_code");
        when(repository.saveAndFlush(any())).thenThrow(other);

        assertThatThrownBy(() -> service.create(REQUEST)).isSameAs(other);
    }

    private static DataIntegrityViolationException violation(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("violation", new SQLException(), constraintName));
    }
}
