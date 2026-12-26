package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.size.SizeAdminDto;
import io.github.olgastarikova.ateliershop.dto.size.SizeDto;
import io.github.olgastarikova.ateliershop.dto.size.SizeRequestDto;
import java.util.List;

public interface SizeService {

    /** The whole dictionary by sort order, then code. */
    List<SizeDto> getAll();

    SizeAdminDto getForAdmin(Long id);

    /** 409 for a taken code. */
    SizeAdminDto create(SizeRequestDto request);

    /** Full replacement; 409 if the code differs from the saved one. */
    SizeAdminDto update(Long id, SizeRequestDto request);

    /** Soft delete; the code becomes free. 409 if a product variant uses the size. */
    void delete(Long id);
}
