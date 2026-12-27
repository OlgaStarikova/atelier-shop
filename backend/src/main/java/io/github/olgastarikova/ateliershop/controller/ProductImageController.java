package io.github.olgastarikova.ateliershop.controller;

import io.github.olgastarikova.ateliershop.dto.product.ImagesRequestDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductImageDto;
import io.github.olgastarikova.ateliershop.service.ProductImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Writing only: photos are read with their product (ProductController). */
@Tag(name = "Product photos", description = "Photos of a product, admin editing")
@RestController
@RequestMapping("/products/{id}/images")
@RequiredArgsConstructor
public class ProductImageController {

    private final ProductImageService imageService;

    @Operation(summary = "Add a photo to a product",
            description = "JPEG, PNG or WebP up to 10 MB, one per request; it becomes the last"
                    + " one. 409 if the product already has 20 photos, 413 if the file is too"
                    + " large, 503 if the photo storage does not work.")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ProductImageDto upload(
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "color in the photo; empty for a general photo")
            @RequestParam(required = false) Long colorId) throws IOException {
        return imageService.upload(id, file.getBytes(), colorId);
    }

    @Operation(summary = "Set the order and colors of the photos",
            description = "All photos of the product, the main one first. 400 for a repeated or"
                    + " unknown photo or an unknown color, 409 if some photo is missing.")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping
    public ProductAdminDto arrange(@PathVariable Long id,
                                   @Valid @RequestBody ImagesRequestDto request) {
        return imageService.arrange(id, request.images());
    }

    @Operation(summary = "Delete a photo",
            description = "Deleting the last photo of a published product also unpublishes the"
                    + " product: it disappears from the catalog.")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @PathVariable Long imageId) {
        imageService.delete(id, imageId);
    }
}
