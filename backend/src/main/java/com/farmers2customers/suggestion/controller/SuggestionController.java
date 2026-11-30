package com.farmers2customers.suggestion.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.suggestion.service.SuggestionService;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/v1/product-suggestions")
public class SuggestionController {

    public record SuggestRequest(@NotBlank @Size(max = 200) String productName,
                                 @Size(max = 40) String category,
                                 @Size(max = 100) String brand,
                                 @Size(max = 1000) String description) {}

    private final SuggestionService service;

    public SuggestionController(SuggestionService service) {
        this.service = service;
    }

    @GetMapping
    public Page<SuggestionService.SuggestionView> mine(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PageableDefault(size = 20) Pageable pageable) {
        return service.mine(principal.userId(), pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SuggestionService.SuggestionView submit(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestBody SuggestRequest req) {
        return service.submit(principal.userId(), req.productName(), req.category(),
                req.brand(), req.description());
    }
}
