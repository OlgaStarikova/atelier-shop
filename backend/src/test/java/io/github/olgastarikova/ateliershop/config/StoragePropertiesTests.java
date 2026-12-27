package io.github.olgastarikova.ateliershop.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class StoragePropertiesTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class)
            .withPropertyValues("app.storage.endpoint=http://localhost:9000",
                    "app.storage.region=us-east-1", "app.storage.bucket=photos",
                    "app.storage.public-url=http://localhost:9000/photos/",
                    "app.storage.access-key=key", "app.storage.secret-key=very-secret");

    @ParameterizedTest
    @ValueSource(strings = {
        "endpoint", "region", "bucket", "public-url", "access-key", "secret-key"
    })
    void emptyPropertyStopsTheApplication(String name) {
        contextRunner.withPropertyValues("app.storage." + name + "=").run(context ->
                assertThat(context).getFailure().rootCause()
                        .hasMessage("app.storage." + name + " must not be empty"));
    }

    @Test
    void slashAtTheEndOfThePublicUrlIsDroppedAndTheKeysAreNotShown() {
        contextRunner.run(context -> {
            StorageProperties properties = context.getBean(StorageProperties.class);
            assertThat(properties.publicUrl()).isEqualTo("http://localhost:9000/photos");
            assertThat(properties.toString()).doesNotContain("very-secret");
        });
    }

    @Configuration
    @EnableConfigurationProperties(StorageProperties.class)
    static class PropertiesConfig {
    }
}
