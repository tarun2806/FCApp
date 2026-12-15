package com.farmers2customers.order.controller;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.OrderDetailDto;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.service.AdminOrderService;
import com.farmers2customers.store.service.OutletScopeService;

import jakarta.validation.constraints.NotBlank;

/** Outlet fulfilment console: order queue, transitions, item updates, rejection. */
@RestController
@RequestMapping("/api/v1/admin/stores/{storeId}/orders")
@PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF')) "
        + "and @outletGuard.canAccess(authentication, #storeId)")
public class AdminOrderController {

    public record StatusRequest(@NotBlank String toStatus, String note) {}

    public record ItemUpdate(BigDecimal packedQuantity, String fulfilmentStatus,
                             Long substituteVariantId, String substituteLabel,
                             BigDecimal substituteUnitPrice) {}

    public record RejectRequest(@NotBlank String reason) {}

    private final AdminOrderService adminOrderService;
    private final OutletScopeService outletScope;

    public AdminOrderController(AdminOrderService adminOrderService, OutletScopeService outletScope) {
        this.adminOrderService = adminOrderService;
        this.outletScope = outletScope;
    }

    /** Outlet-scoped roles may only touch outlets they are assigned to (ROLE_PERMISSION_MATRIX §3). */
    private void requireOutletAccess(AppUserPrincipal principal, Long storeId) {
        if (!outletScope.hasAccess(principal.userId(), principal.roles(), storeId)) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "No access to this outlet");
        }
    }

    @GetMapping
    public Page<OrderSummaryDto> queue(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @PathVariable Long storeId,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false)
                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                       @RequestParam(required = false)
                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                       @RequestParam(required = false) String q,
                                       @RequestParam(required = false) String paymentStatus,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        requireOutletAccess(principal, storeId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return adminOrderService.queue(storeId, status, from, to, q, paymentStatus, pageable);
    }

    @GetMapping("/{orderId}")
    public OrderDetailDto detail(@AuthenticationPrincipal AppUserPrincipal principal,
                                 @PathVariable Long storeId, @PathVariable Long orderId) {
        requireOutletAccess(principal, storeId);
        return adminOrderService.detail(storeId, orderId);
    }

    @PostMapping("/{orderId}/status")
    public OrderSummaryDto transition(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @PathVariable Long storeId, @PathVariable Long orderId,
                                      @RequestBody StatusRequest req) {
        requireOutletAccess(principal, storeId);
        return adminOrderService.transition(storeId, orderId, req.toStatus(), req.note(),
                principal.userId());
    }

    @PutMapping("/{orderId}/items/{itemId}")
    public OrderDetailDto.Item updateItem(@AuthenticationPrincipal AppUserPrincipal principal,
                                          @PathVariable Long storeId, @PathVariable Long orderId,
                                          @PathVariable Long itemId,
                                          @RequestBody ItemUpdate req) {
        requireOutletAccess(principal, storeId);
        return adminOrderService.updateItem(storeId, orderId, itemId,
                req.packedQuantity(), req.fulfilmentStatus(),
                req.substituteVariantId(), req.substituteLabel(), req.substituteUnitPrice());
    }

    @PostMapping("/{orderId}/reject")
    public OrderSummaryDto reject(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @PathVariable Long storeId, @PathVariable Long orderId,
                                  @RequestBody RejectRequest req) {
        requireOutletAccess(principal, storeId);
        return adminOrderService.reject(storeId, orderId, req.reason(), principal.userId());
    }
}
