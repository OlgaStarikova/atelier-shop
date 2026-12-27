package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.model.Category;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * All active categories, indexed for walking up and down the tree in memory.
 * Built from one query; the catalog has tens of categories, not thousands.
 */
final class CategoryTree {

    private final Map<Long, Category> byId = new HashMap<>();
    private final Map<Long, List<Category>> childrenById = new HashMap<>();
    private final List<Category> roots = new ArrayList<>();

    CategoryTree(List<Category> categories) {
        categories.forEach(category -> byId.put(category.getId(), category));
        for (Category category : categories) {
            Long parentId = category.getParentId();
            if (parentId == null) {
                roots.add(category);
            } else {
                childrenById.computeIfAbsent(parentId, id -> new ArrayList<>()).add(category);
            }
        }
    }

    Optional<Category> find(Long id) {
        return Optional.ofNullable(byId.get(id));
    }

    Optional<Category> findBySlug(String slug) {
        return byId.values().stream()
                .filter(category -> category.getSlug().equals(slug))
                .findFirst();
    }

    List<Category> roots() {
        return Collections.unmodifiableList(roots);
    }

    List<Category> children(Long id) {
        return Collections.unmodifiableList(childrenById.getOrDefault(id, List.of()));
    }

    /** The category itself and everything below its parent; a root category stands alone. */
    List<Long> withSiblingBranches(Long id) {
        Long parentId = find(id).map(Category::getParentId).orElse(null);
        return parentId == null ? List.of(id) : byId.keySet().stream()
                .filter(candidate -> isSelfOrDescendant(candidate, parentId))
                .toList();
    }

    List<Long> madeToOrderIds() {
        return byId.values().stream()
                .filter(this::madeToOrderEffective)
                .map(Category::getId)
                .toList();
    }

    /** From the root down to the category, inclusive. */
    List<Category> path(Category category) {
        List<Category> path = new ArrayList<>();
        ancestorsAndSelf(category).forEach(path::addFirst);
        return path;
    }

    /** Made to order only if the category and every ancestor allow it (TZ 2.2.6). */
    boolean madeToOrderEffective(Category category) {
        return ancestorsAndSelf(category).stream().allMatch(Category::isMadeToOrderAllowed);
    }

    /**
     * True if {@code candidateId} is {@code ancestorId} itself or somewhere below it:
     * moving the ancestor under such a category would make a cycle.
     */
    boolean isSelfOrDescendant(Long candidateId, Long ancestorId) {
        return find(candidateId)
                .map(candidate -> ancestorsAndSelf(candidate).stream()
                        .anyMatch(category -> category.getId().equals(ancestorId)))
                .orElse(false);
    }

    /**
     * Walks up by parent id. Works for a new category that is not in the tree yet.
     * The size limit guards against a cycle in broken data.
     */
    private List<Category> ancestorsAndSelf(Category category) {
        List<Category> chain = new ArrayList<>();
        chain.add(category);
        Category parent = byId.get(category.getParentId());
        while (parent != null && chain.size() <= byId.size()) {
            chain.add(parent);
            parent = byId.get(parent.getParentId());
        }
        return chain;
    }
}
