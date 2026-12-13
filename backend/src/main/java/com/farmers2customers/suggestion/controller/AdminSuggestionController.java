package com.farmers2customers.suggestion.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.suggestion.service.SuggestionService;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Admin review queue for customer product suggestions. */
@RestController
@RequestMapping("/api/v1/admin/product-suggestions")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
public class AdminSuggestionController {

    public record ReviewRequest(@NotBlank String status, @Size(max = 500) String adminNote) {}

    private final SuggestionService service;
    private final AuditService auditService;

    public AdminSuggestionController(SuggestionService service, AuditService auditService) {
        this.service = service;
        this.auditService = auditService;
    }

    @GetMapping
    public Page<SuggestionService.SuggestionView> list(
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20) Pageable pageable) {
        return service.adminList(pageable);
    }

    @PostMapping("/{id}/review")
    public SuggestionService.SuggestionView review(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long id,
            @RequestBody ReviewRequest req) {
        var view = service.adminReview(id, req.status(), req.adminNote(), principal.userId());
        auditService.recordChange(principal.userId(), "STAFF", "SUGGESTION_REVIEWED",
                "product_suggestion", String.valueOf(id), null, null, null, null);
        return view;
    }
}
