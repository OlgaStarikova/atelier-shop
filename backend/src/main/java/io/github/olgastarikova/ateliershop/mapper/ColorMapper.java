package io.github.olgastarikova.ateliershop.mapper;

import io.github.olgastarikova.ateliershop.config.MapperConfig;
import io.github.olgastarikova.ateliershop.dto.color.ColorAdminDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorTranslationDto;
import io.github.olgastarikova.ateliershop.model.Color;
import io.github.olgastarikova.ateliershop.model.ColorTranslation;
import org.mapstruct.Mapper;

/** Admin DTOs only: the public one depends on the request language (ColorServiceImpl). */
@Mapper(config = MapperConfig.class)
public interface ColorMapper {

    ColorAdminDto toAdminDto(Color color);

    ColorTranslationDto toDto(ColorTranslation translation);
}
