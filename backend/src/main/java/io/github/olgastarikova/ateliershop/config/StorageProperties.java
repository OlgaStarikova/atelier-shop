package io.github.olgastarikova.ateliershop.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Photo storage: any S3-compatible one, RustFS locally.
 *
 * @param endpoint address the application itself uses
 * @param publicUrl address of the photos for browsers, without a slash at the end
 * @param writeTimeout limit for saving one photo, retries included
 * @param deleteTimeout limit for one deletion, retries included
 */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(
        String endpoint,
        String region,
        String bucket,
        String publicUrl,
        String accessKey,
        String secretKey,
        Duration writeTimeout,
        Duration deleteTimeout
) {

    public StorageProperties {
        require("endpoint", endpoint);
        require("region", region);
        require("bucket", bucket);
        require("public-url", publicUrl);
        require("access-key", accessKey);
        require("secret-key", secretKey);
        publicUrl = publicUrl.replaceAll("/+$", "");
    }

    /** The generated one would show the keys. */
    @Override
    public String toString() {
        return "StorageProperties[" + endpoint + ", bucket " + bucket + "]";
    }

    private static void require(String name, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("app.storage." + name + " must not be empty");
        }
    }
}
