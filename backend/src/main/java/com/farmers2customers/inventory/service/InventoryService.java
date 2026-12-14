package com.farmers2customers.inventory.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.cart.entity.StockMovement;
import com.farmers2customers.cart.entity.StockReservation;
import com.farmers2customers.cart.repository.StockMovementRepository;
import com.farmers2customers.cart.repository.StockReservationRepository;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

/**
 * Transactional inventory. All mutations happen under a pessimistic row lock
 * and every change writes a stock_movements
 * ledger row. available = quantity_on_hand - quantity_reserved.
 *
 * Reservation rule (ADR): stock is NEVER reserved on cart add — only via
 * {@link #reserve} at the approved checkout stage (Phase 5E calls this).
 */
@Service
@Transactional
public class InventoryService {

    public static final String REF_ORDER = "ORDER";
    public static final String REF_RESERVATION = "RESERVATION";

    /** Reaper batch size — matches the SKIP LOCKED select limit. */
    static final int EXPIRY_BATCH_SIZE = 100;
    /** Upper bound on batches per sweep so one run cannot grow unbounded. */
    static final int MAX_EXPIRY_BATCHES = 20;

    private final StoreInventoryRepository inventoryRepository;
    private final StockMovementRepository movementRepository;
    private final StockReservationRepository reservationRepository;
    private final AuditService auditService;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final InventoryAutomationService automationService;

    @PersistenceContext
    private EntityManager entityManager;

    public InventoryService(StoreInventoryRepository inventoryRepository,
                            StockMovementRepository movementRepository,
                            StockReservationRepository reservationRepository,
                            AuditService auditService,
                            ProductRepository productRepository,
                            ProductVariantRepository variantRepository,
                            InventoryAutomationService automationService) {
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
        this.reservationRepository = reservationRepository;
        this.auditService = auditService;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.automationService = automationService;
    }

    // ---------- manual adjustments (admin) ----------

    /**
     * Applies a signed delta to quantity_on_hand. Types map to movement_type:
     * RECEIPT/WASTAGE/RETURN are constrained deltas; ADJUSTMENT is signed.
     */
    public StockMovement adjust(Long storeId, Long inventoryId, String type, BigDecimal delta,
                                String reason, Long userId) {
        if (reason == null || reason.isBlank() || reason.trim().length() < 3) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "A reason (min 3 chars) is required");
        }
        StoreInventory inv = inventoryRepository.findByIdForUpdate(inventoryId)
                .filter(i -> i.getStoreId().equals(storeId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Inventory row not found"));
        BigDecimal signed = switch (type) {
            case "RECEIPT", "RETURN" -> delta.abs();
            case "WASTAGE" -> delta.abs().negate();
            case "ADJUSTMENT" -> delta;
            default -> throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Invalid adjustment type: " + type);
        };
        BigDecimal newOnHand = inv.getQuantityOnHand().add(signed);
        if (newOnHand.signum() < 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Adjustment would make stock negative");
        }
        if (inv.getQuantityReserved().compareTo(newOnHand) > 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Adjustment would make reserved quantity exceed on-hand stock");
        }
        inv.setQuantityOnHand(newOnHand);
        inv.touch();
        inventoryRepository.save(inv);
        automationService.onAvailabilityChange(inv);
        auditService.record(new AuditService.AuditEntry(userId, "USER", "STOCK_ADJUSTED",
                "store_inventory", String.valueOf(inv.getId()), storeId, null, null,
                "{\"type\":\"" + type + "\",\"delta\":\"" + signed + "\",\"reason\":\""
                        + reason.trim().replace("\"", "'") + "\"}"));
        return movementRepository.save(StockMovement.of(storeId, inv.getProductId(), inv.getVariantId(),
                type, signed, inv.getQuantityOnHand(), inv.getQuantityReserved(), "MANUAL", null,
                reason.trim(), userId));
    }

    // ---------- reservations (checkout stage — called by Phase 5E) ----------

    /**
     * Atomically reserves {@code qty} for a reference (ORDER). Fails with 422
     * when insufficient available stock — overselling is impossible because the
     * availability check runs under a SELECT ... FOR UPDATE row lock.
     */
    public StockReservation reserve(Long storeId, Long productId, Long variantId, BigDecimal qty,
                                    String refType, Long refId, int ttlMinutes) {
        // SHARED products hold one stock pool (variantId NULL) in the product
        // base unit; a sale of {@code qty} variant units consumes
        // qty * baseUnitQuantity pool units. The reservation is stored in pool
        // units so release/consume/expiry need no variant knowledge.
        Long poolVariantId = variantId;
        BigDecimal poolQty = qty;
        if (variantId != null) {
            ProductVariant v = variantRepository.findById(variantId).orElse(null);
            Product p = v == null ? null
                    : productRepository.findById(v.getProductId()).orElse(null);
            if (p != null && !p.isTrackByVariant()) {
                poolVariantId = null;
                BigDecimal per = v.getBaseUnitQuantity() != null
                        && v.getBaseUnitQuantity().signum() > 0
                        ? v.getBaseUnitQuantity() : BigDecimal.ONE;
                poolQty = qty.multiply(per);
            }
        }
        StoreInventory inv = inventoryRepository.findByStoreIdAndProductIdAndVariantId(storeId, productId, poolVariantId)
                .orElseThrow(() -> ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "No inventory configured for this item at the outlet"));
        // INV-18: when batch/expiry tracking exists for this pool, refuse the
        // reservation if every tracked batch is expired/quarantined/depleted.
        automationService.assertSellableBatches(storeId, productId, poolVariantId);
        // Atomic conditional UPDATE — the availability predicate runs under
        // InnoDB's row lock, so concurrent checkouts across app instances
        // cannot both pass (no read-modify-write oversell window).
        int applied = inventoryRepository.incrementReservedIfAvailable(inv.getId(), poolQty);
        if (applied == 0) {
            BigDecimal[] q = currentQuantities(inv.getId());
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Insufficient stock: requested " + poolQty + ", available "
                            + (q == null ? "unknown" : q[0].subtract(q[1])));
        }
        // Our UPDATE holds the row lock until commit; read post-update
        // quantities via a current (locking) read — the REPEATABLE READ
        // snapshot on the managed entity may predate concurrent commits.
        BigDecimal[] q = currentQuantities(inv.getId());
        if (q == null) {
            throw ApiException.notFound(ErrorCode.NOT_FOUND, "Inventory row not found");
        }
        inv.setQuantityOnHand(q[0]);
        inv.setQuantityReserved(q[1]);
        inv.touch();
        inventoryRepository.save(inv);
        automationService.onAvailabilityChange(inv);
        StockReservation res = reservationRepository.save(StockReservation.of(storeId, productId, poolVariantId,
                poolQty, refType, refId, Instant.now().plus(ttlMinutes, ChronoUnit.MINUTES)));
        movementRepository.save(StockMovement.of(storeId, productId, poolVariantId, "RESERVE", poolQty,
                inv.getQuantityOnHand(), inv.getQuantityReserved(), refType, refId, null, null));
        return res;
    }

    /** Releases an ACTIVE reservation back to available stock. Idempotent. */
    public void release(StockReservation res, String reason) {
        if (!StockReservation.Status.ACTIVE.name().equals(res.getStatus())) {
            return;
        }
        res.setStatus(StockReservation.Status.RELEASED.name());
        res.setReleasedAt(Instant.now());
        reservationRepository.save(res);
        lockedInventory(res).ifPresent(inv -> {
            inv.setQuantityReserved(inv.getQuantityReserved().subtract(res.getQuantity()));
            inv.touch();
            inventoryRepository.save(inv);
            automationService.onAvailabilityChange(inv);
            movementRepository.save(StockMovement.of(res.getStoreId(), res.getProductId(), res.getVariantId(),
                    "RELEASE", res.getQuantity().negate(), inv.getQuantityOnHand(), inv.getQuantityReserved(),
                    res.getReferenceType(), res.getReferenceId(), reason, null));
        });
    }

    /** Converts a reservation into a sale: on_hand and reserved both decrease. */
    public void consume(StockReservation res) {
        if (!StockReservation.Status.ACTIVE.name().equals(res.getStatus())) {
            return;
        }
        res.setStatus(StockReservation.Status.CONSUMED.name());
        res.setConsumedAt(Instant.now());
        reservationRepository.save(res);
        lockedInventory(res).ifPresent(inv -> {
            inv.setQuantityOnHand(inv.getQuantityOnHand().subtract(res.getQuantity()));
            inv.setQuantityReserved(inv.getQuantityReserved().subtract(res.getQuantity()));
            inv.touch();
            inventoryRepository.save(inv);
            automationService.onAvailabilityChange(inv);
            movementRepository.save(StockMovement.of(res.getStoreId(), res.getProductId(), res.getVariantId(),
                    "SALE", res.getQuantity().negate(), inv.getQuantityOnHand(), inv.getQuantityReserved(),
                    res.getReferenceType(), res.getReferenceId(), null, null));
        });
    }

    /**
     * Expires overdue ACTIVE reservations in batches of {@link #EXPIRY_BATCH_SIZE}
     * selected with {@code SELECT ... FOR UPDATE SKIP LOCKED}. Sibling
     * application instances skip rows this transaction already holds, so
     * quantity_reserved is never decremented twice under horizontal scaling.
     */
    public int expireOverdue() {
        int total = 0;
        for (int batch = 0; batch < MAX_EXPIRY_BATCHES; batch++) {
            List<StockReservation> overdue = reservationRepository
                    .findExpiredActiveForUpdate(Instant.now(), EXPIRY_BATCH_SIZE);
            if (overdue.isEmpty()) {
                break;
            }
            for (StockReservation r : overdue) {
                r.setStatus(StockReservation.Status.EXPIRED.name());
                reservationRepository.save(r);
                lockedInventory(r).ifPresent(inv -> {
                    inv.setQuantityReserved(inv.getQuantityReserved().subtract(r.getQuantity()));
                    inv.touch();
                    inventoryRepository.save(inv);
                    automationService.onAvailabilityChange(inv);
                    movementRepository.save(StockMovement.of(r.getStoreId(), r.getProductId(), r.getVariantId(),
                            "RELEASE", r.getQuantity().negate(), inv.getQuantityOnHand(), inv.getQuantityReserved(),
                            r.getReferenceType(), r.getReferenceId(), "reservation expired", null));
                });
            }
            // Make the EXPIRED statuses visible to the next SKIP LOCKED select
            // (native queries do not reliably trigger auto-flush).
            reservationRepository.flush();
            total += overdue.size();
            if (overdue.size() < EXPIRY_BATCH_SIZE) {
                break;
            }
        }
        return total;
    }

    // ---------- reads ----------

    @Transactional(readOnly = true)
    public java.util.Optional<StoreInventory> inventoryFor(Long storeId, Long productId, Long variantId) {
        return inventoryRepository.findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId);
    }

    private java.util.Optional<StoreInventory> inventoryForUpdate(Long storeId, Long productId, Long variantId) {
        // Locking read must be the first statement in the TX — see repository javadoc.
        // If the entity was already loaded by an earlier UNLOCKED read in this TX
        // (e.g. cart availability), Hibernate returns the managed instance whose
        // field values still reflect the old REPEATABLE READ snapshot even though
        // the row is now locked — availability() would oversell. Re-read the
        // quantities with a locking (current) read and copy them onto the entity.
        return inventoryRepository.findWithLockByStoreIdAndProductIdAndVariantId(storeId, productId, variantId)
                .map(this::freshLockedQuantities);
    }

    /** Copies latest committed on-hand/reserved onto the locked entity. */
    private StoreInventory freshLockedQuantities(StoreInventory inv) {
        BigDecimal[] q = currentQuantities(inv.getId());
        if (q != null) {
            inv.setQuantityOnHand(q[0]);
            inv.setQuantityReserved(q[1]);
        }
        return inv;
    }

    /**
     * Current (locking) read of on-hand/reserved for one inventory row.
     * Returns null when the row no longer exists.
     */
    private BigDecimal[] currentQuantities(Long inventoryId) {
        java.util.List<?> rows = entityManager.createNativeQuery(
                        "SELECT quantity_on_hand, quantity_reserved FROM store_inventory WHERE id = :id FOR UPDATE")
                .setParameter("id", inventoryId)
                .getResultList();
        if (rows.isEmpty()) {
            return null;
        }
        Object[] row = (Object[]) rows.get(0);
        return new BigDecimal[]{(BigDecimal) row[0], (BigDecimal) row[1]};
    }

    private java.util.Optional<StoreInventory> lockedInventory(StockReservation res) {
        return inventoryForUpdate(res.getStoreId(), res.getProductId(), res.getVariantId());
    }
}
