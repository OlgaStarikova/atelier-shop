package io.github.olgastarikova.ateliershop.mapper;

import io.github.olgastarikova.ateliershop.config.MapperConfig;
import io.github.olgastarikova.ateliershop.dto.category.CategoryAdminDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryTranslationDto;
import io.github.olgastarikova.ateliershop.model.Category;
import io.github.olgastarikova.ateliershop.model.CategoryTranslation;
import org.mapstruct.Mapper;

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
