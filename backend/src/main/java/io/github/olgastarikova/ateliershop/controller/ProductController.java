package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.PageDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductCardDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductRequestDto;
import io.github.olgastarikova.ateliershop.i18n.Localized;
import io.github.olgastarikova.ateliershop.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reading published products is public (SecurityConfig: GET /products and /products/{slug}),
 * drafts, writing and the admin view need the ADMIN role.
 */
@Tag(name = "Products", description = "Catalog products: public list and card, admin editing")
@RestController
@RequestMapping("/products")
@RequiredArgsConstructor
public class ProductController {

    /** Far beyond the real catalog; keeps page * size within int, or the query fails with 500. */
    private static final int MAX_PAGE = 10_000;

    private final ProductService productService;

    @Operation(summary = "Get a page of published products, newest first",
            description = "Filters and sorting come later.")
    @SecurityRequirements
    @Localized
    @GetMapping
    public PageDto<ProductCardDto> getPage(
            @Parameter(description = "zero-based page number, up to 10000")
            @RequestParam(defaultValue = "0") @Min(0) @Max(MAX_PAGE) int page,
            @Parameter(description = "products per page, 1–100")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return productService.getPage(PageRequest.of(page, size));
    }

    @Operation(summary = "Get the newest products for the home page",
            description = "One product per model; older ones fill the list up when there are few"
                    + " new ones (isNew tells them apart). Sold out products stay.")
    @SecurityRequirements
    @Localized
    @GetMapping("/new")
    public List<ProductCardDto> getNew(
            @Parameter(description = "how many products at most, 1–24")
            @RequestParam(defaultValue = "8") @Min(1) @Max(24) int limit) {
        return productService.getNew(limit);
    }

    @Operation(summary = "Get a product page", description = "404 for a draft or deleted product.")
    @SecurityRequirements
    @Localized
    @GetMapping("/{slug}")
    public ProductDto getBySlug(@PathVariable String slug) {
        return productService.getBySlug(slug);
    }

    @Operation(summary = "Get a product for editing (all translations, drafts too)")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}/admin")
    public ProductAdminDto getForAdmin(@PathVariable Long id) {
        return productService.getForAdmin(id);
    }

    @Operation(summary = "Create a product (as a draft)",
            description = "400 for an unknown category or invalid fields,"
                    + " 409 for a category with subcategories or a taken slug.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductAdminDto create(@Valid @RequestBody ProductRequestDto request) {
        return productService.create(request);
    }

    @Operation(summary = "Replace a product",
            description = "Every field is sent; translations not in the request are removed."
                    + " Publication is not changed: use publish / unpublish.")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ProductAdminDto update(@PathVariable Long id,
                                  @Valid @RequestBody ProductRequestDto request) {
        return productService.update(id, request);
    }

    @Operation(summary = "Delete a product",
            description = "Its variants are deleted too, and it leaves its group.")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        productService.delete(id);
    }

    @Operation(summary = "Publish a product",
            description = "The first publication date is set once and kept."
                    + " 409 if the product is not ready: it needs a default"
                    + " translation, at least one variant and one photo.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/publish")
    public ProductAdminDto publish(@PathVariable Long id) {
        return productService.publish(id);
    }

    @Operation(summary = "Hide a product from the catalog")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/unpublish")
    public ProductAdminDto unpublish(@PathVariable Long id) {
        return productService.unpublish(id);
    }
}
