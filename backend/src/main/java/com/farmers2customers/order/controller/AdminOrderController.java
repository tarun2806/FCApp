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

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.OrderDetailDto;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.service.AdminOrderService;

import jakarta.validation.constraints.NotBlank;

/** Outlet fulfilment console: order queue, transitions, item updates, rejection. */
@RestController
@RequestMapping("/api/v1/admin/stores/{storeId}/orders")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER') "
        + "or hasRole('ORDER_STAFF')")
public class AdminOrderController {

    public record StatusRequest(@NotBlank String toStatus, String note) {}

    public record ItemUpdate(BigDecimal packedQuantity, String fulfilmentStatus) {}

    public record RejectRequest(@NotBlank String reason) {}

    private final AdminOrderService adminOrderService;

    public AdminOrderController(AdminOrderService adminOrderService) {
        this.adminOrderService = adminOrderService;
    }

    @GetMapping
    public Page<OrderSummaryDto> queue(@PathVariable Long storeId,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false)
                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                       @RequestParam(required = false)
                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return adminOrderService.queue(storeId, status, from, to, pageable);
    }

    @GetMapping("/{orderId}")
    public OrderDetailDto detail(@PathVariable Long storeId, @PathVariable Long orderId) {
        return adminOrderService.detail(storeId, orderId);
    }

    @PostMapping("/{orderId}/status")
    public OrderSummaryDto transition(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @PathVariable Long storeId, @PathVariable Long orderId,
                                      @RequestBody StatusRequest req) {
        return adminOrderService.transition(storeId, orderId, req.toStatus(), req.note(),
                principal.userId());
    }

    @PutMapping("/{orderId}/items/{itemId}")
    public OrderDetailDto.Item updateItem(@PathVariable Long storeId, @PathVariable Long orderId,
                                          @PathVariable Long itemId,
                                          @RequestBody ItemUpdate req) {
        return adminOrderService.updateItem(storeId, orderId, itemId,
                req.packedQuantity(), req.fulfilmentStatus());
    }

    @PostMapping("/{orderId}/reject")
    public OrderSummaryDto reject(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @PathVariable Long storeId, @PathVariable Long orderId,
                                  @RequestBody RejectRequest req) {
        return adminOrderService.reject(storeId, orderId, req.reason(), principal.userId());
    }
}
