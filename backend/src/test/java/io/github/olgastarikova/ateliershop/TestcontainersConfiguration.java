package io.github.olgastarikova.ateliershop;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final int STORAGE_PORT = 9000;
    private static final String BUCKET = "atelier-photos";
    /** The same as in src/test/resources/config/application.properties. */
    private static final String ACCESS_KEY = "test-access-key";
    private static final String SECRET_KEY = "test-secret-key";

    @Bean
    @ServiceConnection
    public PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:18"));
    }

    /** The same image and the same script as in docker-compose.yml. */
    @Bean
    public GenericContainer<?> storageContainer() {
        return new GenericContainer<>(DockerImageName.parse("rustfs/rustfs:1.1.0"))
                .withExposedPorts(STORAGE_PORT)
                .withEnv("RUSTFS_ACCESS_KEY", ACCESS_KEY)
                .withEnv("RUSTFS_SECRET_KEY", SECRET_KEY)
                .withEnv("STORAGE_URL", "http://localhost:" + STORAGE_PORT)
                .withEnv("STORAGE_REGION", "us-east-1")
                .withEnv("STORAGE_BUCKET", BUCKET)
                .withEnv("STORAGE_ACCESS_KEY", ACCESS_KEY)
                .withEnv("STORAGE_SECRET_KEY", SECRET_KEY)
                .withCopyFileToContainer(
                        MountableFile.forHostPath("../docker/storage-init.sh"), "/storage-init.sh")
                .waitingFor(Wait.forHttp("/health").forPort(STORAGE_PORT));
    }

    @Bean
    public DynamicPropertyRegistrar storageProperties(GenericContainer<?> storageContainer)
            throws Exception {
        var created = storageContainer.execInContainer("sh", "/storage-init.sh");
        if (created.getExitCode() != 0) {
            throw new IllegalStateException("Bucket not created: " + created);
        }
        String url = "http://" + storageContainer.getHost() + ":"
                + storageContainer.getMappedPort(STORAGE_PORT);
        return registry -> {
            registry.add("app.storage.endpoint", () -> url);
            registry.add("app.storage.bucket", () -> BUCKET);
            registry.add("app.storage.public-url", () -> url + "/" + BUCKET);
        };
    }

}
