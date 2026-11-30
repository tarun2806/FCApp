package com.farmers2customers.catalog.service;

/**
 * Product image storage abstraction. The local-disk implementation
 * ({@link LocalImageStorageService}) is active when
 * {@code f2c.storage.backend=local} (default); object-storage backends can
 * implement the same contract.
 */
public interface ImageStorageService {

    /**
     * Stores image bytes and returns the public URL/path to persist on
     * product_images.image_url.
     */
    String store(Long productId, byte[] content, String originalName, String contentType);

    /** Best-effort delete of a previously stored image. */
    void delete(String storedUrl);
}
