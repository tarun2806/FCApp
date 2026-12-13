package com.farmers2customers.analytics.controller;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.analytics.service.AnalyticsService;
import com.farmers2customers.common.security.AppUserPrincipal;

/** Staff analytics: sales, order-funnel and inventory reports (outlet-scoped). */
@RestController
@RequestMapping("/api/v1/admin/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    // storeId is optional: outlet-scoped roles may omit it (service scopes the
    // aggregate to their outlets) but may never pass an unmapped storeId.
    @PreAuthorize("#storeId == null or @outletGuard.canAccess(authentication, #storeId)")
    @GetMapping("/sales")
    public Map<String, Object> sales(@AuthenticationPrincipal AppUserPrincipal principal,
                                     @RequestParam(required = false) Long storeId,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate f = from != null ? from : LocalDate.now().minusDays(30);
        LocalDate t = to != null ? to : LocalDate.now();
        return analyticsService.sales(principal.userId(), principal.roles(), storeId, f, t);
    }

    @PreAuthorize("#storeId == null or @outletGuard.canAccess(authentication, #storeId)")
    @GetMapping("/daily-revenue")
    public Map<String, Object> dailyRevenue(@AuthenticationPrincipal AppUserPrincipal principal,
                                            @RequestParam(required = false) Long storeId,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                            @RequestParam(required = false)
                                            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                            @RequestParam(required = false, defaultValue = "DAILY") String granularity) {
        LocalDate f = from != null ? from : LocalDate.now().minusDays(30);
        LocalDate t = to != null ? to : LocalDate.now();
        return analyticsService.revenueSeries(principal.userId(), principal.roles(), storeId, f, t, granularity);
    }

    @PreAuthorize("#storeId == null or @outletGuard.canAccess(authentication, #storeId)")
    @GetMapping("/orders")
    public Map<String, Object> orders(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @RequestParam(required = false) Long storeId,
                                      @RequestParam(required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam(required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate f = from != null ? from : LocalDate.now().minusDays(30);
        LocalDate t = to != null ? to : LocalDate.now();
        return analyticsService.orders(principal.userId(), principal.roles(), storeId, f, t);
    }

    @PreAuthorize("#storeId == null or @outletGuard.canAccess(authentication, #storeId)")
    @GetMapping("/inventory")
    public Map<String, Object> inventory(@AuthenticationPrincipal AppUserPrincipal principal,
                                         @RequestParam(required = false) Long storeId) {
        return analyticsService.inventory(principal.userId(), principal.roles(), storeId);
    }
}
