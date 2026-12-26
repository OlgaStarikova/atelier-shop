package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.product.VariantAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.VariantRequestDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.ConstraintViolations;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.mapper.ProductVariantMapper;
import io.github.olgastarikova.ateliershop.model.Color;
import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductVariant;
import io.github.olgastarikova.ateliershop.model.Size;
import io.github.olgastarikova.ateliershop.repository.ColorRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import io.github.olgastarikova.ateliershop.repository.ProductVariantRepository;
import io.github.olgastarikova.ateliershop.repository.SizeRepository;
import io.github.olgastarikova.ateliershop.service.ProductVariantService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every write locks the product row first, as ProductServiceImpl does: variants of one product
 * and its publication change one request at a time.
 */
@Service
@RequiredArgsConstructor
public class ProductVariantServiceImpl implements ProductVariantService {

    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final SizeRepository sizeRepository;
    private final ColorRepository colorRepository;
    private final ProductVariantMapper variantMapper;

    @Override
    @Transactional
    public VariantAdminDto create(Long productId, VariantRequestDto request) {
        Product product = lockProduct(productId);
        // shared locks: the size and color cannot be deleted until this variant is committed
        Size size = sizeRepository.findByIdForShare(request.sizeId()).orElseThrow(
                () -> new BadRequestException("Size not found: " + request.sizeId()));
        Color color = colorRepository.findByIdForShare(request.colorId()).orElseThrow(
                () -> new BadRequestException("Color not found: " + request.colorId()));
        if (variantRepository.existsByProductIdAndSizeIdAndColorId(
                productId, size.getId(), color.getId())) {
            throw new ConflictException("The product already has a variant with size "
                    + size.getCode() + " and color " + color.getCode());
        }
        if (request.sku() != null && variantRepository.existsBySku(request.sku())) {
            throw skuTaken(request.sku());
        }
        ProductVariant variant = new ProductVariant();
        variant.setProduct(product);
        variant.setSize(size);
        variant.setColor(color);
        apply(variant, request);
        saveAndFlush(variant);
        return variantMapper.toAdminDto(variant);
    }

    @Override
    @Transactional
    public VariantAdminDto update(Long productId, Long variantId, VariantRequestDto request) {
        lockProduct(productId);
        ProductVariant variant = findOrThrow(productId, variantId);
        Size size = variant.getSize();
        Color color = variant.getColor();
        if (!size.getId().equals(request.sizeId()) || !color.getId().equals(request.colorId())) {
            throw new ConflictException("The size and color of an existing variant cannot be"
                    + " changed (current: size " + size.getCode()
                    + ", color " + color.getCode() + ")");
        }
        if (request.sku() != null
                && variantRepository.existsBySkuAndIdNot(request.sku(), variantId)) {
            throw skuTaken(request.sku());
        }
        apply(variant, request);
        saveAndFlush(variant);
        return variantMapper.toAdminDto(variant);
    }

    @Override
    @Transactional
    public void delete(Long productId, Long variantId) {
        Product product = lockProduct(productId);
        findOrThrow(productId, variantId).setDeleted(true);
        // the query flushes the flag first, so the deleted variant is not counted
        if (product.isPublished() && !variantRepository.existsByProductId(productId)) {
            product.setPublished(false);
        }
    }

    private Product lockProduct(Long productId) {
        return productRepository.findByIdForUpdate(productId).orElseThrow(
                () -> new EntityNotFoundException("Product not found: " + productId));
    }

    /** A variant of another product is not found either. */
    private ProductVariant findOrThrow(Long productId, Long variantId) {
        return variantRepository.findByIdAndProductId(variantId, productId).orElseThrow(
                () -> new EntityNotFoundException("Variant not found: " + variantId));
    }

    private static void apply(ProductVariant variant, VariantRequestDto request) {
        variant.setStock(request.stock());
        variant.setSku(request.sku());
    }

    private void saveAndFlush(ProductVariant variant) {
        try {
            variantRepository.saveAndFlush(variant);
        } catch (DataIntegrityViolationException e) {
            // the same SKU saved at the same moment in another product; the size and color pair
            // cannot get here: the product row is locked
            if (ConstraintViolations.isViolated(e, "ux_product_variants_sku")) {
                throw skuTaken(variant.getSku());
            }
            throw e;
        }
    }

    private static ConflictException skuTaken(String sku) {
        return new ConflictException("SKU is already used by another variant: " + sku);
    }
}
