package com.farmers2customers.order.controller;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.service.AdminOrderService;
import com.farmers2customers.store.service.OutletScopeService;

/** Consolidated cross-outlet order queue (scoped to caller's permitted outlets). */
@RestController
@RequestMapping("/api/v1/admin/orders")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF') "
        + "and (#storeId == null or @outletGuard.canAccess(authentication, #storeId))")
public class AdminAllOrdersController {

    private final AdminOrderService adminOrderService;
    private final OutletScopeService outletScope;

    public AdminAllOrdersController(AdminOrderService adminOrderService, OutletScopeService outletScope) {
        this.adminOrderService = adminOrderService;
        this.outletScope = outletScope;
    }

    @GetMapping
    public Page<OrderSummaryDto> listAll(@AuthenticationPrincipal AppUserPrincipal principal,
                                         @RequestParam(required = false) Long storeId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false)
                                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                         @RequestParam(required = false)
                                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                         @RequestParam(required = false) String q,
                                         @RequestParam(required = false) String paymentStatus,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        Collection<Long> storeIds = null;
        if (storeId != null) {
            storeIds = List.of(storeId);
        } else if (!OutletScopeService.isAllOutlet(principal.roles())) {
            List<Long> ids = outletScope.storeIdsForUser(principal.userId(), principal.roles());
            storeIds = ids.isEmpty() ? List.of(-1L) : ids;
        }
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return adminOrderService.queueAll(storeIds, status, from, to, q, paymentStatus, pageable);
    }
}
