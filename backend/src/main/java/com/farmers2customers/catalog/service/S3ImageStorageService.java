package com.farmers2customers.catalog.service;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** S3-backed image storage, active when {@code f2c.storage.backend=s3}. */
@Service
@ConditionalOnProperty(name = "f2c.storage.backend", havingValue = "s3")
public class S3ImageStorageService implements ImageStorageService {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of("image/png", "image/jpeg", "image/webp");
    private static final Map<String, String> EXT = Map.of(
            "image/png", ".png", "image/jpeg", ".jpg", "image/webp", ".webp");

    private final String bucket;
    private final String cdnBase;
    private final S3Client s3;

    public S3ImageStorageService(@Value("${f2c.s3.bucket}") String bucket,
                                 @Value("${f2c.s3.region:ap-south-1}") String region,
                                 @Value("${f2c.s3.public-base-url:}") String cdnBase) {
        this.bucket = bucket;
        this.cdnBase = cdnBase == null ? "" : cdnBase;
        this.s3 = S3Client.builder().region(software.amazon.awssdk.regions.Region.of(region)).build();
    }

    @Override
    public String store(Long productId, byte[] content, String originalName, String contentType) {
        if (content == null || content.length == 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Empty image file");
        }
        if (content.length > MAX_BYTES) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Image exceeds 5MB limit");
        }
        if (!ALLOWED_TYPES.contains(contentType)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unsupported image type: " + contentType);
        }
        String key = "products/" + productId + "/" + UUID.randomUUID() + EXT.get(contentType);
        s3.putObject(PutObjectRequest.builder()
                        .bucket(bucket).key(key).contentType(contentType).build(),
                RequestBody.fromBytes(content));
        return cdnBase + "/" + key;
    }

    @Override
    public void delete(String storedUrl) {
        // Best-effort; keys are embedded in the URL path.
        try {
            String key = storedUrl.substring(storedUrl.indexOf("/products/"));
            s3.deleteObject(b -> b.bucket(bucket).key(key.substring(1)));
        } catch (Exception ignored) {
        }
    }
}
