package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.color.ColorAdminDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorRequestDto;
import java.util.List;

public interface ColorService {

    /** The whole dictionary by sort order, then name in the request language. */
    List<ColorDto> getAll();

    ColorAdminDto getForAdmin(Long id);

    /** 409 for a taken code. */
    ColorAdminDto create(ColorRequestDto request);

    /** Full replacement; 409 if the code differs from the saved one. */
    ColorAdminDto update(Long id, ColorRequestDto request);

    /** Soft delete; the code becomes free. 409 if a product variant uses the color. */
    void delete(Long id);
}
