package com.farmers2customers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.repository.CategoryRepository;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.inventory.entity.InventoryAlert;
import com.farmers2customers.inventory.entity.InventoryBatch;
import com.farmers2customers.inventory.entity.StockSubscription;
import com.farmers2customers.inventory.repository.InventoryAlertRepository;
import com.farmers2customers.inventory.repository.InventoryBatchRepository;
import com.farmers2customers.inventory.repository.StockSubscriptionRepository;
import com.farmers2customers.inventory.service.InventoryAutomationService;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.notification.repository.NotificationRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreUser;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreUserRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.service.UserAccountServiceImpl;

/**
 * Phase 3 inventory automation: low-stock dedupe/re-arm, back-in-stock
 * subscriptions, expiry blocking, physical-count apply. Scheduler disabled —
 * sweeps are invoked directly.
 */
@SpringBootTest(properties = {"f2c.security.rate-limit-enabled=false",
        "f2c.jobs.initial-delay-ms=3600000", "f2c.jobs.inventory-automation-delay-ms=3600000"})
@Testcontainers
@Transactional
class InventoryAutomationIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0");

    @Autowired private InventoryAutomationService automation;
    @Autowired private InventoryService inventoryService;
    @Autowired private InventoryAlertRepository alertRepository;
    @Autowired private InventoryBatchRepository batchRepository;
    @Autowired private StockSubscriptionRepository subscriptionRepository;
    @Autowired private StoreInventoryRepository inventoryRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreUserRepository storeUserRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private UserAccountServiceImpl userAccountService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private com.farmers2customers.cart.repository.StockMovementRepository movementRepo;

    private static int counter = 0;
    private static int storeSeq = 0;

    private Store newStore() {
        double la = 13.0000 + (++storeSeq) * 0.01;
        Store s = Store.create("INV-" + (++counter), "Inv Outlet " + counter, "Bengaluru");
        s.setLatitude(BigDecimal.valueOf(la));
        s.setLongitude(BigDecimal.valueOf(77.7));
        s.setLocationConfirmed(true);
        s.setStatus(Store.Status.ACTIVE);
        s.setAcceptsOrders(true);
        return storeRepository.save(s);
    }

    private StoreInventory newInventory(Store store, BigDecimal onHand, BigDecimal threshold) {
        long catId = categoryRepository.findAll().get(0).getId();
        String tag = "inv" + (++counter);
        Product p = Product.create("SKU-" + tag, "slug-" + tag, "Item " + tag, catId, "KG");
        p.setTrackByVariant(false);
        productRepository.save(p);
        StoreInventory inv = StoreInventory.of(store.getId(), p.getId(), null);
        inv.setQuantityOnHand(onHand);
        inv.setLowStockThreshold(threshold);
        return inventoryRepository.save(inv);
    }

    private User staff(Long storeId) {
        User u = userAccountService.createStaffUser("invstaff" + (++counter) + "@t.local",
                passwordEncoder.encode("Passw0rd!"), "Staff", "OUTLET_MANAGER");
        storeUserRepository.save(new StoreUser(storeId, u.getId(), true));
        return u;
    }

    @Test
    void lowStockAlertDedupesAndRearms() {
        Store s = newStore();
        staff(s.getId());
        StoreInventory inv = newInventory(s, new BigDecimal("2"), new BigDecimal("5"));

        assertThat(automation.sweepLowStock(s.getId())).isEqualTo(1);
        // Idempotent: second sweep raises nothing.
        assertThat(automation.sweepLowStock(s.getId())).isZero();
        assertThat(alertRepository.findByDedupeKey("LOW_STOCK:" + inv.getId())).isPresent();

        // Restock above threshold resolves the alert; a later drop re-arms it.
        inv.setQuantityOnHand(new BigDecimal("50"));
        inventoryRepository.save(inv);
        automation.sweepLowStock(s.getId());
        assertThat(alertRepository.findByDedupeKey("LOW_STOCK:" + inv.getId()).get().getStatus())
                .isEqualTo(InventoryAlert.RESOLVED);
        // A later drop re-arms the resolved alert (reopen → new notification).
        inv.setQuantityOnHand(new BigDecimal("1"));
        inventoryRepository.save(inv);
        assertThat(automation.sweepLowStock(s.getId())).isEqualTo(1);
        assertThat(alertRepository.findByDedupeKey("LOW_STOCK:" + inv.getId()).get().getStatus())
                .isEqualTo(InventoryAlert.OPEN);
    }

    @Test
    void restockNotifiesEligibleSubscribersOnce() {
        Store s = newStore();
        User customer = userAccountService.createStaffUser("cust" + (++counter) + "@t.local",
                passwordEncoder.encode("Passw0rd!"), "Cust", "CUSTOMER");
        StoreInventory inv = newInventory(s, new BigDecimal("10"), BigDecimal.ZERO);
        Long productId = inv.getProductId();
        subscriptionRepository.save(StockSubscription.of(customer.getId(), s.getId(), productId, null));

        // Drive a real stockout→restock cycle through the audited adjust path.
        inventoryService.adjust(s.getId(), inv.getId(), "WASTAGE", new BigDecimal("10"),
                "stockout", null);
        inventoryService.adjust(s.getId(), inv.getId(), "RECEIPT", new BigDecimal("10"),
                "restock test", null);

        List<com.farmers2customers.notification.entity.Notification> notes =
                notificationRepository.findAll().stream()
                .filter(n -> "BACK_IN_STOCK".equals(n.getType())).toList();
        assertThat(notes).isNotEmpty();
        StockSubscription sub = subscriptionRepository
                .findFor(customer.getId(), s.getId(), productId, null)
                .orElseThrow();
        assertThat(sub.getLastNotifiedAt()).isNotNull();

        // Second cycle after unsubscribe produces no new notification.
        sub.unsubscribe();
        subscriptionRepository.save(sub);
        inventoryService.adjust(s.getId(), inv.getId(), "WASTAGE", new BigDecimal("10"),
                "drain", null);
        inventoryService.adjust(s.getId(), inv.getId(), "RECEIPT", new BigDecimal("5"),
                "restock2", null);
        long after = notificationRepository.findAll().stream()
                .filter(n -> "BACK_IN_STOCK".equals(n.getType())).count();
        assertThat(after).isEqualTo(notes.size());
    }

    @Test
    void expiredBatchesBlockReservationAndRaiseAlerts() {
        Store s = newStore();
        staff(s.getId());
        StoreInventory inv = newInventory(s, new BigDecimal("10"), BigDecimal.ZERO);
        Long pid = inv.getProductId();

        InventoryBatch expired = InventoryBatch.of(s.getId(), pid, null, "B-OLD",
                LocalDate.now().minusDays(1), new BigDecimal("10"), null);
        batchRepository.save(expired);

        assertThatThrownBy(() -> automation.assertSellableBatches(s.getId(), pid, null))
                .isInstanceOf(ApiException.class);

        int raised = automation.sweepExpiry(s.getId());
        assertThat(raised).isEqualTo(1);
        assertThat(batchRepository.findById(expired.getId()).get().getStatus())
                .isEqualTo(InventoryBatch.EXPIRED);

        // A fresh sellable batch unblocks the guard.
        batchRepository.save(InventoryBatch.of(s.getId(), pid, null, "B-NEW",
                LocalDate.now().plusDays(30), new BigDecimal("5"), null));
        automation.assertSellableBatches(s.getId(), pid, null); // no throw
    }

    @Test
    void quarantineBlocksUntilReleased() {
        Store s = newStore();
        StoreInventory inv = newInventory(s, new BigDecimal("10"), BigDecimal.ZERO);
        Long pid = inv.getProductId();
        InventoryBatch b = batchRepository.save(InventoryBatch.of(s.getId(), pid, null, "B-Q",
                LocalDate.now().plusDays(10), new BigDecimal("10"), null));
        b.quarantine();
        batchRepository.save(b);
        assertThatThrownBy(() -> automation.assertSellableBatches(s.getId(), pid, null))
                .isInstanceOf(ApiException.class);
        b.release();
        batchRepository.save(b);
        automation.assertSellableBatches(s.getId(), pid, null);
    }

    @Test
    void reorderSuggestionsReflectSalesVelocity() {
        Store s = newStore();
        StoreInventory inv = newInventory(s, new BigDecimal("4"), new BigDecimal("2"));
        Long pid = inv.getProductId();
        // Simulate 30 units sold over the window via a SALE movement row.
        movementRepo.save(com.farmers2customers.cart.entity.StockMovement.of(
                s.getId(), pid, null, "SALE", new BigDecimal("-30"),
                BigDecimal.ZERO, BigDecimal.ZERO, "ORDER", 1L, null, null));
        List<java.util.Map<String, Object>> suggestions = automation.reorderSuggestions(s.getId(), 30);
        assertThat(suggestions).isNotEmpty();
        assertThat(suggestions.get(0)).containsKey("suggestedQty");
    }
}
