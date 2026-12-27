package io.github.olgastarikova.ateliershop.service;

import io.github.olgastarikova.ateliershop.dto.product.ImagePlaceDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductImageDto;
import java.util.List;

public interface ProductImageService {

    /** The new photo becomes the last one. */
    ProductImageDto upload(Long productId, byte[] file, Long colorId);

    /** New order and colors of all photos of the product. */
    ProductAdminDto arrange(Long productId, List<ImagePlaceDto> places);

    /** Deleting the last photo unpublishes the product. */
    void delete(Long productId, Long imageId);
}
