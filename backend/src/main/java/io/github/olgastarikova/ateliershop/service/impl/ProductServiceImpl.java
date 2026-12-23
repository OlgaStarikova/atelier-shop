package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.config.ShopProperties;
import io.github.olgastarikova.ateliershop.dto.PageDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryRefDto;
import io.github.olgastarikova.ateliershop.dto.product.CustomSizeDto;
import io.github.olgastarikova.ateliershop.dto.product.DaysRangeDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductCardDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductRequestDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.ConstraintViolations;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.i18n.I18nProperties;
import io.github.olgastarikova.ateliershop.i18n.TranslationResolver;
import io.github.olgastarikova.ateliershop.mapper.ProductMapper;
import io.github.olgastarikova.ateliershop.model.Category;
import io.github.olgastarikova.ateliershop.model.CategoryTranslation;
import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductTranslation;
import io.github.olgastarikova.ateliershop.repository.CategoryRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import io.github.olgastarikova.ateliershop.service.ProductService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The effective made-to-order flag is computed on every read from the category tree
 * (TZ 2.3.9): moving a product or switching a category changes it at once, nothing is copied.
 */
@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    /** Sorting by the client comes with filters (TZ 2.9); until then the newest first. */
    private static final Sort NEWEST_FIRST =
            Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"));

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductMapper productMapper;
    private final TranslationResolver translationResolver;
    private final I18nProperties i18nProperties;
    private final ShopProperties shopProperties;

    @Override
    @Transactional(readOnly = true)
    public PageDto<ProductCardDto> getPage(Pageable pageable) {
        Page<Product> page = productRepository.findPublished(
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), NEWEST_FIRST));
        if (page.isEmpty()) {
            return PageDto.of(page, product -> null);
        }
        // the same entities, now with texts: one query for the whole page, not one per card
        Map<Long, Product> withTexts = productRepository
                .findAllWithTranslationsByIdIn(page.map(Product::getId).getContent()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        CategoryTree tree = loadTree();
        return PageDto.of(page, product -> toCardDto(withTexts.get(product.getId()), tree));
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDto getBySlug(String slug) {
        Product product = productRepository.findWithTranslationsBySlugAndPublishedTrue(slug)
                .orElseThrow(() -> new EntityNotFoundException("Product not found: " + slug));
        CategoryTree tree = loadTree();
        boolean madeToOrder = madeToOrderEffective(product, tree);
        ProductTranslation texts = texts(product);
        List<CategoryRefDto> breadcrumbs = tree.find(product.getCategoryId())
                .map(category -> tree.path(category).stream().map(this::toRefDto).toList())
                .orElse(List.of());
        return new ProductDto(
                product.getId(),
                product.getSlug(),
                texts == null ? product.getSlug() : texts.getTitle(),
                texts == null ? null : texts.getDescription(),
                texts == null ? null : texts.getFabric(),
                texts == null ? null : texts.getCare(),
                product.getBasePrice(),
                breadcrumbs,
                madeToOrder,
                new DaysRangeDto(
                        shopProperties.dispatchDaysMin(), shopProperties.dispatchDaysMax()),
                madeToOrder
                        ? DaysRangeDto.of(product.getProductionDaysMin(),
                                product.getProductionDaysMax())
                        : null,
                customSize(product, madeToOrder));
    }

    @Override
    @Transactional(readOnly = true)
    public ProductAdminDto getForAdmin(Long id) {
        return toAdminDto(findOrThrow(id), loadTree());
    }

    @Override
    @Transactional
    public ProductAdminDto create(ProductRequestDto request) {
        if (productRepository.existsBySlug(request.slug())) {
            throw slugTaken(request.slug());
        }
        CategoryTree tree = loadTree();
        Product product = new Product();
        apply(product, request, findLeafCategory(tree, request.categoryId()));
        saveAndFlush(product);
        return toAdminDto(product, tree);
    }

    @Override
    @Transactional
    public ProductAdminDto update(Long id, ProductRequestDto request) {
        Product product = findOrThrow(id);
        if (productRepository.existsBySlugAndIdNot(request.slug(), id)) {
            throw slugTaken(request.slug());
        }
        CategoryTree tree = loadTree();
        apply(product, request, findLeafCategory(tree, request.categoryId()));
        saveAndFlush(product);
        return toAdminDto(product, tree);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        // the flag, not repository.delete(): that would also remove the translation rows
        findOrThrow(id).setDeleted(true);
    }

    @Override
    @Transactional
    public ProductAdminDto publish(Long id) {
        Product product = findOrThrow(id);
        String defaultLocale = i18nProperties.defaultLocale();
        if (!product.getTranslations().containsKey(defaultLocale)) {
            throw new ConflictException(
                    "The product needs a '" + defaultLocale + "' translation to be published");
        }
        product.setPublished(true);
        if (product.getPublishedAt() == null) {
            // Postgres keeps microseconds: the response must show what is stored
            product.setPublishedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        }
        productRepository.flush();
        return toAdminDto(product, loadTree());
    }

    @Override
    @Transactional
    public ProductAdminDto unpublish(Long id) {
        Product product = findOrThrow(id);
        product.setPublished(false);
        productRepository.flush();
        return toAdminDto(product, loadTree());
    }

    private Product findOrThrow(Long id) {
        return productRepository.findWithTranslationsById(id)
                .orElseThrow(() -> new EntityNotFoundException("Product not found: " + id));
    }

    private CategoryTree loadTree() {
        return new CategoryTree(categoryRepository.findAllWithTranslationsBy());
    }

    /**
     * The category comes from the request body: unknown id is a bad request, not 404.
     * Products live in leaf categories only, so the menu never mixes products and subcategories.
     */
    private static Category findLeafCategory(CategoryTree tree, Long categoryId) {
        Category category = tree.find(categoryId).orElseThrow(
                () -> new BadRequestException("Category not found: " + categoryId));
        if (!tree.children(categoryId).isEmpty()) {
            throw new ConflictException("A product can only be in a category without"
                    + " subcategories: '" + category.getSlug() + "' has some");
        }
        return category;
    }

    private static void apply(Product product, ProductRequestDto request, Category category) {
        product.setCategory(category);
        product.setSlug(request.slug());
        product.setBasePrice(request.basePrice());
        product.setMadeToOrder(request.madeToOrderOrDefault());
        product.setProductionDaysMin(request.productionDaysMin());
        product.setProductionDaysMax(request.productionDaysMax());
        product.setCustomSizeAllowed(request.customSizeAllowedOrDefault());
        product.setCustomProductionDaysMin(request.customProductionDaysMin());
        product.setCustomProductionDaysMax(request.customProductionDaysMax());
        product.setCustomSizeSurcharge(request.customSizeSurcharge());
        // update in place: Hibernate then changes only the rows of languages that changed
        Map<String, ProductTranslation> translations = product.getTranslations();
        translations.keySet().retainAll(request.translations().keySet());
        request.translations().forEach((locale, dto) -> translations.put(locale,
                new ProductTranslation(dto.title(), dto.description(), dto.fabric(), dto.care())));
    }

    private void saveAndFlush(Product product) {
        try {
            productRepository.saveAndFlush(product);
        } catch (DataIntegrityViolationException e) {
            // the same slug saved at the same moment by another request: ux_products_slug wins;
            // any other violation is a real error, not a taken slug
            if (ConstraintViolations.isViolated(e, "ux_products_slug")) {
                throw slugTaken(product.getSlug());
            }
            throw e;
        }
    }

    private static ConflictException slugTaken(String slug) {
        return new ConflictException("Slug is already used by another product: " + slug);
    }

    private static boolean madeToOrderEffective(Product product, CategoryTree tree) {
        return product.isMadeToOrder() && tree.find(product.getCategoryId())
                .map(tree::madeToOrderEffective)
                .orElse(false);
    }

    /** Custom measurements need the product to be effectively made to order (TZ 2.3.3). */
    private static CustomSizeDto customSize(Product product, boolean madeToOrder) {
        if (!madeToOrder || !product.isCustomSizeAllowed()) {
            return CustomSizeDto.NOT_ALLOWED;
        }
        BigDecimal surcharge = product.getCustomSizeSurcharge();
        DaysRangeDto days = DaysRangeDto.of(
                product.getCustomProductionDaysMin(), product.getCustomProductionDaysMax());
        return new CustomSizeDto(
                true,
                surcharge == null ? product.getBasePrice() : product.getBasePrice().add(surcharge),
                days != null ? days : DaysRangeDto.of(
                        product.getProductionDaysMin(), product.getProductionDaysMax()));
    }

    private ProductCardDto toCardDto(Product product, CategoryTree tree) {
        ProductTranslation texts = texts(product);
        return new ProductCardDto(
                product.getId(),
                product.getSlug(),
                texts == null ? product.getSlug() : texts.getTitle(),
                product.getBasePrice(),
                madeToOrderEffective(product, tree));
    }

    private ProductAdminDto toAdminDto(Product product, CategoryTree tree) {
        List<CategoryRefDto> blockedBy = tree.find(product.getCategoryId())
                .map(category -> tree.path(category).stream()
                        .filter(onPath -> !onPath.isMadeToOrderAllowed())
                        .map(this::toRefDto)
                        .toList())
                .orElse(List.of());
        return productMapper.toAdminDto(product, madeToOrderEffective(product, tree), blockedBy);
    }

    /** Texts in the request language; null only if the data has no default translation. */
    private ProductTranslation texts(Product product) {
        return translationResolver.resolve(product.getTranslations()).orElse(null);
    }

    private CategoryRefDto toRefDto(Category category) {
        String name = translationResolver.resolve(category.getTranslations())
                .map(CategoryTranslation::getName)
                .orElse(category.getSlug());
        return new CategoryRefDto(category.getId(), category.getSlug(), name);
    }
}
