package com.farmers2customers.catalog.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.farmers2customers.common.error.ApiException;

class S3ImageStorageServiceTest {

    // The constructor only builds a client object (no network I/O); validation
    // runs before any S3 call, so these paths never touch AWS.
    private final S3ImageStorageService svc =
            new S3ImageStorageService("test-bucket", "ap-south-1", "https://cdn.example.com");

    @Test
    void rejectsOversizedImage() {
        ApiException e = assertThrows(ApiException.class,
                () -> svc.store(1L, new byte[6 * 1024 * 1024], "big.png", "image/png"));
        assertTrue(e.getMessage().contains("5MB"));
    }

    @Test
    void rejectsUnsupportedType() {
        ApiException e = assertThrows(ApiException.class,
                () -> svc.store(1L, new byte[]{1, 2, 3}, "x.gif", "image/gif"));
        assertTrue(e.getMessage().contains("Unsupported"));
    }

    @Test
    void rejectsEmptyImage() {
        ApiException e = assertThrows(ApiException.class,
                () -> svc.store(1L, new byte[0], "x.png", "image/png"));
        assertTrue(e.getMessage().contains("Empty"));
    }
}
