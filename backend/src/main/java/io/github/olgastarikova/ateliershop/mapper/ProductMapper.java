package io.github.olgastarikova.ateliershop.mapper;

import io.github.olgastarikova.ateliershop.config.MapperConfig;
import io.github.olgastarikova.ateliershop.dto.category.CategoryRefDto;
import io.github.olgastarikova.ateliershop.dto.product.OtherFabricAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductImageDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductTranslationDto;
import io.github.olgastarikova.ateliershop.dto.product.RecommendationAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.VariantAdminDto;
import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductTranslation;
import java.util.List;
import org.mapstruct.Mapper;

/**
 * Admin DTOs only. Public DTOs depend on the request language and on the category tree,
 * so ProductServiceImpl builds them itself.
 */
@Mapper(config = MapperConfig.class)
public interface ProductMapper {

    /** The effective flag and its reasons come from the category tree. */
    ProductAdminDto toAdminDto(Product product, boolean madeToOrderEffective,
                               List<CategoryRefDto> madeToOrderBlockedBy,
                               List<ProductImageDto> images,
                               List<VariantAdminDto> variants,
                               List<OtherFabricAdminDto> otherFabrics,
                               List<RecommendationAdminDto> recommendations);

    ProductTranslationDto toDto(ProductTranslation translation);
}
