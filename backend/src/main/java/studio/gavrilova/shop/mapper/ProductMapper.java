package studio.gavrilova.shop.mapper;

import java.util.List;
import org.mapstruct.Mapper;
import studio.gavrilova.shop.config.MapperConfig;
import studio.gavrilova.shop.dto.category.CategoryRefDto;
import studio.gavrilova.shop.dto.product.ProductAdminDto;
import studio.gavrilova.shop.dto.product.ProductTranslationDto;
import studio.gavrilova.shop.model.Product;
import studio.gavrilova.shop.model.ProductTranslation;

/**
 * Admin DTOs only. Public DTOs depend on the request language and on the category tree,
 * so ProductServiceImpl builds them itself.
 */
@Mapper(config = MapperConfig.class)
public interface ProductMapper {

    /** The effective flag and its reasons come from the category tree. */
    ProductAdminDto toAdminDto(Product product, boolean madeToOrderEffective,
                               List<CategoryRefDto> madeToOrderBlockedBy);

    ProductTranslationDto toDto(ProductTranslation translation);
}
