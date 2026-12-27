package io.github.olgastarikova.ateliershop.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class ShopPropertiesTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class)
            .withPropertyValues("app.shop.dispatch-days-min=1", "app.shop.dispatch-days-max=3");

    @Test
    void negativeNewDaysStopTheApplication() {
        contextRunner.withPropertyValues("app.shop.new-days=-1").run(context ->
                assertThat(context).getFailure().rootCause()
                        .hasMessage("app.shop.new-days must not be negative, got -1"));
        contextRunner.withPropertyValues("app.shop.new-days=0").run(context ->
                assertThat(context).hasNotFailed());
    }

    @Configuration
    @EnableConfigurationProperties(ShopProperties.class)
    static class PropertiesConfig {
    }
}
