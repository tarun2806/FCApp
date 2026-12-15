package com.farmers2customers.notification.service;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.farmers2customers.cart.entity.Cart;
import com.farmers2customers.cart.repository.CartItemRepository;
import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.notification.entity.CrmTouch;
import com.farmers2customers.notification.repository.CrmTouchRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.UserRepository;

import tools.jackson.databind.ObjectMapper;

/**
 * Consent-aware customer engagement (CRM-41 abandoned cart, CRM-42 reorder).
 *
 * Every send is exactly-once via {@code crm_touches.dedupe_key}, gated on
 * user consent (marketingConsent or notifyPromotions), revalidates outlet
 * state, and respects quiet hours — messages due inside the quiet window are
 * scheduled for the next allowed instant instead of skipped.
 */
@Service
public class CustomerEngagementService {

    private static final Logger log = LoggerFactory.getLogger(CustomerEngagementService.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final CrmTouchRepository crmTouchRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final PaymentRepository paymentRepository;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiresNewTx;

    private final int abandonedCartMinutes;
    private final int abandonedCartMaxAgeHours;
    private final double reorderIntervalMultiplier;
    private final int reorderMaxDays;
    private final LocalTime quietStart;
    private final LocalTime quietEnd;

    public CustomerEngagementService(CartRepository cartRepository,
                                     CartItemRepository cartItemRepository,
                                     CrmTouchRepository crmTouchRepository,
                                     UserRepository userRepository,
                                     StoreRepository storeRepository,
                                     PaymentRepository paymentRepository,
                                     NotificationService notificationService,
                                     ObjectMapper objectMapper,
                                     PlatformTransactionManager transactionManager,
                                     @Value("${f2c.crm.abandoned-cart-minutes:120}") int abandonedCartMinutes,
                                     @Value("${f2c.crm.abandoned-cart-max-age-hours:72}") int abandonedCartMaxAgeHours,
                                     @Value("${f2c.crm.reorder-interval-multiplier:1.0}") double reorderIntervalMultiplier,
                                     @Value("${f2c.crm.reorder-max-days:120}") int reorderMaxDays,
                                     @Value("${f2c.crm.quiet-start:21:00}") String quietStart,
                                     @Value("${f2c.crm.quiet-end:08:00}") String quietEnd) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.crmTouchRepository = crmTouchRepository;
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.paymentRepository = paymentRepository;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
        this.abandonedCartMinutes = abandonedCartMinutes;
        this.abandonedCartMaxAgeHours = abandonedCartMaxAgeHours;
        this.reorderIntervalMultiplier = reorderIntervalMultiplier;
        this.reorderMaxDays = reorderMaxDays;
        this.quietStart = LocalTime.parse(quietStart);
        this.quietEnd = LocalTime.parse(quietEnd);
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(
                org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * CRM-41: one reminder per abandoned cart. Window: cart untouched for
     * {@code abandoned-cart-minutes} but no older than
     * {@code abandoned-cart-max-age-hours}.
     */
    public int sweepAbandonedCarts() {
        Instant now = Instant.now();
        Instant staleBefore = now.minus(abandonedCartMinutes, ChronoUnit.MINUTES);
        Instant staleAfter = now.minus(abandonedCartMaxAgeHours, ChronoUnit.HOURS);
        List<Cart> candidates = cartRepository
                .findTop200ByStatusAndUserIdIsNotNullAndUpdatedAtBeforeOrderByUpdatedAtAsc(
                        Cart.STATUS_ACTIVE, staleBefore);
        int sent = 0;
        for (Cart cart : candidates) {
            try {
                if (cart.getUpdatedAt() != null && cart.getUpdatedAt().isBefore(staleAfter)) {
                    continue; // too old — win-back is a different campaign
                }
                if (processAbandonedCart(cart, now)) {
                    sent++;
                }
            } catch (Exception e) {
                log.warn("Abandoned-cart processing failed for cart {}: {}", cart.getId(), e.getMessage());
            }
        }
        return sent;
    }

    private boolean processAbandonedCart(Cart cart, Instant now) {
        return Boolean.TRUE.equals(requiresNewTx.execute(status -> {
            String dedupeKey = "cart-abandon-" + cart.getId();
            if (crmTouchRepository.findByDedupeKey(dedupeKey).isPresent()) {
                return false;
            }
            Optional<User> userOpt = userRepository.findById(cart.getUserId());
            if (userOpt.isEmpty() || !userOpt.get().isActive() || !engagementEligible(userOpt.get())) {
                return false;
            }
            if (!cartItemRepository.existsByCartId(cart.getId())) {
                return false; // emptied since it went stale
            }
            if (!storeAcceptsOrders(cart.getStoreId())) {
                return false;
            }
            // Record the touch first — exactly-once even if the send path fails.
            crmTouchRepository.save(CrmTouch.of(CrmTouch.KIND_CART_ABANDON, dedupeKey,
                    cart.getUserId(), cart.getId(), cart.getStoreId(),
                    "cart idle since " + cart.getUpdatedAt()));
            deliver("CART_ABANDON", cart.getUserId(),
                    "You left items in your cart",
                    "Your cart is still saved — complete your order before it expires.",
                    cart.getId(), cart.getStoreId(), now);
            return true;
        }));
    }

    /**
     * CRM-42: reorder reminder when a customer's measured purchase interval
     * has elapsed since their last delivered order. Interval = mean gap
     * between consecutive captured payments on DELIVERED orders; requires at
     * least two orders. One reminder per last-order cycle (dedupe keyed on
     * the last order id, so a new purchase re-arms eligibility).
     */
    public int sweepReorderReminders() {
        Map<Long, List<DeliveredPurchase>> purchases = new LinkedHashMap<>();
        for (Object[] row : paymentRepository.deliveredCaptureTimes()) {
            Long orderId = ((Number) row[0]).longValue();
            Long userId = ((Number) row[1]).longValue();
            Long storeId = row[2] == null ? null : ((Number) row[2]).longValue();
            Instant paidAt = row[3] instanceof Instant i ? i
                    : ((java.sql.Timestamp) row[3]).toInstant();
            purchases.computeIfAbsent(userId, k -> new ArrayList<>())
                    .add(new DeliveredPurchase(orderId, storeId, paidAt));
        }
        int sent = 0;
        for (Map.Entry<Long, List<DeliveredPurchase>> e : purchases.entrySet()) {
            try {
                if (processReorder(e.getKey(), e.getValue())) {
                    sent++;
                }
            } catch (Exception ex) {
                log.warn("Reorder processing failed for user {}: {}", e.getKey(), ex.getMessage());
            }
        }
        return sent;
    }

    private record DeliveredPurchase(Long orderId, Long storeId, Instant paidAt) {}

    private boolean processReorder(Long userId, List<DeliveredPurchase> history) {
        if (history.size() < 2) {
            return false;
        }
        DeliveredPurchase last = history.get(history.size() - 1);
        DeliveredPurchase first = history.get(0);
        long spanDays = ChronoUnit.DAYS.between(first.paidAt(), last.paidAt());
        if (spanDays <= 0) {
            return false;
        }
        double avgIntervalDays = (double) spanDays / (history.size() - 1);
        long daysSinceLast = ChronoUnit.DAYS.between(last.paidAt(), Instant.now());
        if (daysSinceLast < avgIntervalDays * reorderIntervalMultiplier
                || daysSinceLast > reorderMaxDays) {
            return false;
        }
        return Boolean.TRUE.equals(requiresNewTx.execute(status -> {
            String dedupeKey = "reorder-" + userId + "-" + last.orderId();
            if (crmTouchRepository.findByDedupeKey(dedupeKey).isPresent()) {
                return false;
            }
            Optional<User> userOpt = userRepository.findById(userId);
            if (userOpt.isEmpty() || !userOpt.get().isActive() || !engagementEligible(userOpt.get())) {
                return false;
            }
            if (!storeAcceptsOrders(last.storeId())) {
                return false;
            }
            crmTouchRepository.save(CrmTouch.of(CrmTouch.KIND_REORDER, dedupeKey, userId,
                    null, last.storeId(),
                    "avg interval " + Math.round(avgIntervalDays) + "d, last order "
                            + last.orderId() + " " + daysSinceLast + "d ago"));
            deliver("REORDER", userId,
                    "Time to reorder?",
                    "You usually order every ~" + Math.round(avgIntervalDays)
                            + " days — your usuals are ready when you are.",
                    null, last.storeId(), Instant.now());
            return true;
        }));
    }

    /** Marketing/retention touches require an explicit opt-in. */
    private boolean engagementEligible(User user) {
        return user.isMarketingConsent() || user.isNotifyPromotions();
    }

    private boolean storeAcceptsOrders(Long storeId) {
        if (storeId == null) {
            return false;
        }
        return storeRepository.findById(storeId)
                .map(Store::isAcceptsOrders)
                .orElse(false);
    }

    /**
     * Sends now, or schedules for the next allowed instant when inside quiet
     * hours (CRM quiet-hours rule — deferred, not dropped).
     */
    private void deliver(String type, Long userId, String title, String body,
                         Long cartId, Long storeId, Instant desiredAt) {
        Instant sendAt = nextAllowedInstant(desiredAt);
        String dataJson = dataJson(cartId, storeId);
        if (sendAt.equals(desiredAt)) {
            notificationService.notifyUser(userId, type, title, body, dataJson);
        } else {
            notificationService.scheduleForUser(userId, type, title, body, dataJson, sendAt);
        }
    }

    private String dataJson(Long cartId, Long storeId) {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            if (cartId != null) data.put("cartId", cartId);
            if (storeId != null) data.put("storeId", storeId);
            return objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            return null;
        }
    }

    /** Next instant at or after {@code desired} outside the quiet window (IST). */
    private Instant nextAllowedInstant(Instant desired) {
        return nextAllowedInstant(desired, quietStart, quietEnd);
    }

    /**
     * Static quiet-hours computation — {@code start == end} disables the
     * window. Overnight windows (start &gt; end) wrap past midnight.
     */
    static Instant nextAllowedInstant(Instant desired, LocalTime quietStart, LocalTime quietEnd) {
        if (quietStart.equals(quietEnd)) {
            return desired;
        }
        ZonedDateTime zdt = desired.atZone(IST);
        LocalTime t = zdt.toLocalTime();
        boolean inQuiet = quietStart.isBefore(quietEnd)
                ? !t.isBefore(quietStart) && t.isBefore(quietEnd)
                : !t.isBefore(quietStart) || t.isBefore(quietEnd);
        if (!inQuiet) {
            return desired;
        }
        ZonedDateTime end = zdt.toLocalDate().atTime(quietEnd).atZone(IST);
        if (!end.toInstant().isAfter(desired)) {
            end = end.plusDays(1);
        }
        return end.toInstant();
    }
}
