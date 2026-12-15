package com.farmers2customers.delivery.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.delivery.service.DeliveryService;
import com.farmers2customers.store.service.OutletScopeService;

import jakarta.validation.constraints.NotBlank;

/** Delivery provider admin + per-order delivery booking endpoints. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminDeliveryController {

    public record ProviderUpdate(Boolean enabled, Integer priority, Map<String, Object> config) {}

    public record BookRequest(@NotBlank String providerCode, BigDecimal deliveryCharge) {}

    public record ProofRequest(@NotBlank String method, String reference, String note) {}

    public record FailureResolutionRequest(@NotBlank String action, String note) {}

    private final DeliveryService deliveryService;
    private final OutletScopeService outletScope;
    private final AuditService auditService;

    public AdminDeliveryController(DeliveryService deliveryService,
                                   OutletScopeService outletScope,
                                   AuditService auditService) {
        this.deliveryService = deliveryService;
        this.outletScope = outletScope;
        this.auditService = auditService;
    }

    private void requireOutletAccess(AppUserPrincipal principal, Long storeId) {
        if (!outletScope.hasAccess(principal.userId(), principal.roles(), storeId)) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "No access to this outlet");
        }
    }

    @GetMapping("/delivery-providers")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public List<DeliveryService.ProviderDto> providers() {
        return deliveryService.listProviders();
    }

    @PutMapping("/delivery-providers/{code}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public DeliveryService.ProviderDto updateProvider(@AuthenticationPrincipal AppUserPrincipal principal,
                                                      @PathVariable String code,
                                                      @RequestBody ProviderUpdate req) {
        // Service audits the change with before/after snapshots.
        return deliveryService.updateProvider(code, req.enabled(), req.priority(), req.config(),
                principal.userId());
    }

    @PostMapping("/stores/{storeId}/orders/{orderId}/delivery/quote")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF','DISPATCHER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public Object quotes(@AuthenticationPrincipal AppUserPrincipal principal,
                         @PathVariable Long storeId, @PathVariable Long orderId) {
        requireOutletAccess(principal, storeId);
        return Map.of("quotes", deliveryService.quotes(storeId, orderId));
    }

    @PostMapping("/stores/{storeId}/orders/{orderId}/delivery/book")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF','DISPATCHER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public ResponseEntity<DeliveryService.BookingDto> book(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long storeId, @PathVariable Long orderId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody BookRequest req) {
        requireOutletAccess(principal, storeId);
        var booking = deliveryService.book(storeId, orderId, req.providerCode(),
                req.deliveryCharge(), idempotencyKey);
        auditService.recordChange(principal.userId(), "STAFF", "DELIVERY_BOOKED",
                "order", String.valueOf(orderId), storeId, null, null, null);
        return ResponseEntity.ok(booking);
    }

    @PostMapping("/stores/{storeId}/orders/{orderId}/delivery/cancel")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF','DISPATCHER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public DeliveryService.BookingDto cancel(@AuthenticationPrincipal AppUserPrincipal principal,
                                             @PathVariable Long storeId, @PathVariable Long orderId) {
        requireOutletAccess(principal, storeId);
        var booking = deliveryService.cancel(storeId, orderId);
        auditService.recordChange(principal.userId(), "STAFF", "DELIVERY_CANCELLED",
                "order", String.valueOf(orderId), storeId, null, null, null);
        return booking;
    }

    /** DEL-28 — record proof of delivery (OTP / signature / photo reference). */
    @PostMapping("/stores/{storeId}/orders/{orderId}/delivery/proof")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF','DISPATCHER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public DeliveryService.BookingDto recordProof(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long storeId, @PathVariable Long orderId,
            @RequestBody ProofRequest req) {
        requireOutletAccess(principal, storeId);
        return deliveryService.recordProof(storeId, orderId, req.method(),
                req.reference(), req.note(), principal.userId());
    }

    /** DEL-29 — resolve a failed delivery: RESCHEDULE / RETURN_TO_OUTLET / REFUND_REVIEW. */
    @PostMapping("/stores/{storeId}/orders/{orderId}/delivery/failure-resolution")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF','DISPATCHER')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public DeliveryService.BookingDto resolveFailure(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long storeId, @PathVariable Long orderId,
            @RequestBody FailureResolutionRequest req) {
        requireOutletAccess(principal, storeId);
        return deliveryService.resolveFailure(storeId, orderId, req.action(),
                req.note(), principal.userId());
    }
}
