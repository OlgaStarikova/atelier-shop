package io.github.olgastarikova.ateliershop.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.olgastarikova.ateliershop.dto.product.VariantRequestDto;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.mapper.ProductVariantMapper;
import io.github.olgastarikova.ateliershop.model.Color;
import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductVariant;
import io.github.olgastarikova.ateliershop.model.Size;
import io.github.olgastarikova.ateliershop.repository.ColorRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import io.github.olgastarikova.ateliershop.repository.ProductVariantRepository;
import io.github.olgastarikova.ateliershop.repository.SizeRepository;
import java.sql.SQLException;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Two products get one SKU at the same moment: the check passes, the unique index does not. */
class ProductVariantServiceImplTests {

    private static final VariantRequestDto REQUEST = new VariantRequestDto(2L, 3L, 4, "A-1");

    private final ProductVariantRepository variants = mock(ProductVariantRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final SizeRepository sizes = mock(SizeRepository.class);
    private final ColorRepository colors = mock(ColorRepository.class);
    private final ProductVariantServiceImpl service = new ProductVariantServiceImpl(
            variants, products, sizes, colors, mock(ProductVariantMapper.class));

    @BeforeEach
    void savedData() {
        Size size = new Size();
        size.setId(2L);
        Color color = new Color();
        color.setId(3L);
        ProductVariant variant = new ProductVariant();
        variant.setSize(size);
        variant.setColor(color);
        when(products.findByIdForUpdate(1L)).thenReturn(Optional.of(new Product()));
        when(sizes.findByIdForShare(2L)).thenReturn(Optional.of(size));
        when(colors.findByIdForShare(3L)).thenReturn(Optional.of(color));
        when(variants.findByIdAndProductId(7L, 1L)).thenReturn(Optional.of(variant));
    }

    @Test
    void skuTakenByAConcurrentRequestIsAConflict() {
        when(variants.saveAndFlush(any())).thenThrow(violation("ux_product_variants_sku"));

        assertThatThrownBy(() -> service.create(1L, REQUEST))
                .isInstanceOf(ConflictException.class)
                .hasMessage("SKU is already used by another variant: A-1");
        assertThatThrownBy(() -> service.update(1L, 7L, REQUEST))
                .isInstanceOf(ConflictException.class)
                .hasMessage("SKU is already used by another variant: A-1");
    }

    @Test
    void anotherViolationIsNotHidden() {
        DataIntegrityViolationException other = violation("ck_product_variants_stock");
        when(variants.saveAndFlush(any())).thenThrow(other);

        assertThatThrownBy(() -> service.create(1L, REQUEST)).isSameAs(other);
        assertThatThrownBy(() -> service.update(1L, 7L, REQUEST)).isSameAs(other);
    }

    private static DataIntegrityViolationException violation(String constraintName) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("violation", new SQLException(), constraintName));
    }
}
