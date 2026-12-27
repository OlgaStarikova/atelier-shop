package io.github.olgastarikova.ateliershop.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Shop-wide settings.
 *
 * @param dispatchDaysMin days to ship an item that is in stock, shown on every product card
 * @param dispatchDaysMax upper bound of the same range
 * @param newDays days after the first publication while a product is marked as new
 */
@ConfigurationProperties(prefix = "app.shop")
public record ShopProperties(int dispatchDaysMin, int dispatchDaysMax, int newDays) {

    public ShopProperties {
        if (dispatchDaysMin < 0 || dispatchDaysMin > dispatchDaysMax) {
            throw new IllegalArgumentException("app.shop.dispatch-days-min/max must be"
                    + " 0 <= min <= max, got " + dispatchDaysMin + "–" + dispatchDaysMax);
        }
        if (newDays < 0) {
            throw new IllegalArgumentException(
                    "app.shop.new-days must not be negative, got " + newDays);
        }
    }
}
