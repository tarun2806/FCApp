package com.farmers2customers.notification.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.notification.entity.OpsAlert;
import com.farmers2customers.notification.entity.OpsHeartbeat;
import com.farmers2customers.notification.service.OpsAlertService;
import com.farmers2customers.notification.service.OpsMonitoringService;

/**
 * Ops alert work queue (CRM-40/44): OTP provider degradation, push delivery
 * degradation, and later platform-health kinds. Platform scope —
 * SUPER_ADMIN / BUSINESS_OWNER.
 */
@RestController
@RequestMapping("/api/v1/admin/ops")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
public class AdminOpsController {

    private final OpsAlertService opsAlertService;
    private final OpsMonitoringService opsMonitoringService;

    public AdminOpsController(OpsAlertService opsAlertService,
                              OpsMonitoringService opsMonitoringService) {
        this.opsAlertService = opsAlertService;
        this.opsMonitoringService = opsMonitoringService;
    }

    @GetMapping("/alerts")
    public org.springframework.data.domain.Page<OpsAlert> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return opsAlertService.list(status, pageable);
    }

    @PostMapping("/alerts/{id}/acknowledge")
    public OpsAlert acknowledge(@PathVariable Long id,
                                @AuthenticationPrincipal AppUserPrincipal principal) {
        return opsAlertService.acknowledge(id, principal.userId());
    }

    @PostMapping("/alerts/{id}/resolve")
    public OpsAlert resolve(@PathVariable Long id,
                            @AuthenticationPrincipal AppUserPrincipal principal) {
        return opsAlertService.resolve(id, principal.userId());
    }

    /**
     * OPS-50: external jobs (DB backup, cert renewal, ...) report success
     * here; the monitoring sweep alerts when an expected heartbeat is stale.
     */
    public record HeartbeatRequest(String detail) {}

    @PostMapping("/heartbeats/{name}")
    public OpsHeartbeat heartbeat(@PathVariable String name,
                                  @RequestBody(required = false) HeartbeatRequest req) {
        if (name == null || name.isBlank() || name.length() > 60) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Invalid heartbeat name");
        }
        return opsMonitoringService.report(name.trim(),
                req == null ? null : req.detail());
    }
}
