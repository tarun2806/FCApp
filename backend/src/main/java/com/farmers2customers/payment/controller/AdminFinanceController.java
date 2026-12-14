package com.farmers2customers.payment.controller;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.payment.entity.FinanceAlert;
import com.farmers2customers.payment.service.CodSettlementService;
import com.farmers2customers.payment.service.FinanceAlertService;
import com.farmers2customers.payment.service.SettlementReconciliationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Finance operations (PAY-35/36/37): alert work queue, COD settlements and
 * gateway settlement import/reconciliation. Central finance scope —
 * FINANCE_STAFF/SUPER_ADMIN/BUSINESS_OWNER.
 */
@RestController
@RequestMapping("/api/v1/admin/finance")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('FINANCE_STAFF')")
public class AdminFinanceController {

    public record SettleRequest(@NotNull BigDecimal collectedAmount, String note) {}

    public record GenerateSettlementRequest(@NotNull Long storeId,
                                            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodDate) {}

    public record SettlementLineInput(@NotNull String providerPaymentId,
                                      @NotNull BigDecimal grossAmount,
                                      BigDecimal feeAmount,
                                      @NotNull BigDecimal netAmount,
                                      Instant settledAt) {}

    public record SettlementImportRequest(@NotNull String provider,
                                          @NotNull String providerSettlementId,
                                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodStart,
                                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodEnd,
                                          String currency,
                                          String note,
                                          @NotNull @Valid List<SettlementLineInput> lines) {}

    private final FinanceAlertService financeAlertService;
    private final CodSettlementService codSettlementService;
    private final SettlementReconciliationService settlementService;

    public AdminFinanceController(FinanceAlertService financeAlertService,
                                  CodSettlementService codSettlementService,
                                  SettlementReconciliationService settlementService) {
        this.financeAlertService = financeAlertService;
        this.codSettlementService = codSettlementService;
        this.settlementService = settlementService;
    }

    // ---------- finance alerts (PAY-35/38) ----------

    @GetMapping("/alerts")
    public Object alerts(@RequestParam(required = false) String status,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return financeAlertService.list(status, pageable);
    }

    @PostMapping("/alerts/{id}/acknowledge")
    public FinanceAlert acknowledge(@AuthenticationPrincipal AppUserPrincipal principal,
                                    @PathVariable Long id) {
        return financeAlertService.acknowledge(id, principal.userId());
    }

    @PostMapping("/alerts/{id}/resolve")
    public FinanceAlert resolve(@AuthenticationPrincipal AppUserPrincipal principal,
                                @PathVariable Long id) {
        return financeAlertService.resolve(id, principal.userId());
    }

    // ---------- COD settlements (PAY-36) ----------

    @GetMapping("/cod-settlements")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','FINANCE_STAFF') and (hasRole('FINANCE_STAFF') or #storeId == null or @outletGuard.canAccess(authentication, #storeId))")
    public Object codSettlements(@RequestParam(required = false) Long storeId,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return codSettlementService.list(storeId, from, to, pageable);
    }

    @PostMapping("/cod-settlements")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','FINANCE_STAFF') and (hasRole('FINANCE_STAFF') or @outletGuard.canAccess(authentication, #req.storeId()))")
    public Object generateSettlement(@RequestBody GenerateSettlementRequest req) {
        return codSettlementService.generate(req.storeId(), req.periodDate());
    }

    @PostMapping("/cod-settlements/{id}/settle")
    public Object settle(@AuthenticationPrincipal AppUserPrincipal principal,
                         @PathVariable Long id,
                         @RequestBody SettleRequest req) {
        return codSettlementService.settle(id, req.collectedAmount(), req.note(), principal.userId());
    }

    // ---------- gateway settlements (PAY-37) ----------

    @GetMapping("/settlements")
    public Object settlements(@RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return settlementService.list(pageable);
    }

    @PostMapping("/settlements/import")
    public Object importSettlement(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @RequestBody SettlementImportRequest req) {
        List<SettlementReconciliationService.LineInput> lines = req.lines().stream()
                .map(l -> new SettlementReconciliationService.LineInput(l.providerPaymentId(),
                        l.grossAmount(), l.feeAmount(), l.netAmount(), l.settledAt()))
                .toList();
        return settlementService.importBatch(req.provider(), req.providerSettlementId(),
                req.periodStart(), req.periodEnd(), req.currency(), req.note(), lines,
                principal.userId());
    }

    @GetMapping("/settlements/{id}")
    public Object settlementDetail(@PathVariable Long id) {
        return settlementService.reconcile(id);
    }
}
