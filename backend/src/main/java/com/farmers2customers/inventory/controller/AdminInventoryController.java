package com.farmers2customers.inventory.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.inventory.entity.InventoryAlert;
import com.farmers2customers.inventory.entity.InventoryBatch;
import com.farmers2customers.inventory.entity.InventoryCount;
import com.farmers2customers.inventory.entity.InventoryCountLine;
import com.farmers2customers.inventory.repository.InventoryAlertRepository;
import com.farmers2customers.inventory.repository.InventoryBatchRepository;
import com.farmers2customers.inventory.repository.InventoryCountLineRepository;
import com.farmers2customers.inventory.repository.InventoryCountRepository;
import com.farmers2customers.inventory.service.InventoryAutomationService;
import com.farmers2customers.inventory.service.InventoryService;

/**
 * Outlet-scoped inventory automation API (INV-13..20): alerts, batches,
 * reorder suggestions, physical counts. All stock corrections flow through
 * {@link InventoryService#adjust} — this controller never writes quantities.
 */
@RestController
@RequestMapping("/api/v1/admin/stores/{storeId}/inventory")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF','INVENTORY_STAFF') "
        + "and @outletGuard.canAccess(authentication, #storeId)")
public class AdminInventoryController {

    private final InventoryAutomationService automation;
    private final InventoryService inventoryService;
    private final InventoryAlertRepository alertRepository;
    private final InventoryBatchRepository batchRepository;
    private final InventoryCountRepository countRepository;
    private final InventoryCountLineRepository countLineRepository;

    public AdminInventoryController(InventoryAutomationService automation,
                                    InventoryService inventoryService,
                                    InventoryAlertRepository alertRepository,
                                    InventoryBatchRepository batchRepository,
                                    InventoryCountRepository countRepository,
                                    InventoryCountLineRepository countLineRepository) {
        this.automation = automation;
        this.inventoryService = inventoryService;
        this.alertRepository = alertRepository;
        this.batchRepository = batchRepository;
        this.countRepository = countRepository;
        this.countLineRepository = countLineRepository;
    }

    // ---------- INV-13/17/18/20: alerts ----------

    @GetMapping("/alerts")
    public List<InventoryAlert> alerts(@PathVariable Long storeId,
                                       @RequestParam(required = false) String status) {
        if (status != null && !status.isBlank()) {
            return alertRepository.findByStoreIdAndStatusOrderByCreatedAtDesc(
                    storeId, status.trim().toUpperCase());
        }
        return alertRepository.findByStoreIdAndStatusInOrderByCreatedAtDesc(
                storeId, List.of(InventoryAlert.OPEN, InventoryAlert.ACKED));
    }

    @PostMapping("/alerts/{alertId}/ack")
    public InventoryAlert ackAlert(@PathVariable Long storeId, @PathVariable Long alertId) {
        InventoryAlert a = ownedAlert(storeId, alertId);
        a.ack();
        return alertRepository.save(a);
    }

    @PostMapping("/alerts/{alertId}/resolve")
    public InventoryAlert resolveAlert(@PathVariable Long storeId, @PathVariable Long alertId,
                                       @AuthenticationPrincipal AppUserPrincipal principal) {
        InventoryAlert a = ownedAlert(storeId, alertId);
        a.resolve(principal == null ? null : principal.userId());
        return alertRepository.save(a);
    }

    private InventoryAlert ownedAlert(Long storeId, Long alertId) {
        return alertRepository.findById(alertId)
                .filter(a -> a.getStoreId().equals(storeId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Alert not found"));
    }

    // ---------- INV-16: reorder suggestions ----------

    @GetMapping("/reorder-suggestions")
    public List<Map<String, Object>> reorderSuggestions(@PathVariable Long storeId,
                                                        @RequestParam(defaultValue = "30") int days) {
        return automation.reorderSuggestions(storeId, Math.min(Math.max(days, 7), 90));
    }

    // ---------- INV-17/18: batches ----------

    public record BatchRequest(Long productId, Long variantId, String batchCode,
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiryDate,
                               BigDecimal quantity) {}

    @GetMapping("/batches")
    public List<InventoryBatch> batches(@PathVariable Long storeId,
                                        @RequestParam Long productId,
                                        @RequestParam(required = false) Long variantId) {
        return batchRepository.findByStoreIdAndProductIdAndVariantIdOrderByExpiryDateAsc(
                storeId, productId, variantId);
    }

    /** Records a received batch. Stock itself is added via the normal adjust RECEIPT flow. */
    @PostMapping("/batches")
    public InventoryBatch receiveBatch(@PathVariable Long storeId, @RequestBody BatchRequest req,
                                       @AuthenticationPrincipal AppUserPrincipal principal) {
        if (req.productId() == null || req.batchCode() == null || req.batchCode().isBlank()
                || req.quantity() == null || req.quantity().signum() <= 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "productId, batchCode and positive quantity are required");
        }
        return batchRepository.save(InventoryBatch.of(storeId, req.productId(), req.variantId(),
                req.batchCode().trim(), req.expiryDate(), req.quantity(),
                principal == null ? null : principal.userId()));
    }

    @PostMapping("/batches/{batchId}/quarantine")
    public InventoryBatch quarantine(@PathVariable Long storeId, @PathVariable Long batchId) {
        InventoryBatch b = ownedBatch(storeId, batchId);
        b.quarantine();
        return batchRepository.save(b);
    }

    @PostMapping("/batches/{batchId}/release")
    public InventoryBatch releaseBatch(@PathVariable Long storeId, @PathVariable Long batchId) {
        InventoryBatch b = ownedBatch(storeId, batchId);
        b.release();
        return batchRepository.save(b);
    }

    private InventoryBatch ownedBatch(Long storeId, Long batchId) {
        return batchRepository.findById(batchId)
                .filter(b -> b.getStoreId().equals(storeId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Batch not found"));
    }

    // ---------- INV-19: physical counts ----------

    public record CountRequest(String notes) {}
    public record PhysicalLine(Long lineId, BigDecimal physicalQty) {}
    public record RecordRequest(List<PhysicalLine> lines) {}

    @GetMapping("/counts")
    public List<InventoryCount> counts(@PathVariable Long storeId) {
        return countRepository.findByStoreIdOrderByCreatedAtDesc(storeId);
    }

    @PostMapping("/counts")
    public InventoryCount createCount(@PathVariable Long storeId, @RequestBody(required = false) CountRequest req,
                                      @AuthenticationPrincipal AppUserPrincipal principal) {
        return countRepository.save(InventoryCount.of(storeId,
                req == null ? null : req.notes(), principal == null ? null : principal.userId()));
    }

    @GetMapping("/counts/{countId}")
    public Map<String, Object> countDetail(@PathVariable Long storeId, @PathVariable Long countId) {
        InventoryCount c = ownedCount(storeId, countId);
        return Map.of("count", c, "lines", countLineRepository.findByCountId(c.getId()));
    }

    /** Records physical quantities for count lines; computes variances. */
    @PostMapping("/counts/{countId}/record")
    public List<InventoryCountLine> recordPhysical(@PathVariable Long storeId, @PathVariable Long countId,
                                                   @RequestBody RecordRequest req) {
        InventoryCount c = ownedCount(storeId, countId);
        if (!InventoryCount.OPEN.equals(c.getStatus()) && !InventoryCount.REVIEWED.equals(c.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Count is " + c.getStatus());
        }
        List<InventoryCountLine> saved = new java.util.ArrayList<>();
        for (PhysicalLine pl : req.lines() == null ? List.<PhysicalLine>of() : req.lines()) {
            InventoryCountLine line = countLineRepository.findById(pl.lineId())
                    .filter(l -> l.getCountId().equals(c.getId()))
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Count line not found"));
            line.recordPhysical(pl.physicalQty());
            saved.add(countLineRepository.save(line));
        }
        c.markReviewed();
        countRepository.save(c);
        return saved;
    }

    /**
     * Applies recorded variances through the audited adjustment path
     * (RECEIPT for positive, WASTAGE for negative — reason references the
     * count). Every line becomes an authorized, ledgered stock movement.
     */
    @PostMapping("/counts/{countId}/apply")
    public InventoryCount applyCount(@PathVariable Long storeId, @PathVariable Long countId,
                                     @AuthenticationPrincipal AppUserPrincipal principal) {
        InventoryCount c = ownedCount(storeId, countId);
        if (!InventoryCount.REVIEWED.equals(c.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Count must be REVIEWED before applying (current: " + c.getStatus() + ")");
        }
        Long userId = principal == null ? null : principal.userId();
        for (InventoryCountLine line : countLineRepository.findByCountIdAndAppliedFalse(c.getId())) {
            if (line.getVariance() == null || line.getVariance().signum() == 0) {
                line.markApplied();
                countLineRepository.save(line);
                continue;
            }
            String type = line.getVariance().signum() > 0 ? "RECEIPT" : "WASTAGE";
            inventoryService.adjust(storeId, line.getInventoryId(), type,
                    line.getVariance().abs(), "Physical count #" + c.getId(), userId);
            line.markApplied();
            countLineRepository.save(line);
        }
        c.markApplied(userId);
        return countRepository.save(c);
    }

    @PostMapping("/counts/{countId}/cancel")
    public InventoryCount cancelCount(@PathVariable Long storeId, @PathVariable Long countId) {
        InventoryCount c = ownedCount(storeId, countId);
        c.cancel();
        return countRepository.save(c);
    }

    private InventoryCount ownedCount(Long storeId, Long countId) {
        return countRepository.findByIdAndStoreId(countId, storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Count not found"));
    }
}
