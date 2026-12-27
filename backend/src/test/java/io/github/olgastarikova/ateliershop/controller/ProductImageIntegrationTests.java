package io.github.olgastarikova.ateliershop.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import io.github.olgastarikova.ateliershop.TestcontainersConfiguration;
import io.github.olgastarikova.ateliershop.config.StorageProperties;
import io.github.olgastarikova.ateliershop.dto.product.ImagePlaceDto;
import io.github.olgastarikova.ateliershop.exception.BadRequestException;
import io.github.olgastarikova.ateliershop.exception.ConflictException;
import io.github.olgastarikova.ateliershop.exception.EntityNotFoundException;
import io.github.olgastarikova.ateliershop.service.ColorService;
import io.github.olgastarikova.ateliershop.service.ProductImageService;
import io.github.olgastarikova.ateliershop.service.ProductService;
import jakarta.persistence.EntityManagerFactory;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.services.s3.S3Client;

/** A real port: MockMvc does not apply the size limits of an upload. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
    "app.admin.email=admin@test.local",
    "app.admin.password=admin-password"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductImageIntegrationTests {

    private static final int MEGABYTE = 1024 * 1024;
    private static final byte[] JPEG = HexFormat.of().parseHex("ffd8ffe000104a464946");
    private static final byte[] PNG = HexFormat.of().parseHex("89504e470d0a1a0a0000000d");
    private static final byte[] WEBP = "RIFF\1\2\3\4WEBPVP8 ".getBytes(StandardCharsets.US_ASCII);

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private StorageProperties storageProperties;

    @Autowired
    private ProductImageService imageService;

    @Autowired
    private ProductService productService;

    @Autowired
    private ColorService colorService;

    private String adminToken;

    @BeforeEach
    void logInAsAdmin() throws Exception {
        adminToken = login("admin@test.local", "admin-password");
    }

    // === upload ===

    @Test
    void photoIsSavedAsItIsAndIsPublic() throws Exception {
        long product = product();
        long color = color();
        Map<String, byte[]> files = Map.of("jpg", JPEG, "png", PNG, "webp", WEBP);
        Map<String, String> types =
                Map.of("jpg", "image/jpeg", "png", "image/png", "webp", "image/webp");
        for (String extension : files.keySet()) {
            String body = upload(product, files.get(extension), color)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.colorId").value(color))
                    .andReturn().getResponse().getContentAsString();
            Map<String, Object> fields = JsonPath.read(body, "$");
            assertThat(fields).containsOnlyKeys("id", "url", "colorId");
            String url = (String) fields.get("url");
            assertThat(url).startsWith(storageProperties.publicUrl() + "/").matches(
                    ".*/products/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\." + extension);

            HttpResponse<byte[]> file = fetch(url);
            assertThat(file.statusCode()).isEqualTo(200);
            assertThat(file.body()).isEqualTo(files.get(extension));
            assertThat(file.headers().firstValue("Content-Type")).hasValue(types.get(extension));
            assertThat(file.headers().firstValue("Cache-Control"))
                    .hasValue("public, max-age=31536000, immutable");
        }
    }

    @Test
    void formatIsToldByTheContentNotByTheName() throws Exception {
        long product = product();
        String body = perform(product,
                new MockMultipartFile("file", "a.jpg", "image/jpeg", PNG), null)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(body, "$.url")).endsWith(".png");

        for (byte[] file : new byte[][] {"<svg/>".getBytes(StandardCharsets.UTF_8), {},
                "RIFF1234WAVE".getBytes(StandardCharsets.US_ASCII)}) {
            perform(product, new MockMultipartFile("file", "a.png", "image/png", file), null)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail")
                            .value("Only JPEG, PNG and WebP photos can be uploaded"));
        }
    }

    @Test
    void tenMegabytesIsTheLimit() throws Exception {
        long product = product();
        String path = "/products/" + product + "/images";

        assertThat(send(path, "en", 10 * MEGABYTE).statusCode()).isEqualTo(201);
        String english = "The photo is too large: the limit is 10 MB";
        String russian = "Фото слишком большое: максимум 10 МБ";
        for (int size : new int[] {10 * MEGABYTE + 1, 20 * MEGABYTE}) {
            expectTooLarge(send(path, "en", size), english);
            expectTooLarge(send(path, "ru", size), russian);
            expectTooLarge(send(path + "?lang=ru", "en", size), russian);
        }
        assertThat(imageIds(product)).hasSize(1);
    }

    /** Names up to 255 characters, the limit of file systems; Tomcat allows less by default. */
    @Test
    void longFileNameDoesNotMatter() throws Exception {
        String path = "/products/" + product() + "/images";
        assertThat(sendForm(path, "en", form("ё".repeat(251) + ".jpg", JPEG)).statusCode())
                .isEqualTo(201);
    }

    @Test
    void uploadCutInTheMiddleIsABadRequest() throws Exception {
        String path = "/products/" + product() + "/images";
        byte[] whole = form("a.jpg", JPEG);

        HttpResponse<String> response =
                sendForm(path, "ru", Arrays.copyOf(whole, whole.length - 20));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat((String) JsonPath.read(response.body(), "$.detail"))
                .startsWith("Некорректный запрос");
    }

    @Test
    void twentyPhotosAreTheMaximum() throws Exception {
        long product = product();
        addRows(product, 20);
        final int files = storedFiles();

        upload(product, JPEG, null).andExpect(status().isConflict()).andExpect(jsonPath("$.detail")
                .value("The product already has 20 photos, the maximum: delete one first"));
        assertThat(storedFiles()).isEqualTo(files);
    }

    @Test
    void wrongUploadIsExplained() throws Exception {
        long product = product();
        String path = "/products/" + product + "/images";

        // an empty field of a form means no color
        perform(product, photo(JPEG), "").andExpect(status().isCreated())
                .andExpect(jsonPath("$.colorId").isEmpty());
        mockMvc.perform(admin(multipart(path))).andExpect(status().isBadRequest());
        perform(product, photo(JPEG), "abc").andExpect(status().isBadRequest());
        long deletedColor = color();
        mockMvc.perform(asAdmin(delete("/colors/" + deletedColor)))
                .andExpect(status().isNoContent());
        for (long id : new long[] {999_999, deletedColor}) {
            upload(product, JPEG, id).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Color not found: " + id));
        }
        long deleted = product();
        deleteProduct(deleted);
        for (long id : new long[] {999_999, deleted}) {
            upload(id, JPEG, null).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Product not found: " + id));
        }
    }

    @Test
    void onlyAdminWritesPhotos() throws Exception {
        long product = product();
        long image = image(product, null);
        String path = "/products/" + product + "/images";
        String body = places(product);
        String customer = registerAndLogin();

        mockMvc.perform(multipart(path).file(photo(JPEG))).andExpect(status().isUnauthorized());
        mockMvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(path + "/" + image)).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(path).file(photo(JPEG))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customer))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(put(path), customer).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(withToken(delete(path + "/" + image), customer))
                .andExpect(status().isForbidden());
        assertThat(imageIds(product)).containsExactly(image);
    }

    // === order, colors, showing ===

    @Test
    void adminSetsTheOrderAndColors() throws Exception {
        long product = product();
        addVariant(product);
        long color = color();
        long first = image(product, color);
        long second = image(product, null);
        long third = image(product, null);
        publish(product);
        expectImages(product, first, second, third);
        final Instant updatedAt = updatedAt(product);

        arrange(product, place(third, color), place(first, null), place(second, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images[*].id")
                        .value(contains((int) third, (int) first, (int) second)));

        expectImages(product, third, first, second);
        mockMvc.perform(get("/products/" + slug(product)))
                .andExpect(jsonPath("$.images[0].colorId").value(color))
                .andExpect(jsonPath("$.images[1].colorId").isEmpty())
                .andExpect(jsonPath("$.images[0].url").value(url(third)));
        assertThat(updatedAt(product)).isEqualTo(updatedAt);
        // a new photo goes to the end of the new order
        expectImages(product, third, first, second, image(product, null));
    }

    @Test
    void wrongListChangesNothing() throws Exception {
        long product = product();
        long color = color();
        long first = image(product, color);
        long second = image(product, null);
        final long foreign = image(product(), null);
        String a = place(second, null);
        String b = place(first, null);

        expectRejected(arrange(product, a, b, a), 400, "The photo is in the list twice: " + second);
        expectRejected(arrange(product, a, b, place(foreign, null)), 400,
                "Photo not found: " + foreign);
        expectRejected(arrange(product, a, place(first, 999_999L)), 400,
                "Color not found: 999999");
        expectRejected(arrange(product, a), 409, "The list does not contain all photos of the"
                + " product: reload the page and try again");
        expectRejected(arrange(product, a, "null"), 400, "Validation failed");
        expectRejected(arrange(product, a, "{\"colorId\": 1}"), 400, "Validation failed");
        mockMvc.perform(asAdmin(put("/products/" + product + "/images")).content("{}"))
                .andExpect(status().isBadRequest());
        String[] many = new String[21];
        Arrays.fill(many, a);
        arrange(product, many).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("no more than 20 photos"));
        arrange(999_999, a).andExpect(status().isNotFound());

        expectImages(product, first, second);
        adminView(product).andExpect(jsonPath("$.images[0].colorId").value(color));
    }

    @Test
    void mainPhotoIsOnCardsAndLinks() throws Exception {
        long category = category();
        final long page = published(category);
        final long fabric = published(category);
        final long other = published(category);
        final long bare = published(category);
        mockMvc.perform(asAdmin(post("/products/" + page + "/group"))
                .content("{\"productId\": %d}".formatted(fabric))).andExpect(status().isOk());
        mockMvc.perform(asAdmin(put("/products/" + page + "/recommendations"))
                        .content("{\"productIds\": [%d, %d]}".formatted(other, bare)))
                .andExpect(status().isOk());
        // possible only for products published before photos
        jdbcTemplate.update("delete from product_images where product_id = ?", bare);
        String fabricUrl = url(imageIds(fabric).getFirst());
        String otherUrl = url(imageIds(other).getFirst());

        for (String list : new String[] {"/products?size=100", "/products/new?limit=24"}) {
            String root = list.contains("new") ? "$" : "$.content";
            mockMvc.perform(get(list))
                    .andExpect(jsonPath(root + "[?(@.id == " + other + ")].imageUrl")
                            .value(contains(otherUrl)))
                    .andExpect(jsonPath(root + "[?(@.id == " + bare + ")].imageUrl")
                            .value(contains((Object) null)));
        }
        mockMvc.perform(get("/products/" + slug(page) + "/recommendations"))
                .andExpect(jsonPath("$[0].imageUrl").value(otherUrl))
                .andExpect(jsonPath("$[1].imageUrl").isEmpty());
        mockMvc.perform(get("/products/" + slug(page)))
                .andExpect(jsonPath("$.otherFabrics[0].imageUrl").value(fabricUrl));
        adminView(page)
                .andExpect(jsonPath("$.otherFabrics[0].imageUrl").value(fabricUrl))
                .andExpect(jsonPath("$.recommendations[0].imageUrl").value(otherUrl))
                .andExpect(jsonPath("$.recommendations[1].imageUrl").isEmpty());
        mockMvc.perform(get("/products/" + slug(bare))).andExpect(status().isOk())
                .andExpect(jsonPath("$.images").value(empty()));
    }

    @Test
    void colorOfAPhotoCannotBeDeleted() throws Exception {
        long product = product();
        long color = color();
        long image = image(product, color);

        mockMvc.perform(asAdmin(delete("/colors/" + color)).param("lang", "ru"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Цвет используется в вариантах или фото"
                        + " товаров, удалить его нельзя: " + colorCode(color)));

        arrange(product, place(image, null)).andExpect(status().isOk());
        mockMvc.perform(asAdmin(delete("/colors/" + color))).andExpect(status().isNoContent());
    }

    // === publication and deletion ===

    @Test
    void publicationNeedsAPhoto() throws Exception {
        long product = product();
        expectNotReady(product, "The product needs at least one variant (size and color) to be"
                + " published");
        addVariant(product);
        expectNotReady(product, "The product needs at least one photo to be published");
        image(product, null);
        publish(product);
    }

    @Test
    void deletingTheLastPhotoUnpublishesTheProduct() throws Exception {
        long product = published(category());
        long first = imageIds(product).getFirst();
        final long second = image(product, null);
        final String firstUrl = url(first);
        final Object publishedAt = publishedAt(product);

        deleteImage(product, first).andExpect(status().isNoContent());
        assertThat(isPublished(product)).isTrue();
        assertThat(fetch(firstUrl).statusCode()).isNotEqualTo(200);
        assertThat(imageIds(product)).containsExactly(second);

        deleteImage(product, second).andExpect(status().isNoContent());
        assertThat(isPublished(product)).isFalse();
        assertThat(publishedAt(product)).isEqualTo(publishedAt);

        image(product, null);
        assertThat(isPublished(product)).isFalse();
    }

    @Test
    void unknownPhotoOrProductIsNotFound() throws Exception {
        long product = product();
        long foreign = image(product(), null);
        for (long id : new long[] {999_999, foreign}) {
            deleteImage(product, id).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Photo not found: " + id));
        }
        long deleted = product();
        deleteProduct(deleted);
        for (long id : new long[] {999_999, deleted}) {
            deleteImage(id, foreign).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Product not found: " + id));
        }
        assertThat(fetch(url(foreign)).statusCode()).isEqualTo(200);
    }

    @Test
    void deletedProductTakesItsPhotosAlong() throws Exception {
        long product = product();
        long color = color();
        final String first = url(image(product, color));
        final String second = url(image(product, null));

        deleteProduct(product);

        assertThat(imageIds(product)).isEmpty();
        assertThat(fetch(first).statusCode()).isNotEqualTo(200);
        assertThat(fetch(second).statusCode()).isNotEqualTo(200);
        mockMvc.perform(asAdmin(delete("/colors/" + color))).andExpect(status().isNoContent());
    }

    // === concurrent requests ===

    @Test
    void fileIsRemovedIfTheProductIsDeletedDuringTheUpload() throws Exception {
        long product = product();
        final int files = storedFiles();

        assertThat(secondWaitsForFirst(() -> productService.delete(product),
                () -> imageService.upload(product, JPEG, null)))
                .isInstanceOf(EntityNotFoundException.class);

        assertThat(storedFiles()).isEqualTo(files);
        assertThat(imageIds(product)).isEmpty();
    }

    @Test
    void deletingTheLastTwoPhotosAtOnceUnpublishesTheProduct() throws Exception {
        long product = published(category());
        long first = imageIds(product).getFirst();
        long second = image(product, null);

        assertThat(secondWaitsForFirst(() -> imageService.delete(product, first),
                () -> imageService.delete(product, second))).isNull();

        assertThat(imageIds(product)).isEmpty();
        assertThat(isPublished(product)).isFalse();
    }

    @Test
    void publishFailsWhenTheLastPhotoIsBeingDeleted() throws Exception {
        long product = published(category());
        long only = imageIds(product).getFirst();

        assertThat(secondWaitsForFirst(() -> imageService.delete(product, only),
                () -> productService.publish(product)))
                .isInstanceOf(ConflictException.class).hasMessage("product.image-required");

        assertThat(isPublished(product)).isFalse();
    }

    @Test
    void twoUploadsAtOnceDoNotExceedTheLimit() throws Exception {
        long product = product();
        addRows(product, 19);
        final int files = storedFiles();

        assertThat(secondWaitsForFirst(() -> imageService.upload(product, JPEG, null),
                () -> imageService.upload(product, PNG, null)))
                .isInstanceOf(ConflictException.class).hasMessage("image.limit-reached [20]");

        assertThat(imageIds(product)).hasSize(20);
        assertThat(storedFiles()).isEqualTo(files + 1);
    }

    @Test
    void colorBeingPutOnAPhotoCannotBeDeleted() throws Exception {
        long product = product();
        long uploaded = color();
        assertThat(secondWaitsForFirst(() -> imageService.upload(product, JPEG, uploaded),
                () -> colorService.delete(uploaded))).isInstanceOf(ConflictException.class);

        long image = imageIds(product).getFirst();
        long assigned = color();
        assertThat(secondWaitsForFirst(() -> imageService.arrange(product,
                        List.of(new ImagePlaceDto(image, assigned))),
                () -> colorService.delete(assigned))).isInstanceOf(ConflictException.class);
    }

    @Test
    void photoCannotGetAColorBeingDeleted() throws Exception {
        long product = product();
        long image = image(product, null);
        final int files = storedFiles();
        long color = color();
        assertThat(secondWaitsForFirst(() -> colorService.delete(color),
                () -> imageService.upload(product, JPEG, color)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("color.not-found [" + color + "]");
        assertThat(storedFiles()).isEqualTo(files);

        long other = color();
        assertThat(secondWaitsForFirst(() -> colorService.delete(other),
                () -> imageService.arrange(product, List.of(new ImagePlaceDto(image, other)))))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("color.not-found [" + other + "]");
    }

    // === queries ===

    @Test
    void queryCountDoesNotDependOnPhotos() throws Exception {
        long category = category();
        published(category);
        long product = published(category);
        String[] urls = {"/products?size=2", "/products/new?limit=2", "/products/" + slug(product),
            "/products/" + slug(product) + "/recommendations"};
        long[] few = new long[urls.length];
        for (int i = 0; i < urls.length; i++) {
            few[i] = statements(urls[i]);
        }
        jdbcTemplate.queryForList("select id from products where is_published", Long.class)
                .forEach(id -> addRows(id, 4));
        for (int i = 0; i < urls.length; i++) {
            assertThat(statements(urls[i])).as(urls[i]).isEqualTo(few[i]);
        }
    }

    // === helpers ===

    /**
     * Runs the first action and keeps its transaction open until the second one, in another
     * thread, waits for a lock; then commits. Returns what the second one threw, or null.
     */
    private Throwable secondWaitsForFirst(Runnable first, Runnable second) throws Exception {
        CompletableFuture<Throwable> result = new TransactionTemplate(transactionManager)
                .execute(status -> {
                    first.run();
                    CompletableFuture<Throwable> started = CompletableFuture.supplyAsync(() -> {
                        try {
                            second.run();
                            return null;
                        } catch (RuntimeException e) {
                            return e;
                        }
                    });
                    awaitLockWait(started);
                    return started;
                });
        return result.get(10, TimeUnit.SECONDS);
    }

    private void awaitLockWait(CompletableFuture<Throwable> second) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (jdbcTemplate.queryForObject(
                "select count(*) from pg_locks where not granted", Integer.class) == 0) {
            assertThat(second).as("the second request must wait, not finish").isNotDone();
            assertThat(Instant.now()).as("no lock wait within 10 s").isBefore(deadline);
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }

    private static MockMultipartFile photo(byte[] content) {
        return new MockMultipartFile("file", "my dress.jpg", "image/jpeg", content);
    }

    private ResultActions perform(long product, MockMultipartFile file, String colorId)
            throws Exception {
        MockMultipartHttpServletRequestBuilder request =
                multipart("/products/" + product + "/images").file(file);
        if (colorId != null) {
            request.param("colorId", colorId);
        }
        return mockMvc.perform(admin(request));
    }

    private ResultActions upload(long product, byte[] content, Long colorId) throws Exception {
        return perform(product, photo(content), colorId == null ? null : colorId.toString());
    }

    private long image(long product, Long colorId) throws Exception {
        return id(upload(product, JPEG, colorId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    /** Rows without files, faster than uploads. */
    private void addRows(long product, int count) {
        for (int i = 0; i < count; i++) {
            jdbcTemplate.update("insert into product_images (product_id, storage_key, sort_order)"
                    + " values (?, ?, ?)", product, "products/" + UUID.randomUUID() + ".jpg", i);
        }
    }

    /** A JPEG of the given size through the real port. */
    private HttpResponse<String> send(String path, String language, int size) throws Exception {
        return sendForm(path, language, form("a.jpg", Arrays.copyOf(JPEG, size)));
    }

    private static byte[] form(String fileName, byte[] file) {
        ByteArrayOutputStream body = new ByteArrayOutputStream(file.length + 1000);
        body.writeBytes(("--test-boundary\r\nContent-Disposition: form-data; name=\"file\";"
                + " filename=\"" + fileName + "\"\r\nContent-Type: image/jpeg\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.writeBytes(file);
        body.writeBytes("\r\n--test-boundary--\r\n".getBytes(StandardCharsets.US_ASCII));
        return body.toByteArray();
    }

    private HttpResponse<String> sendForm(String path, String language, byte[] form)
            throws Exception {
        return httpClient.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + adminToken)
                .header("Accept-Language", language)
                .header("Content-Type", "multipart/form-data; boundary=test-boundary")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofByteArray(form)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static void expectTooLarge(HttpResponse<String> response, String text) {
        assertThat(response.statusCode()).isEqualTo(413);
        assertThat((String) JsonPath.read(response.body(), "$.detail")).isEqualTo(text);
    }

    private HttpResponse<byte[]> fetch(String url) throws Exception {
        return httpClient.send(HttpRequest.newBuilder(URI.create(url)).build(),
                HttpResponse.BodyHandlers.ofByteArray());
    }

    private int storedFiles() {
        return (int) s3Client.listObjectsV2Paginator(
                        request -> request.bucket(storageProperties.bucket()))
                .contents().stream().count();
    }

    private static String place(long id, Long colorId) {
        return "{\"id\": %d, \"colorId\": %d}".formatted(id, colorId);
    }

    private String places(long product) {
        return "{\"images\": [" + imageIds(product).stream().map(id -> place(id, null))
                .collect(Collectors.joining(",")) + "]}";
    }

    private ResultActions arrange(long product, String... places) throws Exception {
        return mockMvc.perform(asAdmin(put("/products/" + product + "/images"))
                .content("{\"images\": [" + String.join(",", places) + "]}"));
    }

    private static void expectRejected(ResultActions result, int status, String detail)
            throws Exception {
        result.andExpect(status().is(status)).andExpect(jsonPath("$.detail").value(detail));
    }

    private void expectImages(long product, long... ids) throws Exception {
        Integer[] expected = Arrays.stream(ids).mapToObj(id -> (int) id).toArray(Integer[]::new);
        adminView(product).andExpect(jsonPath("$.images[*].id").value(contains(expected)));
        if (isPublished(product)) {
            mockMvc.perform(get("/products/" + slug(product)))
                    .andExpect(jsonPath("$.images[*].id").value(contains(expected)));
        }
    }

    private void expectNotReady(long product, String detail) throws Exception {
        expectRejected(mockMvc.perform(asAdmin(post("/products/" + product + "/publish"))),
                409, detail);
    }

    private ResultActions deleteImage(long product, long image) throws Exception {
        return mockMvc.perform(asAdmin(delete("/products/" + product + "/images/" + image)));
    }

    private void deleteProduct(long id) throws Exception {
        mockMvc.perform(asAdmin(delete("/products/" + id))).andExpect(status().isNoContent());
    }

    private ResultActions adminView(long product) throws Exception {
        return mockMvc.perform(asAdmin(get("/products/" + product + "/admin")))
                .andExpect(status().isOk());
    }

    private List<Long> imageIds(long product) {
        return jdbcTemplate.queryForList("select id from product_images where product_id = ?"
                + " order by sort_order, id", Long.class, product);
    }

    private String url(long image) {
        return storageProperties.publicUrl() + "/" + jdbcTemplate.queryForObject(
                "select storage_key from product_images where id = ?", String.class, image);
    }

    private boolean isPublished(long product) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select is_published from products where id = ?", Boolean.class, product));
    }

    private Object publishedAt(long product) {
        return jdbcTemplate.queryForObject(
                "select published_at from products where id = ?", java.sql.Timestamp.class,
                product);
    }

    private Instant updatedAt(long product) {
        return jdbcTemplate.queryForObject("select updated_at from products where id = ?",
                java.sql.Timestamp.class, product).toInstant();
    }

    private String slug(long product) {
        return jdbcTemplate.queryForObject(
                "select slug from products where id = ?", String.class, product);
    }

    private String colorCode(long id) {
        return jdbcTemplate.queryForObject(
                "select code from colors where id = ?", String.class, id);
    }

    private long statements(String url) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mockMvc.perform(get(url)).andExpect(status().isOk());
        return statistics.getPrepareStatementCount();
    }

    private long category() throws Exception {
        return create("/categories", """
                {"slug": "%s", "translations": {"en": {"name": "Category"}}}
                """.formatted(unique("cat")));
    }

    private long color() throws Exception {
        return create("/colors", """
                {"code": "%s", "hex": "#D8C3A5", "translations": {"en": {"name": "Sand"}}}
                """.formatted(unique("color")));
    }

    /** A draft in a category of its own, without variants and photos. */
    private long product() throws Exception {
        return product(category());
    }

    private long product(long category) throws Exception {
        return create("/products", """
                {"categoryId": %d, "slug": "%s", "basePrice": 89.00,
                 "translations": {"en": {"title": "Dress", "description": "Loose fit",
                                         "fabric": "Linen"}}}
                """.formatted(category, unique("item")));
    }

    /** With one variant in stock and one photo. */
    private long published(long category) throws Exception {
        long id = product(category);
        addVariant(id);
        image(id, null);
        publish(id);
        return id;
    }

    private void addVariant(long product) throws Exception {
        Long size = jdbcTemplate.queryForObject(
                "select id from sizes where code = 'M' and not is_deleted", Long.class);
        create("/products/" + product + "/variants",
                "{\"sizeId\": %d, \"colorId\": %d, \"stock\": 1}".formatted(size, color()));
    }

    private void publish(long product) throws Exception {
        mockMvc.perform(asAdmin(post("/products/" + product + "/publish")))
                .andExpect(status().isOk());
    }

    private long create(String path, String body) throws Exception {
        return id(mockMvc.perform(asAdmin(post(path)).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private static long id(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private MockMultipartHttpServletRequestBuilder admin(
            MockMultipartHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return withToken(request, adminToken);
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request,
                                                           String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private String registerAndLogin() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "secret-password",
                                 "repeatPassword": "secret-password",
                                 "firstName": "Anna", "lastName": "Berzina"}
                                """.formatted(email)))
                .andExpect(status().isCreated());
        return login(email, "secret-password");
    }

    private String login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"password\": \"%s\"}"
                                .formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }
}
