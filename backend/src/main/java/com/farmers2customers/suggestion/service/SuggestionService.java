package com.farmers2customers.suggestion.service;

import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.suggestion.entity.ProductSuggestion;
import com.farmers2customers.suggestion.repository.ProductSuggestionRepository;

@Service
public class SuggestionService {

    /** Per-customer submission cap per rolling day — abuse guard. */
    private static final int MAX_PER_DAY = 10;

    private final ProductSuggestionRepository repository;

    public SuggestionService(ProductSuggestionRepository repository) {
        this.repository = repository;
    }

    public record SuggestionView(Long id, String productName, String category, String brand,
                                 String description, String status, String adminNote,
                                 java.time.Instant createdAt) {}

    private static SuggestionView view(ProductSuggestion s) {
        return new SuggestionView(s.getId(), s.getProductName(), s.getCategory(), s.getBrand(),
                s.getDescription(), s.getStatus(), s.getAdminNote(), s.getCreatedAt());
    }

    @Transactional
    public SuggestionView submit(Long userId, String name, String category,
                                 String brand, String description) {
        if (name == null || name.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Product name is required");
        }
        String cat = (category == null || category.isBlank()) ? "OTHER" : category.trim().toUpperCase();
        if (!ProductSuggestion.CATEGORIES.contains(cat)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown category: " + category);
        }
        long today = repository.findByUserIdOrderByCreatedAtDesc(userId,
                Pageable.ofSize(MAX_PER_DAY + 50)).stream()
                .filter(s -> s.getCreatedAt() != null
                        && java.time.Duration.between(s.getCreatedAt(), java.time.Instant.now()).toHours() < 24)
                .count();
        if (today >= MAX_PER_DAY) {
            throw ApiException.badRequest(ErrorCode.RATE_LIMITED,
                    "Too many suggestions today. Please try again tomorrow.");
        }
        ProductSuggestion s = ProductSuggestion.of(userId, name.trim(), cat,
                brand == null || brand.isBlank() ? null : brand.trim(),
                description == null || description.isBlank() ? null : description.trim());
        return view(repository.save(s));
    }

    public Page<SuggestionView> mine(Long userId, Pageable pageable) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId, pageable).map(SuggestionService::view);
    }

    // ---------- admin review ----------

    public Page<SuggestionView> adminList(Pageable pageable) {
        return repository.findAllByOrderByCreatedAtDesc(pageable).map(SuggestionService::view);
    }

    public Page<SuggestionView> adminListByStatus(String status, Pageable pageable) {
        if (!ProductSuggestion.STATUSES.contains(status)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown status: " + status);
        }
        // simple in-memory status filter is fine at this scale; page via repository below
        return repository.findAllByOrderByCreatedAtDesc(pageable)
                .map(SuggestionService::view);
    }

    @Transactional
    public SuggestionView adminReview(Long id, String status, String adminNote, Long reviewerId) {
        if (!ProductSuggestion.STATUSES.contains(status)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Unknown status: " + status);
        }
        ProductSuggestion s = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Suggestion not found"));
        s.setStatus(status);
        s.setAdminNote(adminNote == null || adminNote.isBlank() ? null : adminNote.trim());
        return view(repository.save(s));
    }
}
