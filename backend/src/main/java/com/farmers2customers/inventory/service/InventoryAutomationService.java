package com.farmers2customers.inventory.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;

import com.farmers2customers.cart.entity.StockMovement;
import com.farmers2customers.cart.repository.StockMovementRepository;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.notification.service.NotificationService;
import com.farmers2customers.inventory.entity.InventoryAlert;
import com.farmers2customers.inventory.entity.InventoryBatch;
import com.farmers2customers.inventory.entity.StockSubscription;
import com.farmers2customers.inventory.repository.InventoryAlertRepository;
import com.farmers2customers.inventory.repository.InventoryBatchRepository;
import com.farmers2customers.inventory.repository.StockSubscriptionRepository;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreUserRepository;

/**
 * Inventory automation (INV-13..20, INV-15):
 *  - low-stock threshold alerts with dedupe + auto-resolve re-arm
 *  - near-expiry / expired batch alerts and quarantine
 *  - back-in-stock subscription notifications on sellable-stock transitions
 *  - abnormal-depletion detection from the stock_movements ledger
 *  - outlet reorder suggestions (sales velocity × lead time + safety stock)
 *
 * All detection is sweep-based (scheduler) except restock, which hooks the
 * availability transition inside {@link InventoryService} mutations.
 * Every alert is deduped by a unique key; nothing here mutates stock —
 * corrections always go through {@link InventoryService#adjust}.
 */
@Service
@Transactional
public class InventoryAutomationService {

    private static final Logger log = LoggerFactory.getLogger(InventoryAutomationService.class);

    public static final String LOW_STOCK = "LOW_STOCK";
    public static final String NEAR_EXPIRY = "NEAR_EXPIRY";
    public static final String EXPIRED_BATCH = "EXPIRED_BATCH";
    public static final String DEPLETION = "DEPLETION_ANOMALY";
    public static final String RESTOCK = "BACK_IN_STOCK";

    private final StoreInventoryRepository inventoryRepository;
    private final InventoryAlertRepository alertRepository;
    private final StockSubscriptionRepository subscriptionRepository;
    private final InventoryBatchRepository batchRepository;
    private final StockMovementRepository movementRepository;
    private final StoreUserRepository storeUserRepository;
    private final NotificationService notificationService;
    private final ProductRepository productRepository;
    private final ObjectMapper objectMapper;
    private final int expiryWarningDays;
    private final int depletionWindowDays;
    private final BigDecimal depletionMultiplier;
    private final BigDecimal depletionMinQty;
    private final int reorderLeadDays;

    public InventoryAutomationService(StoreInventoryRepository inventoryRepository,
                                      InventoryAlertRepository alertRepository,
                                      StockSubscriptionRepository subscriptionRepository,
                                      InventoryBatchRepository batchRepository,
                                      StockMovementRepository movementRepository,
                                      StoreUserRepository storeUserRepository,
                                      NotificationService notificationService,
                                      ProductRepository productRepository,
                                      ObjectMapper objectMapper,
                                      @Value("${f2c.inventory.expiry-warning-days:3}") int expiryWarningDays,
                                      @Value("${f2c.inventory.depletion-window-days:7}") int depletionWindowDays,
                                      @Value("${f2c.inventory.depletion-multiplier:3}") BigDecimal depletionMultiplier,
                                      @Value("${f2c.inventory.depletion-min-qty:5}") BigDecimal depletionMinQty,
                                      @Value("${f2c.inventory.reorder-lead-days:3}") int reorderLeadDays) {
        this.inventoryRepository = inventoryRepository;
        this.alertRepository = alertRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.batchRepository = batchRepository;
        this.movementRepository = movementRepository;
        this.storeUserRepository = storeUserRepository;
        this.notificationService = notificationService;
        this.productRepository = productRepository;
        this.objectMapper = objectMapper;
        this.expiryWarningDays = expiryWarningDays;
        this.depletionWindowDays = depletionWindowDays;
        this.depletionMultiplier = depletionMultiplier;
        this.depletionMinQty = depletionMinQty;
        this.reorderLeadDays = reorderLeadDays;
    }

    // ---------- INV-13: low-stock alerts ----------

    /** Creates/resolves LOW_STOCK alerts for every inventory row of a store. */
    public int sweepLowStock(Long storeId) {
        int created = 0;
        for (StoreInventory inv : inventoryRepository.findByStoreId(storeId)) {
            BigDecimal threshold = inv.getLowStockThreshold();
            if (threshold == null || threshold.signum() <= 0) continue;
            boolean low = inv.available().compareTo(threshold) <= 0;
            // Bookkeeping: stamp stockout_at for zero-sellable rows that predate
            // the watcher (e.g. seeded data) so the next restock notifies.
            if (inv.available().signum() <= 0 && inv.getStockoutAt() == null) {
                inv.setStockoutAt(Instant.now());
                inventoryRepository.save(inv);
            }
            String key = LOW_STOCK + ":" + inv.getId();
            if (low) {
                created += raiseAlert(storeId, inv.getProductId(), inv.getVariantId(), LOW_STOCK, key,
                        "{\"available\":\"" + inv.available() + "\",\"threshold\":\"" + threshold + "\"}") ? 1 : 0;
            } else {
                alertRepository.findByDedupeKey(key).ifPresent(a -> {
                    if (!InventoryAlert.RESOLVED.equals(a.getStatus())) a.resolve(null);
                });
            }
        }
        return created;
    }

    // ---------- INV-17/18: expiry ----------

    /** Marks past-expiry batches EXPIRED and raises near-expiry alerts. */
    public int sweepExpiry(Long storeId) {
        LocalDate today = LocalDate.now();
        LocalDate warnBefore = today.plusDays(expiryWarningDays);
        int raised = 0;
        // All ACTIVE batches for the store expiring within the warning window.
        List<InventoryBatch> candidates = batchRepository
                .findByStoreIdAndStatusAndExpiryDateLessThanEqual(storeId, InventoryBatch.ACTIVE, warnBefore);
        for (InventoryBatch b : candidates) {
            if (b.getExpiryDate() == null) continue;
            if (b.getExpiryDate().isBefore(today)) {
                b.expire();
                batchRepository.save(b);
                raised += raiseAlert(storeId, b.getProductId(), b.getVariantId(), EXPIRED_BATCH,
                        EXPIRED_BATCH + ":" + b.getId(),
                        "{\"batchCode\":\"" + b.getBatchCode() + "\",\"expiryDate\":\"" + b.getExpiryDate() + "\"}") ? 1 : 0;
            } else {
                raised += raiseAlert(storeId, b.getProductId(), b.getVariantId(), NEAR_EXPIRY,
                        NEAR_EXPIRY + ":" + b.getId(),
                        "{\"batchCode\":\"" + b.getBatchCode() + "\",\"expiryDate\":\"" + b.getExpiryDate()
                                + "\",\"quantity\":\"" + b.getQuantity() + "\"}") ? 1 : 0;
            }
        }
        return raised;
    }

    /**
     * INV-18 checkout guard: when batch rows exist for the item pool, selling
     * is blocked only if NO tracked batch is currently sellable (all expired,
     * quarantined or depleted). Items without batch tracking are unaffected.
     */
    public void assertSellableBatches(Long storeId, Long productId, Long variantId) {
        List<InventoryBatch> batches = batchRepository
                .findByStoreIdAndProductIdAndVariantIdAndStatusNot(storeId, productId, variantId,
                        InventoryBatch.DEPLETED);
        if (batches.isEmpty()) return; // untracked item — legacy behaviour
        LocalDate today = LocalDate.now();
        boolean anySellable = batches.stream().anyMatch(b -> b.isSellableOn(today));
        if (!anySellable) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Item is unavailable: all tracked batches are expired or quarantined");
        }
    }

    // ---------- INV-20: abnormal depletion ----------

    /**
     * Flags items whose outflow today exceeds multiplier × the trailing
     * window's daily average AND an absolute minimum. One alert per item per
     * day (dedupe key includes the date) — review-only, never auto-adjusts.
     */
    public int sweepDepletion(Long storeId) {
        Instant now = Instant.now();
        Instant dayStart = now.truncatedTo(java.time.temporal.ChronoUnit.DAYS);
        Instant windowStart = dayStart.minus(depletionWindowDays, ChronoUnit.DAYS);
        List<Object[]> todayRows = movementRepository.outflowByItem(storeId, dayStart, now);
        if (todayRows.isEmpty()) return 0;
        List<Object[]> priorRows = movementRepository.outflowByItem(storeId, windowStart, dayStart);
        Map<String, BigDecimal> priorDailyAvg = priorRows.stream().collect(Collectors.toMap(
                r -> r[1] + ":" + r[2],
                r -> ((BigDecimal) r[3]).negate()
                        .divide(BigDecimal.valueOf(depletionWindowDays), 3, RoundingMode.HALF_UP)));
        int raised = 0;
        String today = LocalDate.now().toString();
        for (Object[] row : todayRows) {
            BigDecimal todayOut = ((BigDecimal) row[3]).negate();
            if (todayOut.compareTo(depletionMinQty) < 0) continue;
            BigDecimal avg = priorDailyAvg.getOrDefault(row[1] + ":" + row[2], BigDecimal.ZERO);
            if (avg.signum() > 0 && todayOut.compareTo(avg.multiply(depletionMultiplier)) <= 0) continue;
            // No history baseline: flag only clearly large single-day drops.
            if (avg.signum() == 0 && todayOut.compareTo(depletionMinQty.multiply(BigDecimal.TEN)) < 0) continue;
            Long productId = (Long) row[1];
            Long variantId = (Long) row[2];
            raised += raiseAlert(storeId, productId, variantId, DEPLETION,
                    DEPLETION + ":" + storeId + ":" + productId + ":" + variantId + ":" + today,
                    "{\"todayOutflow\":\"" + todayOut + "\",\"priorDailyAvg\":\"" + avg + "\"}") ? 1 : 0;
        }
        return raised;
    }

    // ---------- INV-15: back-in-stock ----------

    /**
     * Called by {@link InventoryService} after every quantity mutation.
     * Tracks sellable-zero transitions on {@code store_inventory.stockout_at}
     * and notifies eligible subscribers once per stockout cycle.
     */
    public void onAvailabilityChange(StoreInventory inv) {
        boolean sellable = inv.available().compareTo(BigDecimal.ZERO) > 0;
        if (!sellable && inv.getStockoutAt() == null) {
            inv.setStockoutAt(Instant.now());
            inventoryRepository.save(inv);
        } else if (sellable && inv.getStockoutAt() != null) {
            Instant stockoutAt = inv.getStockoutAt();
            inv.setStockoutAt(null);
            inventoryRepository.save(inv);
            notifyRestock(inv, stockoutAt);
        }
    }

    private void notifyRestock(StoreInventory inv, Instant stockoutAt) {
        List<StockSubscription> subs = subscriptionRepository.findActiveForItem(
                inv.getStoreId(), inv.getProductId(), inv.getVariantId());
        int sent = 0;
        for (StockSubscription s : subs) {
            // Only notify if the customer hasn't already been told about THIS stockout.
            if (s.getLastNotifiedAt() != null && !s.getLastNotifiedAt().isBefore(stockoutAt)) continue;
            try {
                notificationService.notifyUser(s.getUserId(), "BACK_IN_STOCK",
                        "Back in stock",
                        productName(inv.getProductId()) + " is available again at your outlet.",
                        "{\"storeId\":" + inv.getStoreId() + ",\"productId\":" + inv.getProductId()
                                + ",\"variantId\":" + inv.getVariantId() + "}");
                s.markNotified();
                subscriptionRepository.save(s);
                sent++;
            } catch (Exception e) {
                log.warn("Restock notify failed for subscription {}: {}", s.getId(), e.getMessage());
            }
        }
        if (sent > 0) {
            log.info("Restock notified {} subscriber(s) for product {} at store {}",
                    sent, inv.getProductId(), inv.getStoreId());
        }
    }

    // ---------- INV-16: reorder suggestions ----------

    /**
     * Recommended order quantity per item: demand over {@code windowDays} ×
     * lead days + safety stock (low_stock_threshold) − current available.
     * Positive values only; suggestions, never purchase orders.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> reorderSuggestions(Long storeId, int windowDays) {
        Instant since = Instant.now().minus(windowDays, ChronoUnit.DAYS);
        List<Object[]> sales = movementRepository.salesByItem(storeId, since);
        Map<String, BigDecimal> demand = sales.stream().collect(Collectors.toMap(
                r -> r[0] + ":" + r[1], r -> ((BigDecimal) r[2]).negate(),
                BigDecimal::add));
        return inventoryRepository.findByStoreId(storeId).stream()
                .filter(inv -> demand.containsKey(inv.getProductId() + ":" + (inv.getVariantId() == null ? "null" : inv.getVariantId())))
                .map(inv -> {
                    BigDecimal sold = demand.get(inv.getProductId() + ":"
                            + (inv.getVariantId() == null ? "null" : inv.getVariantId()));
                    BigDecimal daily = sold.divide(BigDecimal.valueOf(windowDays), 3, RoundingMode.HALF_UP);
                    BigDecimal safety = inv.getLowStockThreshold() == null ? BigDecimal.ZERO : inv.getLowStockThreshold();
                    BigDecimal target = daily.multiply(BigDecimal.valueOf(reorderLeadDays + windowDays))
                            .add(safety);
                    BigDecimal suggested = target.subtract(inv.available()).max(BigDecimal.ZERO)
                            .setScale(0, RoundingMode.CEILING);
                    return Map.<String, Object>of(
                            "inventoryId", inv.getId(),
                            "productId", inv.getProductId(),
                            "variantId", inv.getVariantId() == null ? "" : inv.getVariantId(),
                            "productName", productName(inv.getProductId()),
                            "soldInWindow", sold, "avgDailyDemand", daily,
                            "available", inv.available(), "safetyStock", safety,
                            "suggestedQty", suggested);
                })
                .filter(m -> ((BigDecimal) m.get("suggestedQty")).signum() > 0)
                .sorted((a, b) -> ((BigDecimal) b.get("suggestedQty"))
                        .compareTo((BigDecimal) a.get("suggestedQty")))
                .toList();
    }

    // ---------- alert plumbing ----------

    /** Insert-if-absent alert + staff fan-out; reopens a RESOLVED alert for a new episode. */
    boolean raiseAlert(Long storeId, Long productId, Long variantId, String kind,
                       String dedupeKey, String detailJson) {
        var existing = alertRepository.findByDedupeKey(dedupeKey);
        if (existing.isPresent()) {
            InventoryAlert a = existing.get();
            if (!InventoryAlert.RESOLVED.equals(a.getStatus())) return false;
            a.reopen();
            alertRepository.save(a);
            notifyStoreStaff(storeId, kind, productId, detailJson);
            return true;
        }
        try {
            InventoryAlert alert = alertRepository.save(
                    InventoryAlert.of(storeId, productId, variantId, kind, dedupeKey, detailJson));
            notifyStoreStaff(storeId, kind, productId, detailJson);
            return true;
        } catch (org.springframework.dao.DataIntegrityViolationException dup) {
            return false; // concurrent sweep won the unique key
        }
    }

    private void notifyStoreStaff(Long storeId, String kind, Long productId, String detailJson) {
        List<StoreUser> members = storeUserRepository.findByStoreId(storeId);
        if (members.isEmpty()) {
            log.warn("Inventory alert {} for store {} has no staff recipients", kind, storeId);
            return;
        }
        String title = switch (kind) {
            case LOW_STOCK -> "Low stock alert";
            case NEAR_EXPIRY -> "Stock nearing expiry";
            case EXPIRED_BATCH -> "Expired stock quarantined";
            case DEPLETION -> "Abnormal stock depletion";
            default -> "Inventory alert";
        };
        for (StoreUser su : members) {
            try {
                notificationService.notifyUser(su.getUserId(), "INVENTORY_ALERT", title,
                        productName(productId) + " — " + kind.replace('_', ' ').toLowerCase(),
                        "{\"storeId\":" + storeId + ",\"productId\":" + productId
                                + ",\"alertKind\":\"" + kind + "\",\"detail\":"
                                + (detailJson == null ? "null" : detailJson) + "}");
            } catch (Exception e) {
                log.warn("Failed to notify staff user {} for {}: {}", su.getUserId(), kind, e.getMessage());
            }
        }
    }

    private String productName(Long productId) {
        if (productId == null) return "Item";
        return productRepository.findById(productId).map(Product::getName).orElse("Item " + productId);
    }
}
