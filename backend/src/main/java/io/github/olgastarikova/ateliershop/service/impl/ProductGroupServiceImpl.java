package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.exception.ErrorMessage;
import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductGroup;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import io.github.olgastarikova.ateliershop.service.ProductGroupService;
import io.github.olgastarikova.ateliershop.service.ProductService;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductGroupServiceImpl implements ProductGroupService {

    private final ProductGroups productGroups;
    private final ProductRepository productRepository;
    private final ProductService productService;

    @Override
    @Transactional
    public ProductAdminDto link(Long id, Long otherId) {
        productGroups.lock();
        Map<Long, Product> products = productRepository
                .findAllByIdForUpdate(List.of(id, otherId)).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Product product = products.get(id);
        if (product == null) {
            throw notFound(id);
        }
        if (id.equals(otherId)) {
            throw new BadRequestException(ErrorMessage.PRODUCT_LINK_TO_ITSELF, id);
        }
        Product other = products.get(otherId);
        if (other == null) {
            throw new BadRequestException(ErrorMessage.PRODUCT_NOT_FOUND, otherId);
        }
        ProductGroup group = product.getGroup();
        ProductGroup otherGroup = other.getGroup();
        if (group == null || otherGroup == null) {
            productGroups.join(group == null ? otherGroup : group, List.of(id, otherId));
        } else if (!group.getId().equals(otherGroup.getId())) {
            throw new ConflictException(
                    ErrorMessage.PRODUCT_ALREADY_LINKED, product.getSlug(), other.getSlug());
        }
        return productService.getForAdmin(id);
    }

    @Override
    @Transactional
    public void unlink(Long id) {
        productGroups.lock();
        if (!productRepository.existsById(id)) {
            throw notFound(id);
        }
        if (!productGroups.leave(id)) {
            throw new EntityNotFoundException(ErrorMessage.PRODUCT_NOT_LINKED, id);
        }
    }

    private static EntityNotFoundException notFound(Long id) {
        return new EntityNotFoundException(ErrorMessage.PRODUCT_NOT_FOUND, id);
    }
}
