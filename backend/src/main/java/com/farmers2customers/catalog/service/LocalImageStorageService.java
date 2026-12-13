package com.farmers2customers.catalog.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

/** Local-disk image storage for development. Path: {f2c.upload.dir}/products/{id}/{uuid}.{ext}. */
@Service
@ConditionalOnProperty(name = "f2c.storage.backend", havingValue = "local", matchIfMissing = true)
public class LocalImageStorageService implements ImageStorageService {

    private static final Set<String> ALLOWED = Set.of("image/jpeg", "image/png", "image/webp");
    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final Path root;

    public LocalImageStorageService(@Value("${f2c.upload.dir:uploads}") String dir) {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
    }

    @Override
    public String store(Long productId, byte[] content, String originalName, String contentType) {
        if (content == null || content.length == 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Empty file");
        }
        if (content.length > MAX_BYTES) {
            throw ApiException.badRequest(ErrorCode.PAYLOAD_TOO_LARGE, "Image exceeds 5MB limit");
        }
        if (contentType == null || !ALLOWED.contains(contentType)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unsupported image type: " + contentType);
        }
        String ext = switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "bin";
        };
        try {
            Path dir = root.resolve("products").resolve(String.valueOf(productId));
            Files.createDirectories(dir);
            String name = UUID.randomUUID() + "." + ext;
            Path target = dir.resolve(name);
            Files.write(target, content);
            return "/uploads/products/" + productId + "/" + name;
        } catch (IOException e) {
            throw ApiException.badRequest(ErrorCode.INTERNAL_ERROR, "Failed to store image");
        }
    }

    @Override
    public void delete(String storedUrl) {
        if (storedUrl == null || !storedUrl.startsWith("/uploads/")) {
            return;
        }
        try {
            Path p = root.resolve(storedUrl.substring("/uploads/".length())).normalize();
            if (!p.startsWith(root)) {
                return;
            }
            Files.deleteIfExists(p);
        } catch (IOException ignored) {
            // best-effort cleanup
        }
    }
}
