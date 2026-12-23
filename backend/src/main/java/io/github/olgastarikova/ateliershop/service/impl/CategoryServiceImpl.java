package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.dto.category.CategoryAdminDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryRefDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryRequestDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryTreeDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.i18n.TranslationResolver;
import io.github.olgastarikova.ateliershop.mapper.CategoryMapper;
import io.github.olgastarikova.ateliershop.model.Category;
import io.github.olgastarikova.ateliershop.model.CategoryTranslation;
import io.github.olgastarikova.ateliershop.repository.CategoryRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import io.github.olgastarikova.ateliershop.service.CategoryService;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final CategoryMapper categoryMapper;
    private final TranslationResolver translationResolver;

    @Override
    @Transactional(readOnly = true)
    public List<CategoryTreeDto> getTree() {
        CategoryTree tree = loadTree();
        Comparator<Category> order = siblingOrder();
        return tree.roots().stream()
                .sorted(order)
                .map(root -> toTreeDto(root, tree, order, true))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryDto getBySlug(String slug) {
        CategoryTree tree = loadTree();
        Category category = tree.findBySlug(slug)
                .orElseThrow(() -> new EntityNotFoundException("Category not found: " + slug));
        return new CategoryDto(
                category.getId(),
                category.getSlug(),
                name(category),
                tree.madeToOrderEffective(category),
                tree.path(category).stream().map(this::toRefDto).toList(),
                tree.children(category.getId()).stream()
                        .sorted(siblingOrder())
                        .map(this::toRefDto)
                        .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryAdminDto getForAdmin(Long id) {
        CategoryTree tree = loadTree();
        return toAdminDto(findOrThrow(tree, id), tree);
    }

    @Override
    @Transactional
    public CategoryAdminDto create(CategoryRequestDto request) {
        if (categoryRepository.existsBySlug(request.slug())) {
            throw slugTaken(request.slug());
        }
        CategoryTree tree = loadTree();
        Category category = new Category();
        apply(category, request, findParent(tree, request.parentId()));
        saveAndFlush(category);
        return toAdminDto(category, tree);
    }

    @Override
    @Transactional
    public CategoryAdminDto update(Long id, CategoryRequestDto request) {
        CategoryTree tree = loadTree();
        Category category = findOrThrow(tree, id);
        if (categoryRepository.existsBySlugAndIdNot(request.slug(), id)) {
            throw slugTaken(request.slug());
        }
        if (request.parentId() != null && tree.isSelfOrDescendant(request.parentId(), id)) {
            throw new ConflictException(
                    "A category cannot be moved under itself or its subcategory");
        }
        apply(category, request, findParent(tree, request.parentId()));
        saveAndFlush(category);
        return toAdminDto(category, tree);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        CategoryTree tree = loadTree();
        Category category = findOrThrow(tree, id);
        if (!tree.children(id).isEmpty()) {
            throw new ConflictException(
                    "The category has subcategories: move or delete them first");
        }
        if (productRepository.existsInCategory(id)) {
            throw new ConflictException(
                    "The category has products: move or delete them first");
        }
        // the flag, not repository.delete(): that would also remove the translation rows
        category.setDeleted(true);
    }

    private CategoryTree loadTree() {
        return new CategoryTree(categoryRepository.findAllWithTranslationsBy());
    }

    private static Category findOrThrow(CategoryTree tree, Long id) {
        return tree.find(id)
                .orElseThrow(() -> new EntityNotFoundException("Category not found: " + id));
    }

    /**
     * The parent comes from the request body: unknown id is a bad request, not 404.
     * Products live in leaf categories only, so a category with products gets no children.
     */
    private Category findParent(CategoryTree tree, Long parentId) {
        if (parentId == null) {
            return null;
        }
        Category parent = tree.find(parentId).orElseThrow(
                () -> new BadRequestException("Parent category not found: " + parentId));
        if (productRepository.existsInCategory(parentId)) {
            throw new ConflictException("The category '" + parent.getSlug()
                    + "' has products: a subcategory cannot be added to it");
        }
        return parent;
    }

    private static void apply(Category category, CategoryRequestDto request, Category parent) {
        category.setParent(parent);
        category.setSlug(request.slug());
        category.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        category.setMadeToOrderAllowed(
                request.madeToOrderAllowed() == null || request.madeToOrderAllowed());
        // update in place: Hibernate then changes only the rows of languages that changed
        Map<String, CategoryTranslation> translations = category.getTranslations();
        translations.keySet().retainAll(request.translations().keySet());
        request.translations().forEach((locale, dto) ->
                translations.put(locale, new CategoryTranslation(dto.name())));
    }

    private void saveAndFlush(Category category) {
        try {
            categoryRepository.saveAndFlush(category);
        } catch (DataIntegrityViolationException e) {
            // the same slug saved at the same moment by another request: ux_categories_slug wins
            throw slugTaken(category.getSlug());
        }
    }

    private static ConflictException slugTaken(String slug) {
        return new ConflictException("Slug is already used by another category: " + slug);
    }

    private CategoryTreeDto toTreeDto(Category category, CategoryTree tree,
                                      Comparator<Category> order, boolean parentAllows) {
        boolean allowed = parentAllows && category.isMadeToOrderAllowed();
        List<CategoryTreeDto> children = tree.children(category.getId()).stream()
                .sorted(order)
                .map(child -> toTreeDto(child, tree, order, allowed))
                .toList();
        return new CategoryTreeDto(
                category.getId(), category.getSlug(), name(category), allowed, children);
    }

    private CategoryRefDto toRefDto(Category category) {
        return new CategoryRefDto(category.getId(), category.getSlug(), name(category));
    }

    private CategoryAdminDto toAdminDto(Category category, CategoryTree tree) {
        return categoryMapper.toAdminDto(category, tree.madeToOrderEffective(category));
    }

    /** Name in the request language; the slug only if the data has no default translation. */
    private String name(Category category) {
        return translationResolver.resolve(category.getTranslations())
                .map(CategoryTranslation::getName)
                .orElse(category.getSlug());
    }

    /** Sort order, then name by the rules of the request language (Cyrillic included). */
    private Comparator<Category> siblingOrder() {
        Collator collator =
                Collator.getInstance(Locale.forLanguageTag(translationResolver.currentLocale()));
        return Comparator.comparingInt(Category::getSortOrder)
                .thenComparing(this::name, collator);
    }
}
