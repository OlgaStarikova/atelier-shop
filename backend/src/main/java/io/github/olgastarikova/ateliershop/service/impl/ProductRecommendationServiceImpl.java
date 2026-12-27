package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.exception.ErrorMessage;
import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductRecommendation;
import io.github.olgastarikova.ateliershop.repository.ProductRecommendationRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import io.github.olgastarikova.ateliershop.service.ProductRecommendationService;
import io.github.olgastarikova.ateliershop.service.ProductService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Locks the rows of all products involved in one query, in the order of their ids: two lists
 * that name each other's products do not deadlock, and none of the products can be deleted
 * meanwhile. Groups are not changed, so the lock of ProductGroups is not needed.
 */
@Service
@RequiredArgsConstructor
public class ProductRecommendationServiceImpl implements ProductRecommendationService {

    private final ProductRepository productRepository;
    private final ProductRecommendationRepository recommendationRepository;
    private final ProductService productService;

    @Override
    @Transactional
    public ProductAdminDto replace(Long id, List<Long> recommendedIds) {
        Set<Long> involved = Stream.concat(Stream.of(id), recommendedIds.stream())
                .collect(Collectors.toSet());
        Map<Long, Product> products = productRepository.findAllByIdForUpdate(involved).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Product product = products.get(id);
        if (product == null) {
            throw new EntityNotFoundException(ErrorMessage.PRODUCT_NOT_FOUND, id);
        }
        check(id, recommendedIds, products.keySet());
        recommendationRepository.deleteList(id);
        List<ProductRecommendation> list = new ArrayList<>();
        for (Long recommendedId : recommendedIds) {
            list.add(new ProductRecommendation(
                    product, products.get(recommendedId), list.size()));
        }
        recommendationRepository.saveAllAndFlush(list);
        return productService.getForAdmin(id);
    }

    private static void check(Long id, List<Long> recommendedIds, Set<Long> existing) {
        if (recommendedIds.contains(id)) {
            throw new BadRequestException(ErrorMessage.PRODUCT_RECOMMEND_ITSELF, id);
        }
        Set<Long> seen = new HashSet<>();
        for (Long recommendedId : recommendedIds) {
            if (!seen.add(recommendedId)) {
                throw new BadRequestException(
                        ErrorMessage.PRODUCT_RECOMMENDED_TWICE, recommendedId);
            }
        }
        for (Long recommendedId : recommendedIds) {
            if (!existing.contains(recommendedId)) {
                throw new BadRequestException(ErrorMessage.PRODUCT_NOT_FOUND, recommendedId);
            }
        }
    }
}
