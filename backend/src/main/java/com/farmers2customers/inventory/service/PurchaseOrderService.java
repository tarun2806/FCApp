package com.farmers2customers.inventory.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.inventory.entity.PurchaseOrder;
import com.farmers2customers.inventory.repository.PurchaseOrderRepository;

/**
 * OPS-49 supplier replenishment workflow. Drafts can be generated from the
 * INV-16 reorder suggestions; a manager approves (role enforced at the
 * controller), and receipt posts stock through {@link InventoryService#adjust}
 * so every unit lands in the audited stock-movement ledger.
 */
@Service
public class PurchaseOrderService {

    private final PurchaseOrderRepository poRepository;
    private final StoreInventoryRepository inventoryRepository;
    private final InventoryAutomationService automationService;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    public PurchaseOrderService(PurchaseOrderRepository poRepository,
                                StoreInventoryRepository inventoryRepository,
                                InventoryAutomationService automationService,
                                InventoryService inventoryService,
                                AuditService auditService) {
        this.poRepository = poRepository;
        this.inventoryRepository = inventoryRepository;
        this.automationService = automationService;
        this.inventoryService = inventoryService;
        this.auditService = auditService;
    }

    public record ItemInput(Long productId, Long variantId, BigDecimal quantity, BigDecimal unitCost) {}
    public record ReceiptLine(Long itemId, BigDecimal quantity) {}

    // ---------- reads ----------

    @Transactional(readOnly = true)
    public List<PurchaseOrder> list(Long storeId, String status) {
        if (status != null && !status.isBlank()) {
            return poRepository.findByStoreIdAndStatusOrderByCreatedAtDesc(storeId, status.trim().toUpperCase());
        }
        return poRepository.findByStoreIdOrderByCreatedAtDesc(storeId);
    }

    @Transactional(readOnly = true)
    public PurchaseOrder detail(Long storeId, Long poId) {
        return owned(storeId, poId);
    }

    // ---------- drafting ----------

    /** Creates a DRAFT PO from the INV-16 reorder suggestions for the store. */
    @Transactional
    public PurchaseOrder draftFromSuggestions(Long storeId, String supplierName, int windowDays, Long userId) {
        List<Map<String, Object>> suggestions = automationService.reorderSuggestions(storeId, windowDays);
        if (suggestions.isEmpty()) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "No reorder suggestions available for this store");
        }
        PurchaseOrder po = PurchaseOrder.of(storeId, supplierName == null || supplierName.isBlank()
                ? "Unassigned supplier" : supplierName.trim(), "Auto-draft from reorder suggestions", userId);
        for (Map<String, Object> s : suggestions) {
            Object variant = s.get("variantId");
            po.addItem((Long) s.get("productId"),
                    variant instanceof String v && !v.isBlank() ? Long.valueOf(v) : null,
                    (BigDecimal) s.get("suggestedQty"), null);
        }
        PurchaseOrder saved = poRepository.save(po);
        audit(storeId, userId, "PURCHASE_ORDER_DRAFTED", saved.getId(),
                "{\"items\":" + suggestions.size() + ",\"source\":\"reorder-suggestions\"}");
        return saved;
    }

    @Transactional
    public PurchaseOrder create(Long storeId, String supplierName, String notes,
                                List<ItemInput> items, Long userId) {
        if (supplierName == null || supplierName.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "supplierName is required");
        }
        if (items == null || items.isEmpty()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "At least one item is required");
        }
        PurchaseOrder po = PurchaseOrder.of(storeId, supplierName.trim(), notes, userId);
        for (ItemInput in : items) {
            if (in.productId() == null || in.quantity() == null || in.quantity().signum() <= 0) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "Each item needs productId and a positive quantity");
            }
            po.addItem(in.productId(), in.variantId(), in.quantity(), in.unitCost());
        }
        PurchaseOrder saved = poRepository.save(po);
        audit(storeId, userId, "PURCHASE_ORDER_CREATED", saved.getId(),
                "{\"items\":" + items.size() + "}");
        return saved;
    }

    // ---------- lifecycle ----------

    @Transactional
    public PurchaseOrder submit(Long storeId, Long poId, Long userId) {
        PurchaseOrder po = owned(storeId, poId);
        po.submit();
        PurchaseOrder saved = poRepository.save(po);
        audit(storeId, userId, "PURCHASE_ORDER_SUBMITTED", poId, null);
        return saved;
    }

    /** Manager approval — role restriction enforced by the controller. */
    @Transactional
    public PurchaseOrder approve(Long storeId, Long poId, Long userId) {
        PurchaseOrder po = owned(storeId, poId);
        po.approve(userId);
        PurchaseOrder saved = poRepository.save(po);
        audit(storeId, userId, "PURCHASE_ORDER_APPROVED", poId, null);
        return saved;
    }

    @Transactional
    public PurchaseOrder reject(Long storeId, Long poId, String note, Long userId) {
        PurchaseOrder po = owned(storeId, poId);
        po.reject(userId, note);
        PurchaseOrder saved = poRepository.save(po);
        audit(storeId, userId, "PURCHASE_ORDER_REJECTED", poId,
                note == null ? null : "{\"note\":\"" + note.replace("\"", "'") + "\"}");
        return saved;
    }

    @Transactional
    public PurchaseOrder cancel(Long storeId, Long poId, Long userId) {
        PurchaseOrder po = owned(storeId, poId);
        po.cancel();
        PurchaseOrder saved = poRepository.save(po);
        audit(storeId, userId, "PURCHASE_ORDER_CANCELLED", poId, null);
        return saved;
    }

    /**
     * Records received quantities against an APPROVED (or partially received)
     * PO. Every received unit posts a RECEIPT stock movement via the audited
     * adjust path; over-receipt beyond ordered qty is rejected.
     */
    @Transactional
    public PurchaseOrder receive(Long storeId, Long poId, List<ReceiptLine> lines, Long userId) {
        PurchaseOrder po = owned(storeId, poId);
        if (!PurchaseOrder.APPROVED.equals(po.getStatus())
                && !PurchaseOrder.PARTIALLY_RECEIVED.equals(po.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Only APPROVED purchase orders can receive stock (current: " + po.getStatus() + ")");
        }
        if (lines == null || lines.isEmpty()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "At least one receipt line is required");
        }
        for (ReceiptLine rl : lines) {
            var item = po.getItems().stream()
                    .filter(i -> i.getId().equals(rl.itemId()))
                    .findFirst()
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "PO item not found"));
            if (rl.quantity() == null || rl.quantity().signum() <= 0) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Receipt quantity must be positive");
            }
            if (!item.receive(rl.quantity())) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "Receipt exceeds remaining quantity for item " + rl.itemId());
            }
            StoreInventory inv = inventoryRepository
                    .findByStoreIdAndProductIdAndVariantId(storeId, item.getProductId(), item.getVariantId())
                    .orElseThrow(() -> ApiException.conflict(ErrorCode.CONFLICT,
                            "No inventory row for product " + item.getProductId() + " — cannot post receipt"));
            inventoryService.adjust(storeId, inv.getId(), "RECEIPT", rl.quantity(),
                    "PO #" + po.getId() + " receipt", userId);
        }
        po.refreshReceiptStatus();
        PurchaseOrder saved = poRepository.save(po);
        audit(storeId, userId, "PURCHASE_ORDER_RECEIPT", poId,
                "{\"status\":\"" + saved.getStatus() + "\"}");
        return saved;
    }

    // ---------- helpers ----------

    private PurchaseOrder owned(Long storeId, Long poId) {
        return poRepository.findById(poId)
                .filter(p -> p.getStoreId().equals(storeId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Purchase order not found"));
    }

    private void audit(Long storeId, Long userId, String action, Long poId, String detailJson) {
        auditService.record(new AuditService.AuditEntry(userId, "USER", action,
                "purchase_order", String.valueOf(poId), storeId, null, null, detailJson));
    }
}
