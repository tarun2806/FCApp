package com.farmers2customers.catalog.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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

import java.time.Instant;

import com.farmers2customers.cart.entity.StockMovement;
import com.farmers2customers.cart.repository.StockMovementRepository;
import com.farmers2customers.catalog.dto.AdminOutletProductDto;
import com.farmers2customers.catalog.dto.InventoryDto;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.service.OutletAdminCatalogService;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.store.service.OutletScopeService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Outlet-scoped catalogue admin: availability, pricing, inventory reads. */
@RestController
@RequestMapping("/api/v1/admin/stores/{storeId}")
@PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF')) "
        + "and @outletGuard.canAccess(authentication, #storeId)")
public class AdminOutletCatalogController {

    private final OutletAdminCatalogService outletAdmin;
    private final OutletScopeService outletScope;
    private final InventoryService inventoryService;
    private final StockMovementRepository movementRepository;
    private final AuditService auditService;

    public AdminOutletCatalogController(OutletAdminCatalogService outletAdmin, OutletScopeService outletScope,
                                        InventoryService inventoryService, StockMovementRepository movementRepository,
                                        AuditService auditService) {
        this.outletAdmin = outletAdmin;
        this.outletScope = outletScope;
        this.inventoryService = inventoryService;
        this.movementRepository = movementRepository;
        this.auditService = auditService;
    }

    @GetMapping("/products")
    public Page<AdminOutletProductDto> products(@AuthenticationPrincipal AppUserPrincipal principal,
                                                @PathVariable Long storeId,
                                                @PageableDefault(size = 20) Pageable pageable) {
        requireAccess(principal, storeId);
        return outletAdmin.outletProducts(storeId, pageable);
    }

    @PutMapping("/products/{productId}/availability")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public Map<String, Object> setAvailability(@AuthenticationPrincipal AppUserPrincipal principal,
                                               @PathVariable Long storeId, @PathVariable Long productId,
                                               @Valid @RequestBody AvailabilityRequest req) {
        requireAccess(principal, storeId);
        var sp = outletAdmin.setAvailability(storeId, productId, req.available());
        auditService.recordChange(principal.userId(), "STAFF", "OUTLET_PRODUCT_AVAILABILITY_UPDATED",
                "product", String.valueOf(productId), storeId, null, null, null);
        return Map.of("productId", productId, "isOffered", sp.isOffered(),
                "availabilityStatus", sp.getAvailabilityStatus());
    }

    @PutMapping("/variants/{variantId}/price")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public Map<String, Object> setPrice(@AuthenticationPrincipal AppUserPrincipal principal,
                                        @PathVariable Long storeId, @PathVariable Long variantId,
                                        @RequestParam(required = false) Long productId,
                                        @Valid @RequestBody PriceRequest req) {
        requireAccess(principal, storeId);
        // variantId=0 is the product-level scope for SHARED/non-variant products
        if (variantId == 0 && productId == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "productId query parameter is required when variantId=0");
        }
        boolean provisional = Boolean.TRUE.equals(req.provisional());
        var p = variantId == 0
                ? outletAdmin.setProductPrice(storeId, productId, req.sellingPrice(), req.mrp(),
                        req.costPrice(), req.competitorPrice(), provisional)
                : outletAdmin.setPrice(storeId, variantId, req.sellingPrice(), req.mrp(),
                        req.costPrice(), req.competitorPrice(), provisional);
        auditService.recordChange(principal.userId(), "STAFF", "OUTLET_PRICE_UPDATED",
                "product", String.valueOf(variantId == 0 ? productId : variantId), storeId, null, null, null);
        return Map.of("variantId", variantId == 0 ? "" : variantId, "productId",
                variantId == 0 ? productId : "", "sellingPrice", p.getPrice(),
                "mrp", p.getCompareAt() == null ? "" : p.getCompareAt(),
                "costPrice", p.getCostPrice() == null ? "" : p.getCostPrice(),
                "competitorPrice", p.getCompetitorPrice() == null ? "" : p.getCompetitorPrice(),
                "effectiveFrom", p.getEffectiveFrom().toString());
    }

    @GetMapping("/inventory")
    public Page<InventoryDto> inventory(@AuthenticationPrincipal AppUserPrincipal principal,
                                        @PathVariable Long storeId,
                                        @RequestParam(required = false, defaultValue = "false") boolean lowStock,
                                        @PageableDefault(size = 20) Pageable pageable) {
        requireAccess(principal, storeId);
        Page<StoreInventory> page = outletAdmin.inventory(storeId, lowStock, pageable);
        return new PageImpl<>(page.getContent().stream().map(AdminOutletCatalogController::toDto).toList(),
                pageable, page.getTotalElements());
    }

    @PostMapping("/inventory/{inventoryId}/adjustments")
    @PreAuthorize("(hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF')) "
            + "and @outletGuard.canAccess(authentication, #storeId)")
    public Map<String, Object> adjust(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @PathVariable Long storeId, @PathVariable Long inventoryId,
                                      @Valid @RequestBody AdjustmentRequest req) {
        requireAccess(principal, storeId);
        StockMovement m = inventoryService.adjust(storeId, inventoryId, req.type(), req.quantityDelta(),
                req.reason(), principal.userId());
        return Map.of("movementId", m.getId(), "movementType", m.getMovementType(),
                "quantity", m.getQuantity(), "quantityOnHandAfter", m.getQuantityOnHandAfter(),
                "quantityReservedAfter", m.getQuantityReservedAfter());
    }

    @GetMapping("/stock-movements")
    public Page<Map<String, Object>> stockMovements(@AuthenticationPrincipal AppUserPrincipal principal,
                                                    @PathVariable Long storeId,
                                                    @RequestParam(required = false) String type,
                                                    @RequestParam(required = false)
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                                    @RequestParam(required = false)
                                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                                    @PageableDefault(size = 20) Pageable pageable) {
        requireAccess(principal, storeId);
        Page<StockMovement> page = movementRepository.search(storeId, from, to, type, pageable);
        return new PageImpl<>(page.getContent().stream().map(AdminOutletCatalogController::movementDto).toList(),
                pageable, page.getTotalElements());
    }

    private static Map<String, Object> movementDto(StockMovement m) {
        Map<String, Object> dto = new java.util.LinkedHashMap<>();
        dto.put("id", m.getId());
        dto.put("storeId", m.getStoreId());
        dto.put("productId", m.getProductId());
        dto.put("variantId", m.getVariantId());
        dto.put("movementType", m.getMovementType());
        dto.put("quantity", m.getQuantity());
        dto.put("quantityOnHandAfter", m.getQuantityOnHandAfter());
        dto.put("quantityReservedAfter", m.getQuantityReservedAfter());
        dto.put("referenceType", m.getReferenceType());
        dto.put("referenceId", m.getReferenceId());
        dto.put("reason", m.getReason());
        dto.put("createdBy", m.getCreatedBy());
        dto.put("createdAt", m.getCreatedAt() == null ? null : m.getCreatedAt().toString());
        return dto;
    }

    private static InventoryDto toDto(StoreInventory i) {
        return new InventoryDto(i.getId(), i.getStoreId(), i.getProductId(), i.getVariantId(),
                i.getQuantityOnHand(), i.getQuantityReserved(), i.available(),
                i.getLowStockThreshold(), i.getUpdatedAt());
    }

    private void requireAccess(AppUserPrincipal principal, Long storeId) {
        if (!outletScope.hasAccess(principal.userId(), principal.roles(), storeId)) {
            throw ApiException.forbidden(ErrorCode.FORBIDDEN, "No access to this outlet");
        }
    }

    public record AvailabilityRequest(@NotNull Boolean available) {}
    public record PriceRequest(@NotNull BigDecimal sellingPrice, BigDecimal mrp,
                               BigDecimal costPrice, BigDecimal competitorPrice, Boolean provisional) {}
    public record AdjustmentRequest(@NotNull String type, @NotNull BigDecimal quantityDelta,
                                    @NotNull String reason) {}
}
