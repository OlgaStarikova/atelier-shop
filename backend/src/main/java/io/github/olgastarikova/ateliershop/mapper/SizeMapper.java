package io.github.olgastarikova.ateliershop.mapper;

import io.github.olgastarikova.ateliershop.config.MapperConfig;
import io.github.olgastarikova.ateliershop.dto.size.SizeAdminDto;
import io.github.olgastarikova.ateliershop.dto.size.SizeDto;
import io.github.olgastarikova.ateliershop.model.Size;
import org.mapstruct.Mapper;

@Mapper(config = MapperConfig.class)
public interface SizeMapper {

    SizeDto toDto(Size size);

    SizeAdminDto toAdminDto(Size size);
}
