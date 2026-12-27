package io.github.olgastarikova.ateliershop.exception;

/** Every error text of the API: a key in messages.properties and messages_ru.properties. */
public enum ErrorMessage {

    ERROR_VALIDATION("error.validation"),
    ERROR_INTERNAL("error.internal"),
    AUTH_INVALID_CREDENTIALS("auth.invalid-credentials"),
    AUTH_REQUIRED("auth.required"),
    AUTH_ACCESS_DENIED("auth.access-denied"),
    CATEGORY_NOT_FOUND("category.not-found"),
    CATEGORY_PARENT_NOT_FOUND("category.parent-not-found"),
    CATEGORY_MOVE_UNDER_ITSELF("category.move-under-itself"),
    CATEGORY_HAS_SUBCATEGORIES("category.has-subcategories"),
    CATEGORY_HAS_PRODUCTS("category.has-products"),
    CATEGORY_PARENT_HAS_PRODUCTS("category.parent-has-products"),
    CATEGORY_SLUG_TAKEN("category.slug-taken"),
    COLOR_NOT_FOUND("color.not-found"),
    COLOR_CODE_TAKEN("color.code-taken"),
    COLOR_CODE_IMMUTABLE("color.code-immutable"),
    COLOR_IN_USE("color.in-use"),
    SIZE_NOT_FOUND("size.not-found"),
    SIZE_CODE_TAKEN("size.code-taken"),
    SIZE_CODE_IMMUTABLE("size.code-immutable"),
    SIZE_IN_USE("size.in-use"),
    PRODUCT_NOT_FOUND("product.not-found"),
    PRODUCT_SLUG_TAKEN("product.slug-taken"),
    PRODUCT_CATEGORY_HAS_SUBCATEGORIES("product.category-has-subcategories"),
    PRODUCT_TRANSLATION_REQUIRED("product.translation-required"),
    PRODUCT_VARIANT_REQUIRED("product.variant-required"),
    PRODUCT_IMAGE_REQUIRED("product.image-required"),
    PRODUCT_LINK_TO_ITSELF("product.link-to-itself"),
    PRODUCT_NOT_LINKED("product.not-linked"),
    PRODUCT_ALREADY_LINKED("product.already-linked"),
    PRODUCT_RECOMMEND_ITSELF("product.recommend-itself"),
    PRODUCT_RECOMMENDED_TWICE("product.recommended-twice"),
    VARIANT_NOT_FOUND("variant.not-found"),
    VARIANT_ALREADY_EXISTS("variant.already-exists"),
    VARIANT_SIZE_COLOR_IMMUTABLE("variant.size-color-immutable"),
    VARIANT_SKU_TAKEN("variant.sku-taken"),
    IMAGE_NOT_FOUND("image.not-found"),
    IMAGE_TOO_LARGE("image.too-large"),
    IMAGE_UNSUPPORTED_TYPE("image.unsupported-type"),
    IMAGE_LIMIT_REACHED("image.limit-reached"),
    IMAGE_LISTED_TWICE("image.listed-twice"),
    IMAGE_LIST_INCOMPLETE("image.list-incomplete"),
    STORAGE_UNAVAILABLE("storage.unavailable"),
    USER_EMAIL_TAKEN("user.email-taken");

    private final String key;

    ErrorMessage(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
