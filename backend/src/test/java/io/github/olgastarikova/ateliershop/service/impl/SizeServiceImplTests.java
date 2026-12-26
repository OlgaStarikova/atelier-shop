package io.github.olgastarikova.ateliershop.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.olgastarikova.ateliershop.dto.size.SizeRequestDto;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.mapper.SizeMapper;
import io.github.olgastarikova.ateliershop.repository.ProductVariantRepository;
import io.github.olgastarikova.ateliershop.repository.SizeRepository;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Two requests with one code at the same moment: the check passes, the unique index does not. */
class SizeServiceImplTests {

    private static final SizeRequestDto REQUEST = new SizeRequestDto("XS", 5);

    private final SizeRepository repository = mock(SizeRepository.class);
    private final SizeServiceImpl service = new SizeServiceImpl(
            repository, mock(ProductVariantRepository.class), mock(SizeMapper.class));

    @Test
    void codeTakenByAConcurrentRequestIsAConflict() {
        when(repository.saveAndFlush(any())).thenThrow(violation("ux_sizes_code"));

        assertThatThrownBy(() -> service.create(REQUEST))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Code is already used by another size: " + REQUEST.code());
    }

    @Test
    void anotherViolationIsNotHidden() {
        DataIntegrityViolationException other = violation("ck_sizes_code");
        when(repository.saveAndFlush(any())).thenThrow(other);

        assertThatThrownBy(() -> service.create(REQUEST)).isSameAs(other);
    }

    private static DataIntegrityViolationException violation(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("violation", new SQLException(), constraintName));
    }
}
