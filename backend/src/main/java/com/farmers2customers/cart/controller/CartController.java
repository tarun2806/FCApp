package com.farmers2customers.cart.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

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
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;

import jakarta.validation.Valid;

/**
 * Customer cart endpoints (contract §cart). Authenticated users act on their
 * own cart; guests act on a cart keyed by an unguessable X-Guest-Token header
 * (UUID format). Order placement and cart migration remain authenticated.
 */
@RestController
@RequestMapping("/api/v1/cart")
public class CartController {

    private static final Pattern GUEST_TOKEN =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private final CartService cartService;
    private final CartMigrationService migrationService;

    public CartController(CartService cartService, CartMigrationService migrationService) {
        this.cartService = cartService;
        this.migrationService = migrationService;
    }

    private record Owner(Long userId, String guestToken) {
        boolean isGuest() { return userId == null; }
    }

    /**
     * Resolve the cart owner: the authenticated principal wins; otherwise a
     * well-formed guest token is required. Anything else is rejected — a guest
     * token is a capability, never trusted beyond its own cart row.
     */
    private Owner owner(AppUserPrincipal principal, String guestTokenHeader) {
        if (principal != null) {
            return new Owner(principal.userId(), null);
        }
        if (guestTokenHeader != null && GUEST_TOKEN.matcher(guestTokenHeader).matches()) {
            return new Owner(null, guestTokenHeader);
        }
        throw ApiException.unauthorized(ErrorCode.UNAUTHENTICATED, "Authentication or guest cart token required");
    }

    @GetMapping
    public CartDto get(@AuthenticationPrincipal AppUserPrincipal principal,
                       @RequestHeader(value = "X-Guest-Token", required = false) String guestToken) {
        Owner o = owner(principal, guestToken);
        return o.isGuest()
                ? cartService.toDto(cartService.requireCartGuest(o.guestToken()))
                : cartService.toDto(cartService.requireCart(o.userId()));
    }

    @PutMapping("/context")
    public ContextResponse setContext(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
                                      @Valid @RequestBody ContextRequest req) {
        Owner o = owner(principal, guestToken);
        if (o.isGuest()) {
            if (req.storeId() == null) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "Guests must provide storeId (delivery outlet) for cart context");
            }
            return migrationService.setGuestContext(o.guestToken(), req.storeId());
        }
        if (req.addressId() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "addressId is required");
        }
        return migrationService.setContext(o.userId(), req.addressId());
    }

    @PutMapping("/items/{variantId}")
    public CartDto addItem(@AuthenticationPrincipal AppUserPrincipal principal,
                           @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
                           @PathVariable Long variantId,
                           @Valid @RequestBody QuantityRequest req) {
        Owner o = owner(principal, guestToken);
        return o.isGuest()
                ? cartService.addItemGuest(o.guestToken(), variantId, req.quantity())
                : cartService.addItem(o.userId(), variantId, req.quantity());
    }

    @DeleteMapping("/items/{variantId}")
    public CartDto removeItem(@AuthenticationPrincipal AppUserPrincipal principal,
                              @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
                              @PathVariable Long variantId) {
        Owner o = owner(principal, guestToken);
        return o.isGuest()
                ? cartService.removeItemGuest(o.guestToken(), variantId)
                : cartService.removeItem(o.userId(), variantId);
    }

    /**
     * Product-level cart item for variantless catalogue products (SHARED stock
     * tracked at product scope, variantId NULL). Variant-bearing products must
     * use the variant-keyed endpoints.
     */
    @PutMapping("/items/product/{productId}")
    public CartDto addProductItem(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
                                  @PathVariable Long productId,
                                  @Valid @RequestBody QuantityRequest req) {
        Owner o = owner(principal, guestToken);
        return o.isGuest()
                ? cartService.addProductItemGuest(o.guestToken(), productId, req.quantity())
                : cartService.addProductItem(o.userId(), productId, req.quantity());
    }

    @DeleteMapping("/items/product/{productId}")
    public CartDto removeProductItem(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
                                     @PathVariable Long productId) {
        Owner o = owner(principal, guestToken);
        return o.isGuest()
                ? cartService.removeProductItemGuest(o.guestToken(), productId)
                : cartService.removeProductItem(o.userId(), productId);
    }

    @PostMapping("/validate")
    public CartValidationDto validate(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @RequestHeader(value = "X-Guest-Token", required = false) String guestToken) {
        Owner o = owner(principal, guestToken);
        return o.isGuest()
                ? cartService.validateGuest(o.guestToken())
                : cartService.validate(o.userId());
    }

    /**
     * Merge a guest cart into the authenticated user's cart after sign-in.
     * The guest token is single-use: the guest cart row is adopted or deleted.
     */
    @PostMapping("/merge")
    @PreAuthorize("isAuthenticated()")
    public CartDto merge(@AuthenticationPrincipal AppUserPrincipal principal,
                         @Valid @RequestBody MergeRequest req) {
        return cartService.mergeGuestCart(principal.userId(), req.guestToken());
    }

    @PostMapping("/migration/preview")
    @PreAuthorize("isAuthenticated()")
    public MigrationPreviewDto preview(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @RequestBody(required = false) PreviewRequest req) {
        return migrationService.preview(principal.userId(),
                req == null ? null : req.addressId(),
                req == null ? null : req.storeId());
    }

    @PostMapping("/migration/confirm")
    @PreAuthorize("isAuthenticated()")
    public CartDto confirm(@AuthenticationPrincipal AppUserPrincipal principal,
                           @RequestHeader("Idempotency-Key") String idempotencyKey,
                           @Valid @RequestBody MigrationRequest req) {
        return migrationService.confirm(principal.userId(), req.migrationId(), idempotencyKey);
    }

    @PostMapping("/migration/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("isAuthenticated()")
    public void cancel(@AuthenticationPrincipal AppUserPrincipal principal,
                       @Valid @RequestBody MigrationRequest req) {
        migrationService.cancel(principal.userId(), req.migrationId());
    }

    public record ContextRequest(Long addressId, Long storeId) {}
    public record QuantityRequest(@jakarta.validation.constraints.NotNull BigDecimal quantity) {}
    public record PreviewRequest(Long addressId, Long storeId) {}
    public record MigrationRequest(@jakarta.validation.constraints.NotNull Long migrationId) {}
    public record MergeRequest(@jakarta.validation.constraints.NotNull String guestToken) {}
}
