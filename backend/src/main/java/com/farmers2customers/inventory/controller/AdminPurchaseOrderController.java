package com.farmers2customers.inventory.controller;

import java.math.BigDecimal;
import java.util.List;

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
import com.farmers2customers.inventory.entity.PurchaseOrder;
import com.farmers2customers.inventory.service.PurchaseOrderService;

/**
 * OPS-49 supplier replenishment: outlet-scoped purchase-order workflow.
 * Draft/submit/receive are open to inventory staff; approval and rejection
 * require a manager role. Receipt posts stock via the audited adjust path.
 */
@RestController
@RequestMapping("/api/v1/admin/stores/{storeId}/purchase-orders")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','ORDER_STAFF','INVENTORY_STAFF') "
        + "and @outletGuard.canAccess(authentication, #storeId)")
public class AdminPurchaseOrderController {

    private final PurchaseOrderService poService;

    public AdminPurchaseOrderController(PurchaseOrderService poService) {
        this.poService = poService;
    }

    public record ItemRequest(Long productId, Long variantId, BigDecimal quantity, BigDecimal unitCost) {}
    public record CreateRequest(String supplierName, String notes, List<ItemRequest> items) {}
    public record DraftRequest(String supplierName, Integer windowDays) {}
    public record RejectRequest(String note) {}
    public record ReceiptRequest(List<PurchaseOrderService.ReceiptLine> lines) {}

    @GetMapping
    public List<PurchaseOrder> list(@PathVariable Long storeId,
                                    @RequestParam(required = false) String status) {
        return poService.list(storeId, status);
    }

    @GetMapping("/{poId}")
    public PurchaseOrder detail(@PathVariable Long storeId, @PathVariable Long poId) {
        return poService.detail(storeId, poId);
    }

    /** DRAFT from the INV-16 reorder suggestions (demand × lead time + safety − available). */
    @PostMapping("/draft-from-suggestions")
    public PurchaseOrder draftFromSuggestions(@PathVariable Long storeId,
                                              @RequestBody(required = false) DraftRequest req,
                                              @AuthenticationPrincipal AppUserPrincipal principal) {
        return poService.draftFromSuggestions(storeId,
                req == null ? null : req.supplierName(),
                req == null || req.windowDays() == null ? 30 : req.windowDays(),
                principal == null ? null : principal.userId());
    }

    @PostMapping
    public PurchaseOrder create(@PathVariable Long storeId, @RequestBody CreateRequest req,
                                @AuthenticationPrincipal AppUserPrincipal principal) {
        List<PurchaseOrderService.ItemInput> items = req.items() == null ? List.of()
                : req.items().stream()
                        .map(i -> new PurchaseOrderService.ItemInput(
                                i.productId(), i.variantId(), i.quantity(), i.unitCost()))
                        .toList();
        return poService.create(storeId, req.supplierName(), req.notes(), items,
                principal == null ? null : principal.userId());
    }

    @PostMapping("/{poId}/submit")
    public PurchaseOrder submit(@PathVariable Long storeId, @PathVariable Long poId,
                                @AuthenticationPrincipal AppUserPrincipal principal) {
        return poService.submit(storeId, poId, principal == null ? null : principal.userId());
    }

    @PostMapping("/{poId}/approve")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER') "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public PurchaseOrder approve(@PathVariable Long storeId, @PathVariable Long poId,
                                 @AuthenticationPrincipal AppUserPrincipal principal) {
        return poService.approve(storeId, poId, principal == null ? null : principal.userId());
    }

    @PostMapping("/{poId}/reject")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER') "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public PurchaseOrder reject(@PathVariable Long storeId, @PathVariable Long poId,
                                @RequestBody(required = false) RejectRequest req,
                                @AuthenticationPrincipal AppUserPrincipal principal) {
        return poService.reject(storeId, poId, req == null ? null : req.note(),
                principal == null ? null : principal.userId());
    }

    @PostMapping("/{poId}/receive")
    public PurchaseOrder receive(@PathVariable Long storeId, @PathVariable Long poId,
                                 @RequestBody ReceiptRequest req,
                                 @AuthenticationPrincipal AppUserPrincipal principal) {
        return poService.receive(storeId, poId,
                req == null ? List.of() : req.lines(),
                principal == null ? null : principal.userId());
    }

    @PostMapping("/{poId}/cancel")
    public PurchaseOrder cancel(@PathVariable Long storeId, @PathVariable Long poId,
                                @AuthenticationPrincipal AppUserPrincipal principal) {
        return poService.cancel(storeId, poId, principal == null ? null : principal.userId());
    }
}
