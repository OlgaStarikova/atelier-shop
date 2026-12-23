package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.category.CategoryAdminDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryRequestDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryTreeDto;
import io.github.olgastarikova.ateliershop.i18n.Localized;
import io.github.olgastarikova.ateliershop.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reading is public (SecurityConfig: GET /categories and /categories/{slug}),
 * writing and the admin view need the ADMIN role.
 */
@Tag(name = "Categories", description = "Catalog tree: public menu and admin editing")
@RestController
@RequestMapping("/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @Operation(summary = "Get the whole category tree (menu)")
    @SecurityRequirements
    @Localized
    @GetMapping
    public List<CategoryTreeDto> getTree() {
        return categoryService.getTree();
    }

    @Operation(summary = "Get a category page: breadcrumbs and subcategories")
    @SecurityRequirements
    @Localized
    @GetMapping("/{slug}")
    public CategoryDto getBySlug(@PathVariable String slug) {
        return categoryService.getBySlug(slug);
    }

    @Operation(summary = "Get a category for editing (all translations)")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}/admin")
    public CategoryAdminDto getForAdmin(@PathVariable Long id) {
        return categoryService.getForAdmin(id);
    }

    @Operation(summary = "Create a category",
            description = "400 for an unknown parent or missing default-language name,"
                    + " 409 if the slug is taken or the parent has products.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryAdminDto create(@Valid @RequestBody CategoryRequestDto request) {
        return categoryService.create(request);
    }

    @Operation(summary = "Replace a category",
            description = "Every field is sent; translations not in the request are removed."
                    + " 409 when moving a category under itself or its subcategory.")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public CategoryAdminDto update(@PathVariable Long id,
                                   @Valid @RequestBody CategoryRequestDto request) {
        return categoryService.update(id, request);
    }

    @Operation(summary = "Delete a category",
            description = "409 while it has subcategories or products.")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        categoryService.delete(id);
    }
}
