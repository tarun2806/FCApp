package com.farmers2customers.catalog.controller;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.service.OutletAdminCatalogService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.order.dto.OrderSummaryDto;
import com.farmers2customers.order.service.AdminOrderService;
import com.farmers2customers.store.service.OutletScopeService;

/** Authenticated CSV exports for products, outlet inventory, and orders. */
@RestController
@RequestMapping("/api/v1/admin/exports")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','OUTLET_MANAGER','INVENTORY_STAFF','ORDER_STAFF','FINANCE_STAFF')")
public class AdminExportController {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final OutletAdminCatalogService outletAdmin;
    private final AdminOrderService adminOrderService;
    private final OutletScopeService outletScope;

    public AdminExportController(ProductRepository productRepository, ProductVariantRepository variantRepository,
                                 OutletAdminCatalogService outletAdmin, AdminOrderService adminOrderService,
                                 OutletScopeService outletScope) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.outletAdmin = outletAdmin;
        this.adminOrderService = adminOrderService;
        this.outletScope = outletScope;
    }

    @GetMapping("/products.csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> exportProducts() {
        StringBuilder sb = new StringBuilder("product_id,product_name,slug,base_unit,active,variant_id,variant_name,sku,unit,unit_quantity\n");
        List<Product> products = productRepository.findAll();
        for (Product p : products) {
            List<ProductVariant> variants = variantRepository.findByProductIdOrderBySortOrderAscIdAsc(p.getId());
            if (variants.isEmpty()) {
                sb.append(p.getId()).append(',')
                        .append(csv(p.getName())).append(',')
                        .append(csv(p.getSlug())).append(',')
                        .append(csv(p.getBaseUnit())).append(',')
                        .append(p.isActive()).append(",,,,,\n");
            } else {
                for (ProductVariant v : variants) {
                    sb.append(p.getId()).append(',')
                            .append(csv(p.getName())).append(',')
                            .append(csv(p.getSlug())).append(',')
                            .append(csv(p.getBaseUnit())).append(',')
                            .append(p.isActive()).append(',')
                            .append(v.getId()).append(',')
                            .append(csv(v.getName())).append(',')
                            .append(csv(v.getSku())).append(',')
                            .append(csv(v.getUnit())).append(',')
                            .append(v.getUnitQuantity() == null ? "" : v.getUnitQuantity()).append('\n');
                }
            }
        }
        return csvResponse("products.csv", sb.toString());
    }

    @GetMapping("/inventory.csv")
    @PreAuthorize("@outletGuard.canAccess(authentication, #storeId)")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> exportInventory(@RequestParam Long storeId) {
        StringBuilder sb = new StringBuilder("inventory_id,product_id,variant_id,on_hand,reserved,available,low_stock_threshold\n");
        List<StoreInventory> rows = outletAdmin.inventory(storeId, false, PageRequest.of(0, 1000)).getContent();
        for (StoreInventory r : rows) {
            sb.append(r.getId()).append(',')
                    .append(r.getProductId()).append(',')
                    .append(r.getVariantId() == null ? "" : r.getVariantId()).append(',')
                    .append(r.getQuantityOnHand()).append(',')
                    .append(r.getQuantityReserved()).append(',')
                    .append(r.available()).append(',')
                    .append(r.getLowStockThreshold() == null ? "" : r.getLowStockThreshold()).append('\n');
        }
        return csvResponse("inventory-store-" + storeId + ".csv", sb.toString());
    }

    @GetMapping("/orders.csv")
    @PreAuthorize("#storeId == null or @outletGuard.canAccess(authentication, #storeId)")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> exportOrders(@AuthenticationPrincipal AppUserPrincipal principal,
                                               @RequestParam(required = false) Long storeId,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        Collection<Long> storeIds = null;
        if (storeId != null) {
            storeIds = List.of(storeId);
        } else if (!OutletScopeService.isAllOutlet(principal.roles())) {
            List<Long> ids = outletScope.storeIdsForUser(principal.userId(), principal.roles());
            storeIds = ids.isEmpty() ? List.of(-1L) : ids;
        }
        StringBuilder sb = new StringBuilder("order_id,order_number,store_id,status,payment_method,payment_status,total_amount,placed_at\n");
        List<OrderSummaryDto> orders = adminOrderService.queueAll(storeIds, status, from, to, null, null, PageRequest.of(0, 1000)).getContent();
        for (OrderSummaryDto o : orders) {
            sb.append(o.id()).append(',')
                    .append(csv(o.orderNumber())).append(',')
                    .append(o.storeId()).append(',')
                    .append(csv(o.status())).append(',')
                    .append(csv(o.paymentMethod())).append(',')
                    .append(csv(o.paymentStatus())).append(',')
                    .append(o.totalAmount()).append(',')
                    .append(o.placedAt() == null ? "" : o.placedAt()).append('\n');
        }
        return csvResponse("orders.csv", sb.toString());
    }

    private static ResponseEntity<byte[]> csvResponse(String filename, String body) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header("Content-Disposition", "attachment; filename=" + filename)
                .body(body.getBytes(StandardCharsets.UTF_8));
    }

    private static String csv(String v) {
        if (v == null) return "";
        String escaped = v.replace("\"", "\"\"");
        return (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n"))
                ? "\"" + escaped + "\""
                : escaped;
    }
}
