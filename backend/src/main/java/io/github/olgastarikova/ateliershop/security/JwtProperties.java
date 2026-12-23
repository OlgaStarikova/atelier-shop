package io.github.olgastarikova.ateliershop.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT settings. The secret comes only from the environment (JWT_SECRET)
 * and must be at least 32 characters (HS256 needs a 256-bit key).
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret, Duration expiration) {
}
