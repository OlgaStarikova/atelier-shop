package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.product.ImagePlaceDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductImageDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.exception.ErrorMessage;
import io.github.olgastarikova.ateliershop.model.Color;
import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductImage;
import io.github.olgastarikova.ateliershop.repository.ColorRepository;
import io.github.olgastarikova.ateliershop.repository.ProductImageRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import io.github.olgastarikova.ateliershop.service.PhotoStorage;
import io.github.olgastarikova.ateliershop.service.ProductImageService;
import io.github.olgastarikova.ateliershop.service.ProductService;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Every write locks the product row first, as ProductVariantServiceImpl does. Files are sent
 * to the storage without a lock, and deleted from it only after the commit.
 */
@Service
public class ProductImageServiceImpl implements ProductImageService {

    /** The same number is in ImagesRequestDto. */
    private static final int MAX_IMAGES = 20;

    private final ProductImageRepository imageRepository;
    private final ProductRepository productRepository;
    private final ColorRepository colorRepository;
    private final PhotoStorage storage;
    private final ProductService productService;
    private final TransactionTemplate transaction;

    public ProductImageServiceImpl(ProductImageRepository imageRepository,
                                   ProductRepository productRepository,
                                   ColorRepository colorRepository,
                                   PhotoStorage storage,
                                   ProductService productService,
                                   PlatformTransactionManager transactionManager) {
        this.imageRepository = imageRepository;
        this.productRepository = productRepository;
        this.colorRepository = colorRepository;
        this.storage = storage;
        this.productService = productService;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Not transactional as a whole: a slow upload must not hold the product row. */
    @Override
    public ProductImageDto upload(Long productId, byte[] file, Long colorId) {
        // most mistakes are found here, before the file is sent
        if (!productRepository.existsById(productId)) {
            throw productNotFound(productId);
        }
        PhotoType type = PhotoType.of(file).orElseThrow(
                () -> new BadRequestException(ErrorMessage.IMAGE_UNSUPPORTED_TYPE));
        if (colorId != null && !colorRepository.existsById(colorId)) {
            throw colorNotFound(colorId);
        }
        checkLimit(productId);
        String key = "products/" + UUID.randomUUID() + "." + type.extension();
        try {
            storage.save(key, file, type.contentType());
            return transaction.execute(status -> add(productId, key, colorId));
        } catch (RuntimeException e) {
            // also after a failed save: the storage may have the file and be late to answer
            storage.delete(List.of(key));
            throw e;
        }
    }

    @Override
    @Transactional
    public ProductAdminDto arrange(Long productId, List<ImagePlaceDto> places) {
        lockProduct(productId);
        Map<Long, ProductImage> images = imageRepository.findAllOf(List.of(productId)).stream()
                .collect(Collectors.toMap(ProductImage::getId, Function.identity()));
        checkListed(places, images.keySet());
        Map<Long, Color> colors = lockColors(places);
        if (places.size() < images.size()) {
            throw new ConflictException(ErrorMessage.IMAGE_LIST_INCOMPLETE);
        }
        for (int i = 0; i < places.size(); i++) {
            ProductImage image = images.get(places.get(i).id());
            Long colorId = places.get(i).colorId();
            image.setSortOrder(i);
            image.setColor(colorId == null ? null : colors.get(colorId));
        }
        imageRepository.flush();
        return productService.getForAdmin(productId);
    }

    @Override
    @Transactional
    public void delete(Long productId, Long imageId) {
        Product product = lockProduct(productId);
        // a photo of another product is not found either
        ProductImage image = imageRepository.findByIdAndProductId(imageId, productId).orElseThrow(
                () -> new EntityNotFoundException(ErrorMessage.IMAGE_NOT_FOUND, imageId));
        imageRepository.delete(image);
        // the query flushes the deletion first, so the deleted photo is not counted
        if (product.isPublished() && !imageRepository.existsByProductId(productId)) {
            product.setPublished(false);
        }
        storage.deleteAfterCommit(List.of(image.getStorageKey()));
    }

    /** The checks again: the product, the color or the photos may have changed meanwhile. */
    private ProductImageDto add(Long productId, String key, Long colorId) {
        ProductImage image = new ProductImage();
        image.setProduct(lockProduct(productId));
        if (colorId != null) {
            // a shared lock: the color cannot be deleted until this photo is committed
            image.setColor(colorRepository.findByIdForShare(colorId)
                    .orElseThrow(() -> colorNotFound(colorId)));
        }
        checkLimit(productId);
        image.setStorageKey(key);
        image.setSortOrder(imageRepository.findLastSortOrder(productId) + 1);
        imageRepository.saveAndFlush(image);
        return new ProductImageDto(image.getId(), storage.url(key), colorId);
    }

    private Product lockProduct(Long productId) {
        return productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> productNotFound(productId));
    }

    private void checkLimit(Long productId) {
        if (imageRepository.countByProductId(productId) >= MAX_IMAGES) {
            throw new ConflictException(ErrorMessage.IMAGE_LIMIT_REACHED, MAX_IMAGES);
        }
    }

    private static void checkListed(List<ImagePlaceDto> places, Set<Long> existing) {
        Set<Long> seen = new HashSet<>();
        for (ImagePlaceDto place : places) {
            if (!seen.add(place.id())) {
                throw new BadRequestException(ErrorMessage.IMAGE_LISTED_TWICE, place.id());
            }
        }
        for (ImagePlaceDto place : places) {
            if (!existing.contains(place.id())) {
                throw new BadRequestException(ErrorMessage.IMAGE_NOT_FOUND, place.id());
            }
        }
    }

    /** Shared locks in the order of ids: none of the colors can be deleted meanwhile. */
    private Map<Long, Color> lockColors(List<ImagePlaceDto> places) {
        List<Long> ids = places.stream().map(ImagePlaceDto::colorId)
                .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Color> colors = colorRepository.findAllByIdForShare(ids).stream()
                .collect(Collectors.toMap(Color::getId, Function.identity()));
        for (Long id : ids) {
            if (!colors.containsKey(id)) {
                throw colorNotFound(id);
            }
        }
        return colors;
    }

    private static EntityNotFoundException productNotFound(Long id) {
        return new EntityNotFoundException(ErrorMessage.PRODUCT_NOT_FOUND, id);
    }

    private static BadRequestException colorNotFound(Long id) {
        return new BadRequestException(ErrorMessage.COLOR_NOT_FOUND, id);
    }
}
