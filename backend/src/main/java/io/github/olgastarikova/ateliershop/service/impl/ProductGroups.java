package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.model.ProductGroup;
import io.github.olgastarikova.ateliershop.repository.ProductGroupRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Who belongs to which group. Such changes go one at a time: {@link #lock} comes first, before
 * any product row, otherwise two requests could wait for each other forever.
 */
@Component
@RequiredArgsConstructor
class ProductGroups {

    /** Any constant; no other advisory locks are used. */
    private static final long LOCK_KEY = 26;

    private final ProductGroupRepository groupRepository;
    private final ProductRepository productRepository;

    void lock() {
        groupRepository.lock(LOCK_KEY);
    }

    /** Puts the products into the group, or into a new one if it is null. */
    void join(ProductGroup group, List<Long> productIds) {
        productRepository.setGroup(
                group == null ? groupRepository.save(new ProductGroup()) : group, productIds);
    }

    /**
     * Takes the product out of its group; a group of one product is no group, so the last one
     * leaves too. Needs {@link #lock}. False if the product had no group.
     */
    boolean leave(Long productId) {
        Long groupId = productRepository.findGroupId(productId).orElse(null);
        if (groupId == null) {
            return false;
        }
        List<Long> members = productRepository.findIdsInGroup(groupId);
        boolean dissolved = members.size() <= 2;
        List<Long> leaving = dissolved ? members : List.of(productId);
        productRepository.findAllByIdForUpdate(leaving);
        productRepository.setGroup(null, leaving);
        if (dissolved) {
            groupRepository.deleteById(groupId);
        }
        return true;
    }
}
