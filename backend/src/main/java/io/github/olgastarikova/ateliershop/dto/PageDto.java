package io.github.olgastarikova.ateliershop.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * One page of a list. Our own type instead of Spring's Page: its JSON is not a stable
 * contract (Spring Data warns about serializing PageImpl), this one is.
 */
public record PageDto<T>(
        List<T> content,
        @Schema(description = "zero-based page number")
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <S, T> PageDto<T> of(Page<S> page, Function<S, T> mapper) {
        return new PageDto<>(
                page.getContent().stream().map(mapper).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
