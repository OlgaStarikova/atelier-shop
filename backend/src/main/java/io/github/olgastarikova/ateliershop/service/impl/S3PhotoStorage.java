package io.github.olgastarikova.ateliershop.service.impl;

import io.github.olgastarikova.ateliershop.config.StorageProperties;
import io.github.olgastarikova.ateliershop.exception.StorageUnavailableException;
import io.github.olgastarikova.ateliershop.service.PhotoStorage;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;

@Slf4j
@Service
@RequiredArgsConstructor
public class S3PhotoStorage implements PhotoStorage {

    /** A key is never reused, so browsers may keep the photo for good. */
    private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final S3Client s3Client;
    private final StorageProperties properties;

    @Override
    public void save(String key, byte[] content, String contentType) {
        try {
            s3Client.putObject(request -> request
                    .bucket(properties.bucket())
                    .key(key)
                    .contentType(contentType)
                    .cacheControl(CACHE_CONTROL)
                    .overrideConfiguration(override ->
                            override.apiCallTimeout(properties.writeTimeout())),
                    RequestBody.fromBytes(content));
        } catch (SdkException e) {
            log.error("Photo {} not saved: {}", key, e.toString());
            throw new StorageUnavailableException();
        }
    }

    @Override
    public void delete(Collection<String> keys) {
        if (keys.isEmpty()) {
            return;
        }
        List<ObjectIdentifier> objects = keys.stream()
                .map(key -> ObjectIdentifier.builder().key(key).build())
                .toList();
        try {
            s3Client.deleteObjects(request -> request
                            .bucket(properties.bucket())
                            .delete(delete -> delete.objects(objects))
                            .overrideConfiguration(override ->
                                    override.apiCallTimeout(properties.deleteTimeout())))
                    .errors().forEach(error -> log.warn("Photo file {} is left in the storage: {}",
                            error.key(), error.code()));
        } catch (SdkException e) {
            log.warn("Photo files {} are left in the storage: {}", keys, e.toString());
        }
    }

    @Override
    public void deleteAfterCommit(Collection<String> keys) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        delete(keys);
                    }
                });
    }

    @Override
    public String url(String key) {
        return properties.publicUrl() + "/" + key;
    }
}
