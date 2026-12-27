package io.github.olgastarikova.ateliershop.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.olgastarikova.ateliershop.TestPhotos;
import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The storage accepts connections and never answers: worse than a closed port. */
@SpringBootTest(properties = {"app.storage.write-timeout=2s", "app.storage.delete-timeout=1s"})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@WithMockUser(roles = "ADMIN")
class StorageOutageIntegrationTests {

    private static ServerSocket silentServer;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void silentStorage(DynamicPropertyRegistry registry) throws Exception {
        silentServer = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        registry.add("app.storage.endpoint",
                () -> "http://127.0.0.1:" + silentServer.getLocalPort());
    }

    @AfterAll
    static void close() throws Exception {
        silentServer.close();
    }

    @Test
    void uploadIs503AndTheCatalogWorks() throws Exception {
        long product = product("outage-upload");
        final Instant start = Instant.now();

        mockMvc.perform(multipart("/products/" + product + "/images")
                        .file(new MockMultipartFile("file", new byte[] {-1, -40, -1, 0}))
                        .param("lang", "ru"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Хранилище фото недоступно, попробуйте"
                        + " позже"));

        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(10));
        assertThat(images(product)).isZero();
        mockMvc.perform(get("/products/outage-upload")).andExpect(status().isOk());
    }

    @Test
    void photoIsDeletedAndTheFileLeftIsLogged(CapturedOutput output) throws Exception {
        long product = product("outage-delete");
        TestPhotos.ensurePhoto(jdbcTemplate, product);
        long image = jdbcTemplate.queryForObject(
                "select id from product_images where product_id = ?", Long.class, product);
        final String key = jdbcTemplate.queryForObject(
                "select storage_key from product_images where id = ?", String.class, image);
        final Instant start = Instant.now();

        mockMvc.perform(delete("/products/" + product + "/images/" + image))
                .andExpect(status().isNoContent());

        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(10));
        assertThat(images(product)).isZero();
        assertThat(output.getOut().lines())
                .anyMatch(line -> line.contains("WARN") && line.contains(key));
    }

    private int images(long product) {
        return jdbcTemplate.queryForObject(
                "select count(*) from product_images where product_id = ?", Integer.class, product);
    }

    /** Published, without photos. */
    private long product(String slug) {
        Long category = jdbcTemplate.queryForObject(
                "insert into categories (slug) values (?) returning id", Long.class, slug);
        return jdbcTemplate.queryForObject("""
                insert into products (category_id, slug, base_price, is_published, published_at)
                values (?, ?, 10, true, now()) returning id
                """, Long.class, category, slug);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseOnly {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgresContainer() {
            return new TestcontainersConfiguration().postgresContainer();
        }
    }
}
