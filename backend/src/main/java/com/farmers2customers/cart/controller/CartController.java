package com.farmers2customers.cart.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.cart.dto.CartDto;
import com.farmers2customers.cart.dto.CartValidationDto;
import com.farmers2customers.cart.dto.ContextResponse;
import com.farmers2customers.cart.dto.MigrationPreviewDto;
import com.farmers2customers.cart.service.CartMigrationService;
import com.farmers2customers.cart.service.CartService;
import com.farmers2customers.common.security.AppUserPrincipal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Customer cart endpoints (contract §cart). All require authentication. */
@RestController
@RequestMapping("/api/v1/cart")
@PreAuthorize("isAuthenticated()")
public class CartController {

    private final CartService cartService;
    private final CartMigrationService migrationService;

    public CartController(CartService cartService, CartMigrationService migrationService) {
        this.cartService = cartService;
        this.migrationService = migrationService;
    }

    @GetMapping
    public CartDto get(@AuthenticationPrincipal AppUserPrincipal principal) {
        return cartService.toDto(cartService.requireCart(principal.userId()));
    }

    @PutMapping("/context")
    public ContextResponse setContext(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @Valid @RequestBody ContextRequest req) {
        return migrationService.setContext(principal.userId(), req.addressId());
    }

    @PutMapping("/items/{variantId}")
    public CartDto addItem(@AuthenticationPrincipal AppUserPrincipal principal,
                           @PathVariable Long variantId,
                           @Valid @RequestBody QuantityRequest req) {
        return cartService.addItem(principal.userId(), variantId, req.quantity());
    }

    @DeleteMapping("/items/{variantId}")
    public CartDto removeItem(@AuthenticationPrincipal AppUserPrincipal principal,
                              @PathVariable Long variantId) {
        return cartService.removeItem(principal.userId(), variantId);
    }

    /**
     * Product-level cart item for variantless catalogue products (SHARED stock
     * tracked at product scope, variantId NULL). Variant-bearing products must
     * use the variant-keyed endpoints.
     */
    @PutMapping("/items/product/{productId}")
    public CartDto addProductItem(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @PathVariable Long productId,
                                  @Valid @RequestBody QuantityRequest req) {
        return cartService.addProductItem(principal.userId(), productId, req.quantity());
    }

    @DeleteMapping("/items/product/{productId}")
    public CartDto removeProductItem(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @PathVariable Long productId) {
        return cartService.removeProductItem(principal.userId(), productId);
    }

    @PostMapping("/validate")
    public CartValidationDto validate(@AuthenticationPrincipal AppUserPrincipal principal) {
        return cartService.validate(principal.userId());
    }

    @PostMapping("/migration/preview")
    public MigrationPreviewDto preview(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @RequestBody(required = false) PreviewRequest req) {
        return migrationService.preview(principal.userId(),
                req == null ? null : req.addressId(),
                req == null ? null : req.storeId());
    }

    @PostMapping("/migration/confirm")
    public CartDto confirm(@AuthenticationPrincipal AppUserPrincipal principal,
                           @RequestHeader("Idempotency-Key") String idempotencyKey,
                           @Valid @RequestBody MigrationRequest req) {
        return migrationService.confirm(principal.userId(), req.migrationId(), idempotencyKey);
    }

    @PostMapping("/migration/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal AppUserPrincipal principal,
                       @Valid @RequestBody MigrationRequest req) {
        migrationService.cancel(principal.userId(), req.migrationId());
    }

    public record ContextRequest(@NotNull Long addressId) {}
    public record QuantityRequest(@NotNull BigDecimal quantity) {}
    public record PreviewRequest(Long addressId, Long storeId) {}
    public record MigrationRequest(@NotNull Long migrationId) {}
}
