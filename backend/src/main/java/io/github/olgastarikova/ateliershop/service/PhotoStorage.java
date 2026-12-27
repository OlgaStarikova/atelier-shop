package io.github.olgastarikova.ateliershop.service;

import java.util.Collection;

/** Photo files. Their keys are in the database, the files are in an S3-compatible storage. */
public interface PhotoStorage {

    /** Throws StorageUnavailableException if the file could not be saved. */
    void save(String key, byte[] content, String contentType);

    /** Never throws: a file that could not be deleted is only logged. */
    void delete(Collection<String> keys);

    /** The same after the current transaction commits; nothing is deleted on rollback. */
    void deleteAfterCommit(Collection<String> keys);

    /** Public address of the file. */
    String url(String key);
}
