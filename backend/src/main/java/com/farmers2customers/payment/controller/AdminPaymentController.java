package com.farmers2customers.payment.controller;

import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.payment.service.AdminPaymentService;
import com.farmers2customers.payment.service.RefundService;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Finance-scope payment administration: list, ledger, refunds, COD reconciliation. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('FINANCE_STAFF')")
public class AdminPaymentController {

    public record RefundRequest(@NotNull java.math.BigDecimal amount,
                                @NotBlank String reason,
                                @NotBlank String channel) {}

    private final AdminPaymentService adminPaymentService;
    private final RefundService refundService;

    public AdminPaymentController(AdminPaymentService adminPaymentService, RefundService refundService) {
        this.adminPaymentService = adminPaymentService;
        this.refundService = refundService;
    }

    @GetMapping("/payments")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','FINANCE_STAFF') and (hasRole('FINANCE_STAFF') or #storeId == null or @outletGuard.canAccess(authentication, #storeId))")
    public Object payments(@RequestParam(required = false) Long storeId,
                           @RequestParam(required = false) String status,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                           @RequestParam(defaultValue = "0") int page,
                           @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return adminPaymentService.list(storeId, status, from, to, pageable);
    }

    @GetMapping("/payments/{id}/transactions")
    public Object transactions(@PathVariable Long id) {
        return adminPaymentService.transactions(id);
    }

    @PostMapping("/orders/{orderId}/refunds")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER')")
    public ResponseEntity<RefundService.RefundDto> refund(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long orderId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody RefundRequest req) {
        try {
            return ResponseEntity.status(201).body(refundService.initiate(orderId, req.amount(),
                    req.reason(), req.channel(), idempotencyKey, principal.userId()));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // Concurrent duplicate Idempotency-Key — return the winner's refund.
            if (idempotencyKey == null || idempotencyKey.isBlank()) throw e;
            try {
                return ResponseEntity.ok(refundService.replay(idempotencyKey));
            } catch (RuntimeException replayFailure) {
                throw e;
            }
        }
    }

    @GetMapping("/refunds")
    public Object refunds(@RequestParam(required = false) String status,
                          @RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return adminPaymentService.refunds(status, pageable);
    }

    @GetMapping("/reconciliation/cod")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','FINANCE_STAFF') and (hasRole('FINANCE_STAFF') or #storeId == null or @outletGuard.canAccess(authentication, #storeId))")
    public Object codReconciliation(@RequestParam(required = false) Long storeId,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return adminPaymentService.codReconciliation(storeId, from, to);
    }
}
