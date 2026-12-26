package io.github.olgastarikova.ateliershop.mapper;

import io.github.olgastarikova.ateliershop.config.MapperConfig;
import io.github.olgastarikova.ateliershop.dto.product.VariantAdminDto;
import io.github.olgastarikova.ateliershop.model.ProductVariant;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Admin DTO only: the public one depends on the made-to-order flag (ProductServiceImpl). */
@Mapper(config = MapperConfig.class)
public interface ProductVariantMapper {

    @Mapping(target = "sizeId", source = "size.id")
    @Mapping(target = "sizeCode", source = "size.code")
    @Mapping(target = "colorId", source = "color.id")
    @Mapping(target = "colorCode", source = "color.code")
    VariantAdminDto toAdminDto(ProductVariant variant);
}
