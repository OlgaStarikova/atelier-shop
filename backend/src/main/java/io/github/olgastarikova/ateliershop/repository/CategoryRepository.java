package io.github.olgastarikova.ateliershop.repository;

import io.github.olgastarikova.ateliershop.model.Category;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    /** The whole tree with names in one query: the tree is small and always needed whole. */
    @EntityGraph(attributePaths = "translations")
    List<Category> findAllWithTranslationsBy();

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    boolean existsByParentId(Long parentId);
}
