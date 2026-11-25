package studio.gavrilova.shop.mapper;

import org.mapstruct.Mapper;
import studio.gavrilova.shop.config.MapperConfig;
import studio.gavrilova.shop.dto.category.CategoryAdminDto;
import studio.gavrilova.shop.dto.category.CategoryTranslationDto;
import studio.gavrilova.shop.model.Category;
import studio.gavrilova.shop.model.CategoryTranslation;

/**
 * Admin DTOs only. Public DTOs depend on the request language and on the tree
 * (breadcrumbs, effective flags), so CategoryServiceImpl builds them itself.
 */
@Mapper(config = MapperConfig.class)
public interface CategoryMapper {

    /** The effective flag is computed from the ancestors, the entity does not know it. */
    CategoryAdminDto toAdminDto(Category category, boolean madeToOrderEffective);

    CategoryTranslationDto toDto(CategoryTranslation translation);
}
