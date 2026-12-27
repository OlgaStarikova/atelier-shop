package io.github.olgastarikova.ateliershop.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.olgastarikova.ateliershop.model.Category;
import java.util.List;
import org.junit.jupiter.api.Test;

class CategoryTreeTests {

    // women → sport → running; men (made to order disabled) → classic
    private final Category women = category(1L, "women", null, true);
    private final Category sport = category(2L, "sport", women, true);
    private final Category running = category(3L, "running", sport, true);
    private final Category men = category(4L, "men", null, false);
    private final Category classic = category(5L, "classic", men, true);

    private final CategoryTree tree =
            new CategoryTree(List.of(running, classic, women, men, sport));

    @Test
    void indexesRootsAndChildren() {
        assertThat(tree.roots()).containsExactlyInAnyOrder(women, men);
        assertThat(tree.children(1L)).containsExactly(sport);
        assertThat(tree.children(3L)).isEmpty();
        assertThat(tree.find(5L)).contains(classic);
        assertThat(tree.findBySlug("running")).contains(running);
        assertThat(tree.findBySlug("missing")).isEmpty();
    }

    @Test
    void pathGoesFromRootToCategory() {
        assertThat(tree.path(running)).containsExactly(women, sport, running);
        assertThat(tree.path(women)).containsExactly(women);
    }

    @Test
    void madeToOrderIsDisabledByAnyAncestor() {
        assertThat(tree.madeToOrderEffective(running)).isTrue();
        assertThat(tree.madeToOrderEffective(men)).isFalse();
        assertThat(tree.madeToOrderEffective(classic)).isFalse();
    }

    @Test
    void newCategoryNotInTreeUsesItsParent() {
        Category draft = category(null, "new", men, true);

        assertThat(tree.madeToOrderEffective(draft)).isFalse();
        assertThat(tree.path(draft)).containsExactly(men, draft);
    }

    @Test
    void detectsSelfAndDescendants() {
        assertThat(tree.isSelfOrDescendant(1L, 1L)).isTrue();
        assertThat(tree.isSelfOrDescendant(3L, 1L)).isTrue();
        assertThat(tree.isSelfOrDescendant(1L, 3L)).isFalse();
        assertThat(tree.isSelfOrDescendant(5L, 1L)).isFalse();
        assertThat(tree.isSelfOrDescendant(99L, 1L)).isFalse();
    }

    @Test
    void siblingBranchesAreEverythingBelowTheParent() {
        Category yoga = category(6L, "yoga", women, true);
        CategoryTree bigger = new CategoryTree(List.of(running, classic, women, men, sport, yoga));

        assertThat(bigger.withSiblingBranches(6L)).containsExactlyInAnyOrder(1L, 2L, 3L, 6L);
        assertThat(bigger.withSiblingBranches(1L)).containsExactly(1L);
    }

    @Test
    void madeToOrderIdsNeedEveryAncestorToAllowIt() {
        assertThat(tree.madeToOrderIds()).containsExactlyInAnyOrder(1L, 2L, 3L);
    }

    @Test
    void cycleInBrokenDataDoesNotHang() {
        Category first = category(10L, "a", null, true);
        Category second = category(11L, "b", first, true);
        first.setParent(second);

        CategoryTree broken = new CategoryTree(List.of(first, second));

        assertThat(broken.path(first)).hasSizeLessThanOrEqualTo(3);
    }

    private static Category category(Long id, String slug, Category parent, boolean madeToOrder) {
        Category category = new Category();
        category.setId(id);
        category.setSlug(slug);
        category.setParent(parent);
        category.setMadeToOrderAllowed(madeToOrder);
        return category;
    }
}
