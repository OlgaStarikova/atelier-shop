package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.category.CategoryAdminDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryRequestDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryTreeDto;
import java.util.List;

public interface CategoryService {

    /** The whole menu tree in the request language, siblings by sort order, then name. */
    List<CategoryTreeDto> getTree();

    /** A category page with breadcrumbs and direct children; 404 if not found. */
    CategoryDto getBySlug(String slug);

    CategoryAdminDto getForAdmin(Long id);

    /** 400 for an unknown parent, 409 for a taken slug or a parent that has products. */
    CategoryAdminDto create(CategoryRequestDto request);

    /** Full replacement; additionally 409 when moving a category under itself. */
    CategoryAdminDto update(Long id, CategoryRequestDto request);

    /** Soft delete; 409 while the category has subcategories or products. */
    void delete(Long id);
}
