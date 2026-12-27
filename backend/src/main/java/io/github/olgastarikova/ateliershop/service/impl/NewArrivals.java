package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.config.ShopProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The "new" mark: by the first publication, so publishing again does not renew it. */
@Component
@RequiredArgsConstructor
class NewArrivals {

    private final Clock clock;
    private final ShopProperties shopProperties;

    boolean isNew(Instant publishedAt) {
        Instant oldestNew = clock.instant().minus(Duration.ofDays(shopProperties.newDays()));
        return publishedAt != null && !publishedAt.isBefore(oldestNew);
    }
}
