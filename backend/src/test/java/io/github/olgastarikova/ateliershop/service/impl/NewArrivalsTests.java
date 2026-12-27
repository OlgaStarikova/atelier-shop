package io.github.olgastarikova.ateliershop.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.olgastarikova.ateliershop.config.ShopProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class NewArrivalsTests {

    private static final Instant NOW = Instant.parse("2026-12-27T10:00:00Z");

    @Test
    void productIsNewForExactlyTheGivenDays() {
        NewArrivals newArrivals = newArrivals(30);
        Instant thirtyDaysAgo = NOW.minus(Duration.ofHours(30 * 24));

        assertThat(newArrivals.isNew(NOW)).isTrue();
        assertThat(newArrivals.isNew(thirtyDaysAgo)).isTrue();
        assertThat(newArrivals.isNew(thirtyDaysAgo.minusSeconds(1))).isFalse();
    }

    @Test
    void zeroDaysTurnTheMarkOff() {
        assertThat(newArrivals(0).isNew(NOW.minusSeconds(1))).isFalse();
    }

    private static NewArrivals newArrivals(int days) {
        return new NewArrivals(Clock.fixed(NOW, ZoneOffset.UTC), new ShopProperties(1, 3, days));
    }
}
