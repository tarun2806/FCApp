package com.farmers2customers.notification.controller;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.analytics.service.AnalyticsService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.store.service.OutletScopeService;
import com.farmers2customers.support.repository.SupportTicketRepository;

/** Live operational alert counts for the admin header bell (outlet-scoped). */
@RestController
@RequestMapping("/api/v1/admin/notifications")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF','SUPPORT_STAFF','FINANCE_STAFF') "
        + "and (#storeId == null or @outletGuard.canAccess(authentication, #storeId))")
public class AdminNotificationController {

    private static final List<String> PENDING_ORDER_STATUSES = List.of("PLACED", "CONFIRMED", "PICKING", "PACKED");

    private final AnalyticsService analyticsService;
    private final OrderRepository orderRepository;
    private final SupportTicketRepository ticketRepository;
    private final OutletScopeService outletScope;

    public AdminNotificationController(AnalyticsService analyticsService, OrderRepository orderRepository,
                                       SupportTicketRepository ticketRepository, OutletScopeService outletScope) {
        this.analyticsService = analyticsService;
        this.orderRepository = orderRepository;
        this.ticketRepository = ticketRepository;
        this.outletScope = outletScope;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @RequestParam(required = false) Long storeId) {
        Collection<Long> storeIds = null;
        if (storeId != null) {
            storeIds = List.of(storeId);
        } else if (!OutletScopeService.isAllOutlet(principal.roles())) {
            List<Long> ids = outletScope.storeIdsForUser(principal.userId(), principal.roles());
            storeIds = ids.isEmpty() ? List.of(-1L) : ids;
        }

        Map<String, Object> inv = analyticsService.inventory(principal.userId(), principal.roles(), storeId);
        @SuppressWarnings("unchecked")
        Map<String, Object> totals = (Map<String, Object>) inv.get("totals");
        long lowStock = totals == null ? 0L : ((Number) totals.getOrDefault("lowStockSkus", 0L)).longValue();
        long outOfStock = totals == null ? 0L : ((Number) totals.getOrDefault("outOfStockSkus", 0L)).longValue();
        long pendingOrders = orderRepository.countByStoreIdsAndStatusIn(storeIds, PENDING_ORDER_STATUSES);
        long openTickets = ticketRepository.countOpenByScope(storeIds);

        return Map.of(
                "lowStockCount", lowStock,
                "outOfStockCount", outOfStock,
                "pendingOrdersCount", pendingOrders,
                "openTicketsCount", openTickets,
                "totalAlerts", lowStock + outOfStock + pendingOrders + openTickets);
    }
}
