package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.config.ShopProperties;
import io.github.olgastarikova.ateliershop.dto.PageDto;
import io.github.olgastarikova.ateliershop.dto.category.CategoryRefDto;
import io.github.olgastarikova.ateliershop.dto.color.ColorDto;
import io.github.olgastarikova.ateliershop.dto.product.CustomSizeDto;
import io.github.olgastarikova.ateliershop.dto.product.DaysRangeDto;
import io.github.olgastarikova.ateliershop.dto.product.OtherFabricAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.OtherFabricDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductCardDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductImageDto;
import io.github.olgastarikova.ateliershop.dto.product.ProductRequestDto;
import io.github.olgastarikova.ateliershop.dto.product.RecommendationAdminDto;
import io.github.olgastarikova.ateliershop.dto.product.VariantDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.ConstraintViolations;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.exception.ErrorMessage;
import io.github.olgastarikova.ateliershop.i18n.I18nProperties;
import io.github.olgastarikova.ateliershop.i18n.TranslationResolver;
import io.github.olgastarikova.ateliershop.mapper.ProductMapper;
import io.github.olgastarikova.ateliershop.mapper.ProductVariantMapper;
import io.github.olgastarikova.ateliershop.mapper.SizeMapper;
import io.github.olgastarikova.ateliershop.model.Category;
import io.github.olgastarikova.ateliershop.model.CategoryTranslation;
import io.github.olgastarikova.ateliershop.model.Product;
import io.github.olgastarikova.ateliershop.model.ProductImage;
import io.github.olgastarikova.ateliershop.model.ProductTranslation;
import io.github.olgastarikova.ateliershop.model.ProductVariant;
import io.github.olgastarikova.ateliershop.repository.CategoryRepository;
import io.github.olgastarikova.ateliershop.repository.ProductImageRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRecommendationRepository;
import io.github.olgastarikova.ateliershop.repository.ProductRepository;
import io.github.olgastarikova.ateliershop.repository.ProductVariantRepository;
import io.github.olgastarikova.ateliershop.service.PhotoStorage;
import io.github.olgastarikova.ateliershop.service.ProductService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
 * Every write to an existing product locks its row, as ProductVariantServiceImpl does: a PUT
 * must not bring back the publication that deleting the last variant has just removed.
 * Deleting also changes the group, so it takes the lock of ProductGroups before the row.
 */
@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    /** Sorting by the client comes with filters (TZ 2.9); until then the newest first. */
    private static final Sort NEWEST_FIRST =
            Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"));

    /** Keeps "in (...)" valid when no category allows made to order. */
    private static final Long NO_CATEGORY = 0L;

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRecommendationRepository recommendationRepository;
    private final ProductImageRepository imageRepository;
    private final PhotoStorage photoStorage;
    private final CategoryRepository categoryRepository;
    private final ProductMapper productMapper;
    private final ProductVariantMapper variantMapper;
    private final SizeMapper sizeMapper;
    private final ColorLocalizer colorLocalizer;
    private final ProductGroups productGroups;
    private final TranslationResolver translationResolver;
    private final I18nProperties i18nProperties;
    private final ShopProperties shopProperties;
    private final NewArrivals newArrivals;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public PageDto<ProductCardDto> getPage(Pageable pageable) {
        Page<Product> page = productRepository.findPublished(
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), NEWEST_FIRST));
        if (page.isEmpty()) {
            return PageDto.of(page, product -> null);
        }
        // the same entities, now with texts: one query for the whole page, not one per card
        List<Long> ids = page.map(Product::getId).getContent();
        Map<Long, ProductCardDto> cards = cards(ids, loadTree());
        return PageDto.of(page, product -> cards.get(product.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductCardDto> getNew(int limit) {
        return cardList(productRepository.findNewestIds(limit), loadTree());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductCardDto> getRecommendations(String slug, int limit) {
        Product product = productRepository.findBySlugAndPublishedTrue(slug)
                .orElseThrow(() -> new EntityNotFoundException(
                        ErrorMessage.PRODUCT_NOT_FOUND, slug));
        CategoryTree tree = loadTree();
        return cardList(recommendedIds(product, tree, limit), tree);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDto getBySlug(String slug) {
        Product product = productRepository.findWithTranslationsBySlugAndPublishedTrue(slug)
                .orElseThrow(() -> new EntityNotFoundException(
                        ErrorMessage.PRODUCT_NOT_FOUND, slug));
        CategoryTree tree = loadTree();
        boolean madeToOrder = madeToOrderEffective(product, tree);
        List<Product> others = product.getGroup() == null
                ? List.of()
                : productRepository.findOthersPublishedInGroup(
                        product.getGroup().getId(), product.getId());
        // one query for this product and all the others, and one more for the photos
        List<Long> ids = Stream.concat(Stream.of(product), others.stream())
                .map(Product::getId).toList();
        Map<Long, List<ProductVariant>> allVariants = groupByProduct(findVariants(ids));
        Map<Long, List<ProductImageDto>> images = findImages(ids);
        List<ProductVariant> variants = allVariants.getOrDefault(product.getId(), List.of());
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
                customSize(product, madeToOrder),
                anyAvailable(variants, madeToOrder),
                newArrivals.isNew(product.getPublishedAt()),
                images.getOrDefault(product.getId(), List.of()),
                colors(variants),
                variants.stream().map(ProductVariant::getSize).distinct()
                        .sorted(SizeServiceImpl.DISPLAY_ORDER)
                        .map(sizeMapper::toDto)
                        .toList(),
                variants.stream()
                        .map(variant -> toVariantDto(variant, product, madeToOrder))
                        .toList(),
                others.stream()
                        .map(other -> toOtherFabricDto(other,
                                allVariants.getOrDefault(other.getId(), List.of()),
                                mainUrl(images, other), tree))
                        .toList());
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
        Product product = findForUpdate(id);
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
        productGroups.lock();
        productGroups.leave(id);
        // the flag, not repository.delete(): that would also remove the translation rows
        final Product product = findForUpdate(id);
        // variants go too: they free their SKUs and no longer hold sizes and colors;
        // before the product, because variants of a deleted product are not found
        findVariants(List.of(id)).forEach(variant -> variant.setDeleted(true));
        // after the lock: a list being saved right now may name this product
        recommendationRepository.deleteBothWays(id);
        List<ProductImage> images = imageRepository.findAllOf(List.of(id));
        imageRepository.deleteAllInBatch(images);
        photoStorage.deleteAfterCommit(images.stream().map(ProductImage::getStorageKey).toList());
        product.setDeleted(true);
    }

    @Override
    @Transactional
    public ProductAdminDto publish(Long id) {
        Product product = findForUpdate(id);
        String defaultLocale = i18nProperties.defaultLocale();
        if (!product.getTranslations().containsKey(defaultLocale)) {
            throw new ConflictException(
                    ErrorMessage.PRODUCT_TRANSLATION_REQUIRED,
                    defaultLocale, Locale.forLanguageTag(defaultLocale));
        }
        if (!variantRepository.existsByProductId(id)) {
            throw new ConflictException(ErrorMessage.PRODUCT_VARIANT_REQUIRED);
        }
        if (!imageRepository.existsByProductId(id)) {
            throw new ConflictException(ErrorMessage.PRODUCT_IMAGE_REQUIRED);
        }
        product.setPublished(true);
        if (product.getPublishedAt() == null) {
            // Postgres keeps microseconds: the response must show what is stored
            product.setPublishedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
        }
        productRepository.flush();
        return toAdminDto(product, loadTree());
    }

    @Override
    @Transactional
    public ProductAdminDto unpublish(Long id) {
        Product product = findForUpdate(id);
        product.setPublished(false);
        productRepository.flush();
        return toAdminDto(product, loadTree());
    }

    /** The admin's list first, then the category; a model is never repeated. */
    private List<Long> recommendedIds(Product product, CategoryTree tree, int limit) {
        List<Long> madeToOrderIds = new ArrayList<>(tree.madeToOrderIds());
        madeToOrderIds.add(NO_CATEGORY);
        Set<Long> models = new HashSet<>();
        models.add(product.getGroup() == null ? product.getId() : -product.getGroup().getId());
        List<Long> ids = new ArrayList<>();
        recommendationRepository.findPicked(product.getId(), madeToOrderIds).stream()
                .filter(picked -> models.add(picked.getModel()))
                .limit(limit)
                .forEach(picked -> ids.add(picked.getId()));
        if (ids.size() < limit) {
            ids.addAll(recommendationRepository.findFromCategories(product.getCategoryId(),
                    tree.withSiblingBranches(product.getCategoryId()), models, madeToOrderIds,
                    limit - ids.size()));
        }
        return ids;
    }

    private List<ProductCardDto> cardList(List<Long> ids, CategoryTree tree) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, ProductCardDto> cards = cards(ids, tree);
        // a product deleted between the queries has no card
        return ids.stream().map(cards::get).filter(Objects::nonNull).toList();
    }

    /** Texts, variants and photos: three queries for all the cards. */
    private Map<Long, ProductCardDto> cards(List<Long> ids, CategoryTree tree) {
        Map<Long, List<ProductVariant>> variants = groupByProduct(findVariants(ids));
        Map<Long, List<ProductImageDto>> images = findImages(ids);
        return productRepository.findAllWithTranslationsByIdIn(ids).stream()
                .collect(Collectors.toMap(Product::getId, product -> toCardDto(product,
                        variants.getOrDefault(product.getId(), List.of()),
                        mainUrl(images, product), tree)));
    }

    private Product findOrThrow(Long id) {
        return productRepository.findWithTranslationsById(id)
                .orElseThrow(() -> new EntityNotFoundException(ErrorMessage.PRODUCT_NOT_FOUND, id));
    }

    /** A separate locking query: Postgres cannot lock rows of an outer join with texts. */
    private Product findForUpdate(Long id) {
        if (productRepository.findByIdForUpdate(id).isEmpty()) {
            throw new EntityNotFoundException(ErrorMessage.PRODUCT_NOT_FOUND, id);
        }
        return findOrThrow(id);
    }

    /** By color, then by size, both in the order of their dictionaries. */
    private List<ProductVariant> findVariants(List<Long> productIds) {
        return variantRepository.findAllByProductIdIn(productIds).stream()
                .sorted(Comparator
                        .comparing(ProductVariant::getColor, colorLocalizer.displayOrder())
                        .thenComparing(ProductVariant::getSize, SizeServiceImpl.DISPLAY_ORDER))
                .toList();
    }

    private static Map<Long, List<ProductVariant>> groupByProduct(List<ProductVariant> variants) {
        return variants.stream()
                .collect(Collectors.groupingBy(variant -> variant.getProduct().getId()));
    }

    /** Product id to its photos in display order; no entry for a product without photos. */
    private Map<Long, List<ProductImageDto>> findImages(List<Long> productIds) {
        return imageRepository.findAllOf(productIds).stream()
                .collect(Collectors.groupingBy(image -> image.getProduct().getId(),
                        Collectors.mapping(this::toImageDto, Collectors.toList())));
    }

    /** Photo for a card or a link; null if the product has none. */
    private static String mainUrl(Map<Long, List<ProductImageDto>> images, Product product) {
        List<ProductImageDto> own = images.get(product.getId());
        return own == null ? null : own.getFirst().url();
    }

    private ProductImageDto toImageDto(ProductImage image) {
        return new ProductImageDto(image.getId(), photoStorage.url(image.getStorageKey()),
                image.getColor() == null ? null : image.getColor().getId());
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
                () -> new BadRequestException(ErrorMessage.CATEGORY_NOT_FOUND, categoryId));
        if (!tree.children(categoryId).isEmpty()) {
            throw new ConflictException(
                    ErrorMessage.PRODUCT_CATEGORY_HAS_SUBCATEGORIES, category.getSlug());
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
        return new ConflictException(ErrorMessage.PRODUCT_SLUG_TAKEN, slug);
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

    private static boolean isAvailable(ProductVariant variant, boolean madeToOrder) {
        return madeToOrder || variant.getStock() > 0;
    }

    private static boolean anyAvailable(List<ProductVariant> variants, boolean madeToOrder) {
        return variants.stream().anyMatch(variant -> isAvailable(variant, madeToOrder));
    }

    /** Each color once; the variants already come in color order. */
    private List<ColorDto> colors(List<ProductVariant> variants) {
        return variants.stream().map(ProductVariant::getColor).distinct()
                .map(colorLocalizer::toDto)
                .toList();
    }

    private static VariantDto toVariantDto(ProductVariant variant, Product product,
                                           boolean madeToOrder) {
        return new VariantDto(
                variant.getId(),
                variant.getSize().getId(),
                variant.getColor().getId(),
                product.getBasePrice(),
                isAvailable(variant, madeToOrder),
                variant.getStock() > 0);
    }

    private OtherFabricDto toOtherFabricDto(Product product, List<ProductVariant> variants,
                                            String imageUrl, CategoryTree tree) {
        ProductTranslation texts = texts(product);
        return new OtherFabricDto(
                product.getId(),
                product.getSlug(),
                texts == null ? product.getSlug() : texts.getTitle(),
                texts == null ? null : texts.getFabric(),
                product.getBasePrice(),
                anyAvailable(variants, madeToOrderEffective(product, tree)),
                imageUrl);
    }

    private OtherFabricAdminDto toOtherFabricAdminDto(Product product, String imageUrl) {
        ProductTranslation texts = texts(product);
        return new OtherFabricAdminDto(
                product.getId(),
                product.getSlug(),
                texts == null ? product.getSlug() : texts.getTitle(),
                texts == null ? null : texts.getFabric(),
                product.isPublished(),
                imageUrl);
    }

    private RecommendationAdminDto toRecommendationAdminDto(Product product,
                                                             String imageUrl) {
        ProductTranslation texts = texts(product);
        return new RecommendationAdminDto(
                product.getId(),
                product.getSlug(),
                texts == null ? product.getSlug() : texts.getTitle(),
                texts == null ? null : texts.getFabric(),
                product.isPublished(),
                imageUrl);
    }

    private ProductCardDto toCardDto(Product product, List<ProductVariant> variants,
                                     String imageUrl, CategoryTree tree) {
        boolean madeToOrder = madeToOrderEffective(product, tree);
        ProductTranslation texts = texts(product);
        return new ProductCardDto(
                product.getId(),
                product.getSlug(),
                texts == null ? product.getSlug() : texts.getTitle(),
                product.getBasePrice(),
                madeToOrder,
                anyAvailable(variants, madeToOrder),
                newArrivals.isNew(product.getPublishedAt()),
                imageUrl,
                colors(variants));
    }

    private ProductAdminDto toAdminDto(Product product, CategoryTree tree) {
        List<CategoryRefDto> blockedBy = tree.find(product.getCategoryId())
                .map(category -> tree.path(category).stream()
                        .filter(onPath -> !onPath.isMadeToOrderAllowed())
                        .map(this::toRefDto)
                        .toList())
                .orElse(List.of());
        List<Product> others = product.getGroup() == null ? List.of() : productRepository
                .findOthersInGroup(product.getGroup().getId(), product.getId());
        List<Product> recommended = productRepository.findRecommendedFor(product.getId());
        Map<Long, List<ProductImageDto>> images = findImages(
                Stream.of(List.of(product), others, recommended).flatMap(List::stream)
                        .map(Product::getId).distinct().toList());
        return productMapper.toAdminDto(product, madeToOrderEffective(product, tree), blockedBy,
                images.getOrDefault(product.getId(), List.of()),
                findVariants(List.of(product.getId())).stream()
                        .map(variantMapper::toAdminDto)
                        .toList(),
                others.stream()
                        .map(other -> toOtherFabricAdminDto(other, mainUrl(images, other)))
                        .toList(),
                recommended.stream()
                        .map(other -> toRecommendationAdminDto(other, mainUrl(images, other)))
                        .toList());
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
