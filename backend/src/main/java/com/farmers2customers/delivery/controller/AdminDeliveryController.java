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

    private final DeliveryService deliveryService;
    private final AuditService auditService;
    private final OutletScopeService outletScope;

    public AdminDeliveryController(DeliveryService deliveryService, AuditService auditService,
                                   OutletScopeService outletScope) {
        this.deliveryService = deliveryService;
        this.auditService = auditService;
        this.outletScope = outletScope;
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
        DeliveryService.ProviderDto updated = deliveryService.updateProvider(
                code, req.enabled(), req.priority(), req.config());
        auditService.record(new AuditService.AuditEntry(principal.userId(), "USER",
                "DELIVERY_PROVIDER_UPDATED", "delivery_provider", code, null, null, null, null));
        return updated;
    }

    @PostMapping("/stores/{storeId}/orders/{orderId}/delivery/quote")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER') "
            + "or hasRole('ORDER_STAFF')")
    public Object quotes(@AuthenticationPrincipal AppUserPrincipal principal,
                         @PathVariable Long storeId, @PathVariable Long orderId) {
        requireOutletAccess(principal, storeId);
        return Map.of("quotes", deliveryService.quotes(storeId, orderId));
    }

    @PostMapping("/stores/{storeId}/orders/{orderId}/delivery/book")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER') "
            + "or hasRole('ORDER_STAFF')")
    public ResponseEntity<DeliveryService.BookingDto> book(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long storeId, @PathVariable Long orderId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody BookRequest req) {
        requireOutletAccess(principal, storeId);
        return ResponseEntity.ok(deliveryService.book(storeId, orderId, req.providerCode(),
                req.deliveryCharge(), idempotencyKey));
    }

    @PostMapping("/stores/{storeId}/orders/{orderId}/delivery/cancel")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER') "
            + "or hasRole('ORDER_STAFF')")
    public DeliveryService.BookingDto cancel(@AuthenticationPrincipal AppUserPrincipal principal,
                                             @PathVariable Long storeId, @PathVariable Long orderId) {
        requireOutletAccess(principal, storeId);
        return deliveryService.cancel(storeId, orderId);
    }
}
