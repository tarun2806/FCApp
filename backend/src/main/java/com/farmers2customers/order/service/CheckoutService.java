package com.farmers2customers.order.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.cart.dto.CartDto;
import com.farmers2customers.cart.entity.Cart;
import com.farmers2customers.cart.entity.CartItem;
import com.farmers2customers.cart.repository.CartItemRepository;
import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.cart.service.CartService;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.entity.TaxClass;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.repository.TaxClassRepository;
import com.farmers2customers.catalog.service.OutletCatalogService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.order.dto.CheckoutQuoteDto;
import com.farmers2customers.order.dto.OrderPlacedDto;
import com.farmers2customers.order.entity.Coupon;
import com.farmers2customers.order.entity.CouponRedemption;
import com.farmers2customers.order.entity.Order;
import com.farmers2customers.order.entity.OrderItem;
import com.farmers2customers.order.entity.OrderStatusHistory;
import com.farmers2customers.order.entity.Payment;
import com.farmers2customers.order.repository.CouponRedemptionRepository;
import com.farmers2customers.order.repository.CouponRepository;
import com.farmers2customers.order.repository.OrderItemRepository;
import com.farmers2customers.order.repository.OrderRepository;
import com.farmers2customers.order.repository.OrderStatusHistoryRepository;
import com.farmers2customers.order.repository.PaymentRepository;
import com.farmers2customers.store.entity.DeliverySlot;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.store.repository.DeliverySlotRepository;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.user.entity.Address;
import com.farmers2customers.user.service.AddressService;

import tools.jackson.databind.ObjectMapper;

/**
 * Checkout quote + transactional order placement.
 *
 * place() runs in one transaction: revalidates the cart against live outlet
 * data, snapshots prices/names/tax, creates order + items + history, reserves
 * stock per line (conditional atomic UPDATE — oversell impossible), writes the
 * payment row, and marks the cart CHECKED_OUT. Any failure rolls everything
 * back, including the order row.
 */
@Service
@Transactional
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final int RESERVATION_TTL_MINUTES = 120;
    /** Order statuses that no longer consume delivery-slot capacity (DEL-30). */
    private static final java.util.Set<String> SLOT_TERMINAL_STATUSES =
            java.util.Set.of("DELIVERED", "CANCELLED", "FAILED");

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final CartService cartService;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final TaxClassRepository taxClassRepository;
    private final OutletCatalogService outletCatalog;
    private final StoreRepository storeRepository;
    private final StoreSettingRepository settingRepository;
    private final DeliverySlotRepository slotRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final PaymentRepository paymentRepository;
    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final InventoryService inventoryService;
    private final AddressService addressService;
    private final com.farmers2customers.payment.service.PaymentService paymentService;
    private final ObjectMapper objectMapper;
    private final com.farmers2customers.common.event.DomainEvents domainEvents;
    private final com.farmers2customers.store.service.StoreManagementService storeManagementService;
    private final com.farmers2customers.serviceability.service.StoreDiscoveryService storeDiscoveryService;
    private final com.farmers2customers.serviceability.service.ServiceabilityExceptionService serviceabilityExceptionService;
    private final OrderOperationsService orderOperationsService;
    private final boolean onlinePaymentsEnabled;
    private final org.springframework.transaction.support.TransactionTemplate txTemplate;

    public CheckoutService(CartRepository cartRepository, CartItemRepository cartItemRepository,
                           CartService cartService, ProductRepository productRepository,
                           ProductVariantRepository variantRepository, TaxClassRepository taxClassRepository,
                           OutletCatalogService outletCatalog, StoreRepository storeRepository,
                           StoreSettingRepository settingRepository, DeliverySlotRepository slotRepository,
                           OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                           OrderStatusHistoryRepository historyRepository, PaymentRepository paymentRepository,
                           CouponRepository couponRepository, CouponRedemptionRepository redemptionRepository,
                           InventoryService inventoryService, AddressService addressService,
                           com.farmers2customers.payment.service.PaymentService paymentService,
                           ObjectMapper objectMapper,
                           com.farmers2customers.common.event.DomainEvents domainEvents,
                           com.farmers2customers.store.service.StoreManagementService storeManagementService,
                           com.farmers2customers.serviceability.service.StoreDiscoveryService storeDiscoveryService,
                           com.farmers2customers.serviceability.service.ServiceabilityExceptionService serviceabilityExceptionService,
                           OrderOperationsService orderOperationsService,
                           org.springframework.transaction.PlatformTransactionManager transactionManager,
                           @Value("${f2c.payments.online-enabled:false}") boolean onlinePaymentsEnabled) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.cartService = cartService;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.taxClassRepository = taxClassRepository;
        this.outletCatalog = outletCatalog;
        this.storeRepository = storeRepository;
        this.settingRepository = settingRepository;
        this.slotRepository = slotRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.paymentRepository = paymentRepository;
        this.couponRepository = couponRepository;
        this.redemptionRepository = redemptionRepository;
        this.inventoryService = inventoryService;
        this.addressService = addressService;
        this.paymentService = paymentService;
        this.objectMapper = objectMapper;
        this.domainEvents = domainEvents;
        this.storeManagementService = storeManagementService;
        this.storeDiscoveryService = storeDiscoveryService;
        this.serviceabilityExceptionService = serviceabilityExceptionService;
        this.orderOperationsService = orderOperationsService;
        this.onlinePaymentsEnabled = onlinePaymentsEnabled;
        this.txTemplate = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
    }

    // ---------- shared pricing ----------

    private record PricedLine(CartItem cartItem, Product product, ProductVariant variant,
                              BigDecimal qty, BigDecimal unitPrice, BigDecimal lineTotal,
                              BigDecimal taxRate, BigDecimal taxAmount, String status) {}

    private record QuoteComputation(List<PricedLine> lines, BigDecimal subtotal, BigDecimal taxTotal,
                                    BigDecimal discount, BigDecimal deliveryFee, BigDecimal grandTotal,
                                    Coupon coupon, List<String> issues) {}

    private QuoteComputation compute(Long userId, String couponCode, Long slotId) {
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        List<String> issues = new ArrayList<>();
        if (cart == null || cart.getStoreId() == null) {
            issues.add("Delivery context not set");
            return new QuoteComputation(List.of(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, null, issues);
        }
        List<CartItem> items = cartItemRepository.findByCartId(cart.getId());
        if (items.isEmpty()) {
            issues.add("Cart is empty");
            return new QuoteComputation(List.of(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, null, issues);
        }
        Long storeId = cart.getStoreId();
        // Authoritative order-acceptance gate: a cart bound to a paused/closed
        // outlet must not produce a quote or order, regardless of catalogue state.
        storeRepository.findById(storeId).ifPresent(store -> {
            if (store.getStatus() != com.farmers2customers.store.entity.Store.Status.ACTIVE
                    || !store.isAcceptsOrders()) {
                issues.add("Selected outlet is not accepting orders");
            } else if (Boolean.FALSE.equals(storeManagementService.openNow(storeId))) {
                issues.add("Selected outlet is currently closed");
            }
        });
        List<PricedLine> lines = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        for (CartItem ci : items) {
            Product p = productRepository.findById(ci.getProductId()).orElse(null);
            ProductVariant v = ci.getVariantId() == null ? null
                    : variantRepository.findById(ci.getVariantId()).orElse(null);
            OutletCatalogService.VariantView view =
                    outletCatalog.viewFor(storeId, ci.getProductId(), ci.getVariantId());
            if ("NOT_OFFERED".equals(view.status()) || "INACTIVE".equals(view.status())) {
                issues.add("Item no longer available at this outlet: " + ci.getProductId());
                continue;
            }
            if (view.availableQty() != null && ci.getQuantity().compareTo(view.availableQty()) > 0) {
                issues.add("Insufficient stock for item " + ci.getProductId()
                        + " (available " + view.availableQty() + ")");
                continue;
            }
            if (view.unitPrice() == null) {
                issues.add("No price configured for item " + ci.getProductId());
                continue;
            }
            BigDecimal lineTotal = view.unitPrice().multiply(ci.getQuantity())
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal rate = taxRateFor(p);
            BigDecimal tax = lineTotal.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            lines.add(new PricedLine(ci, p, v, ci.getQuantity(), view.unitPrice(), lineTotal, rate, tax,
                    view.status()));
            subtotal = subtotal.add(lineTotal);
            taxTotal = taxTotal.add(tax);
        }
        if (!issues.isEmpty()) {
            return new QuoteComputation(lines, subtotal, taxTotal, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, null, issues);
        }

        BigDecimal fee = settingDecimal(storeId, "delivery_fee");
        BigDecimal discount = BigDecimal.ZERO;
        Coupon coupon = null;
        if (couponCode != null && !couponCode.isBlank()) {
            coupon = couponRepository.findByCodeIgnoreCase(couponCode.trim()).orElse(null);
            String err = couponError(coupon, storeId, userId, subtotal);
            if (err != null) {
                issues.add(err);
            } else if ("FREE_DELIVERY".equals(coupon.getDiscountType())) {
                discount = fee.min(subtotal.add(fee).add(taxTotal));
            } else {
                discount = couponDiscount(coupon, subtotal).min(subtotal);
            }
        }
        BigDecimal minOrder = settingDecimal(storeId, "min_order_value");
        if (minOrder.signum() > 0 && subtotal.compareTo(minOrder) < 0) {
            issues.add("Order below minimum order value " + minOrder);
        }
        if (slotId != null) {
            DeliverySlot slot = slotRepository.findById(slotId).orElse(null);
            if (slot == null || !slot.getStoreId().equals(storeId) || !slot.isActive()) {
                issues.add("Selected delivery slot is not available at this outlet");
            } else if (slot.getCapacity() != null) {
                // DEL-30: per-slot daily volume cap — non-terminal orders
                // already booked into this slot count against capacity.
                long booked = orderRepository.countByStoreIdAndDeliverySlotIdAndStatusNotIn(
                        storeId, slot.getId(), SLOT_TERMINAL_STATUSES);
                if (booked >= slot.getCapacity()) {
                    issues.add("Selected delivery slot is fully booked");
                }
            }
        }
        BigDecimal grand = subtotal.add(fee).add(taxTotal).subtract(discount).max(BigDecimal.ZERO);
        return new QuoteComputation(lines, subtotal, taxTotal, discount, fee, grand, coupon, issues);
    }

    private BigDecimal taxRateFor(Product p) {
        if (p == null || p.getTaxClassId() == null) return BigDecimal.ZERO;
        return taxClassRepository.findById(p.getTaxClassId())
                .filter(TaxClass::isActive).map(TaxClass::getRate).orElse(BigDecimal.ZERO);
    }

    private BigDecimal settingDecimal(Long storeId, String key) {
        return settingRepository.findByStoreIdAndSettingKey(storeId, key)
                .map(StoreSetting::getSettingValue)
                .map(v -> {
                    try { return new BigDecimal(v.trim()); }
                    catch (Exception e) { return BigDecimal.ZERO; }
                }).orElse(BigDecimal.ZERO);
    }

    private BigDecimal settingDecimalOrNull(Long storeId, String key) {
        var s = settingRepository.findByStoreIdAndSettingKey(storeId, key);
        if (s.isEmpty()) return null;
        try { return new BigDecimal(s.get().getSettingValue().trim()); }
        catch (Exception e) { return null; }
    }

    private String couponError(Coupon c, Long storeId, Long userId, BigDecimal subtotal) {
        if (c == null) return "Coupon not found";
        if (!c.isActive()) return "Coupon is not active";
        Instant now = Instant.now();
        if (c.getStartsAt() != null && now.isBefore(c.getStartsAt())) return "Coupon not yet valid";
        if (c.getEndsAt() != null && now.isAfter(c.getEndsAt())) return "Coupon expired";
        if (c.getStoreId() != null && !c.getStoreId().equals(storeId)) return "Coupon not valid at this outlet";
        if (c.getMinOrderValue() != null && subtotal.compareTo(c.getMinOrderValue()) < 0) {
            return "Order below coupon minimum " + c.getMinOrderValue();
        }
        if (c.getUsageLimit() != null
                && redemptionRepository.countByCouponId(c.getId()) >= c.getUsageLimit()) {
            return "Coupon usage limit reached";
        }
        if (c.getPerUserLimit() != null
                && redemptionRepository.countByCouponIdAndUserId(c.getId(), userId) >= c.getPerUserLimit()) {
            return "Coupon per-user limit reached";
        }
        return null;
    }

    private BigDecimal couponDiscount(Coupon c, BigDecimal subtotal) {
        BigDecimal raw = "PERCENT".equals(c.getDiscountType())
                ? subtotal.multiply(c.getDiscountValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : c.getDiscountValue();
        if (c.getMaxDiscount() != null) raw = raw.min(c.getMaxDiscount());
        return raw.min(subtotal);
    }

    // ---------- quote ----------

    public CheckoutQuoteDto quote(Long userId, com.farmers2customers.order.dto.CheckoutRequestDto req) {
        validateRequest(req);
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        Long storeId = cart == null ? null : cart.getStoreId();
        QuoteComputation q = compute(userId, req.couponCode(), req.slotId());
        if (storeId != null && req.addressId() != null) {
            boolean serviceable = storeDiscoveryService.discoverForAddress(userId, req.addressId())
                    .outlets().stream().anyMatch(o -> o.storeId().equals(storeId));
            if (!serviceable) {
                q.issues().add("Selected address is not serviceable by this outlet");
            }
        }
        Store store = storeId == null ? null : storeRepository.findById(storeId).orElse(null);

        List<CheckoutQuoteDto.Item> items = q.lines().stream().map(l ->
                new CheckoutQuoteDto.Item(l.cartItem().getVariantId(), l.cartItem().getProductId(),
                        l.product() == null ? "Unknown" : l.product().getName(),
                        l.variant() == null ? null : l.variant().getName(),
                        l.qty(), l.variant() != null && l.variant().getUnit() != null
                                ? l.variant().getUnit()
                                : l.product() == null ? null : l.product().getBaseUnit(),
                        l.unitPrice(), l.lineTotal(), l.taxAmount(), l.status())).toList();

        boolean couponValid = req.couponCode() != null && !req.couponCode().isBlank()
                && q.coupon() != null && q.issues().stream().noneMatch(i -> i.startsWith("Coupon"))
                && q.issues().stream().noneMatch(i -> i.contains("coupon"));
        Integer eta = storeId == null ? null : settingRepository
                .findByStoreIdAndSettingKey(storeId, "eta_minutes")
                .map(s -> {
                    try { return Integer.parseInt(s.getSettingValue().trim()); }
                    catch (Exception e) { return null; }
                }).orElse(null);
        Map<String, Object> slotInfo = null;
        if (req.slotId() != null) {
            slotInfo = slotRepository.findById(req.slotId())
                    .map(s -> Map.<String, Object>of("slotId", s.getId(), "slotName", s.getSlotName(),
                            "startTime", s.getStartTime().toString(), "endTime", s.getEndTime().toString()))
                    .orElse(null);
        }
        List<String> methods = new ArrayList<>();
        methods.add("COD");
        if (onlinePaymentsEnabled) methods.add("ONLINE");
        BigDecimal minOrder = storeId == null ? null : settingDecimalOrNull(storeId, "min_order_value");
        return new CheckoutQuoteDto(storeId, store == null ? null : store.getName(), items,
                q.subtotal(), q.discount(), q.deliveryFee(), q.taxTotal(), q.grandTotal(),
                req.couponCode() == null ? null : new CheckoutQuoteDto.CouponInfo(req.couponCode(), couponValid),
                new CheckoutQuoteDto.DeliveryInfo(
                        req.deliveryMode() == null ? "ON_DEMAND" : req.deliveryMode(), eta, slotInfo),
                methods, minOrder, q.issues().isEmpty(), q.issues());
    }

    private void validateRequest(com.farmers2customers.order.dto.CheckoutRequestDto req) {
        if (req == null || req.addressId() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "addressId is required");
        }
        if (req.paymentMethod() == null
                || (!"ONLINE".equals(req.paymentMethod()) && !"COD".equals(req.paymentMethod()))) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "paymentMethod must be ONLINE or COD");
        }
        if (req.deliveryMode() != null && !"ON_DEMAND".equals(req.deliveryMode())
                && !"SCHEDULED".equals(req.deliveryMode())) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "deliveryMode must be ON_DEMAND or SCHEDULED");
        }
        if ("SCHEDULED".equals(req.deliveryMode()) && req.slotId() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "slotId is required for SCHEDULED delivery");
        }
    }

    // ---------- place ----------

    /**
     * Idempotent replay lookup used when a concurrent place() loses the
     * unique-key race on orders.idempotency_key — returns the winner's order.
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public OrderPlacedDto replay(Long userId, String idempotencyKey) {
        Order o = orderRepository.findByIdempotencyKey(idempotencyKey)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Order not found"));
        if (!o.getUserId().equals(userId)) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Idempotency key already used");
        }
        ensureGatewayInit(o);
        return placedDto(o);
    }

    private record Placement(Order order, Payment payment) {}

    /**
     * Orchestrates checkout without holding a transaction across the external
     * gateway call (SEC-04). The database section runs in one transaction via
     * {@link #txTemplate}; the Razorpay order creation happens AFTER commit in
     * {@code PaymentService#initializeGatewayOrder}'s own transaction, so
     * provider latency/failures cannot hold inventory locks or the order TX.
     * A failed init leaves the payment INITIATED without a provider order id —
     * recoverable via idempotent replay or the reconciliation sweep.
     */
    @org.springframework.transaction.annotation.Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public OrderPlacedDto place(Long userId, com.farmers2customers.order.dto.CheckoutRequestDto req,
                                String idempotencyKey) {
        validateRequest(req);
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Idempotency-Key header is required");
        }
        // idempotent replay — also retries a failed gateway init so a client
        // retry with the same key converges to a payable order.
        var existing = orderRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Order o = existing.get();
            if (!o.getUserId().equals(userId)) {
                throw ApiException.conflict(ErrorCode.CONFLICT, "Idempotency key already used");
            }
            ensureGatewayInit(o);
            return placedDto(o);
        }
        if ("ONLINE".equals(req.paymentMethod()) && !onlinePaymentsEnabled) {
            throw ApiException.unavailable(ErrorCode.SERVICE_UNAVAILABLE,
                    "Online payments are not configured yet — choose COD");
        }
        Placement pl = txTemplate.execute(status -> placeInTransaction(userId, req, idempotencyKey));
        // ORD-01: alert the serving outlet's staff. Post-commit and failure-
        // isolated — an alerting problem must never fail a placed order.
        try {
            orderOperationsService.alertNewOrderPlaced(pl.order());
        } catch (Exception e) {
            log.warn("Outlet new-order alert failed for order {}: {}", pl.order().getId(), e.getMessage());
        }
        ensureGatewayInit(pl.order());
        return placedDto(pl.order());
    }

    /** Retries provider-order creation for an ONLINE payment still missing one. */
    private void ensureGatewayInit(Order order) {
        paymentRepository.findFirstByOrderIdOrderByIdDesc(order.getId()).ifPresent(p -> {
            if ("ONLINE".equals(p.getMethod()) && p.getProviderOrderId() == null
                    && ("INITIATED".equals(p.getStatus()) || "AUTHORIZED".equals(p.getStatus()))) {
                paymentService.initializeGatewayOrder(p.getId());
            }
        });
    }

    private Placement placeInTransaction(Long userId,
                                          com.farmers2customers.order.dto.CheckoutRequestDto req,
                                          String idempotencyKey) {
        Address address = addressService.requireOwned(userId, req.addressId());
        // getOrCreate lazily reactivates a CHECKED_OUT cart left by a previous
        // order, so a returning customer always gets a usable cart.
        Cart cart = cartService.getOrCreate(userId);
        if (cart.getStoreId() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Delivery context not set");
        }
        if (!"ACTIVE".equals(cart.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Cart is not active (status: " + cart.getStatus() + ")");
        }
        // Authoritative operating-status gate under a row lock: SELECT ... FOR
        // UPDATE waits for any in-flight admin status change and holds the row
        // until commit, so an OFFLINE transition cannot slip between the check
        // and order creation. compute() repeats the check on the quote path.
        Store lockedStore = storeRepository.findWithLockById(cart.getStoreId()).orElse(null);
        if (lockedStore == null || lockedStore.getStatus() != Store.Status.ACTIVE
                || !lockedStore.isAcceptsOrders()) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Selected outlet is not accepting orders");
        }
        boolean addressServiceable = storeDiscoveryService.discoverForAddress(userId, address.getId())
                .outlets().stream().anyMatch(o -> o.storeId().equals(cart.getStoreId()));
        if (!addressServiceable) {
            // ORD-08: capture the dispute for ops triage (deduped per
            // user+address+store) before rejecting the checkout.
            serviceabilityExceptionService.record(userId, address.getId(), cart.getStoreId());
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Selected address is not serviceable by this outlet");
        }
        QuoteComputation q = compute(userId, req.couponCode(), req.slotId());
        if (!q.issues().isEmpty()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Checkout not eligible: " + String.join("; ", q.issues()));
        }
        if (q.lines().isEmpty()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Cart is empty");
        }

        // Serialize coupon redemptions: the usage-limit check inside compute()
        // ran on an unlocked read, so concurrent checkouts could both pass it.
        // This row lock is held until commit, making the re-check authoritative.
        if (q.coupon() != null) {
            Coupon locked = couponRepository.findWithLockByCodeIgnoreCase(q.coupon().getCode())
                    .orElseThrow(() -> ApiException.conflict(ErrorCode.CONFLICT,
                            "Coupon is no longer available"));
            Instant now = Instant.now();
            if (!locked.isActive()
                    || (locked.getStartsAt() != null && now.isBefore(locked.getStartsAt()))
                    || (locked.getEndsAt() != null && now.isAfter(locked.getEndsAt()))) {
                throw ApiException.conflict(ErrorCode.CONFLICT, "Coupon is no longer valid");
            }
            // Locking reads: count queries would use the TX's REPEATABLE READ
            // snapshot (established before the coupon lock) and miss redemptions
            // committed by the checkout we just waited behind.
            if (locked.getUsageLimit() != null
                    && redemptionRepository.findIdsForUpdateByCouponId(locked.getId()).size()
                            >= locked.getUsageLimit()) {
                throw ApiException.conflict(ErrorCode.CONFLICT, "Coupon usage limit reached");
            }
            if (locked.getPerUserLimit() != null
                    && redemptionRepository.findIdsForUpdateByCouponIdAndUserId(locked.getId(), userId).size()
                            >= locked.getPerUserLimit()) {
                throw ApiException.conflict(ErrorCode.CONFLICT, "Coupon per-user limit reached");
            }
        }

        Order order = Order.placed(userId, cart.getStoreId(), idempotencyKey);
        // transient placeholder (<=30 chars, replaced with F2C-... before commit)
        order.setOrderNumber("PENDING-" + java.util.UUID.randomUUID().toString().replace("-", "")
                .substring(0, 21));
        order.setAddressSnapshot(addressJson(address));
        order.setContactName(address.getContactName());
        order.setContactPhone(address.getContactPhone());
        order.setSubtotal(q.subtotal());
        order.setDiscountAmount(q.discount());
        order.setDeliveryFee(q.deliveryFee());
        order.setTaxAmount(q.taxTotal());
        order.setTotalAmount(q.grandTotal());
        order.setCouponId(q.coupon() == null ? null : q.coupon().getId());
        order.setCustomerNote(req.customerNote());
        if (req.slotId() != null) {
            order.setDeliverySlotId(req.slotId());
            DeliverySlot slot = slotRepository.findById(req.slotId()).orElseThrow();
            order.setScheduledFor(scheduledInstant(slot));
        }
        order = orderRepository.save(order);
        order.setOrderNumber(orderNumber(order.getId()));
        orderRepository.save(order);
        historyRepository.save(OrderStatusHistory.of(order.getId(), null,
                Order.Status.PLACED.name(), userId, null));

        for (PricedLine l : q.lines()) {
            orderItemRepository.save(OrderItem.snapshot(order.getId(), l.cartItem().getProductId(),
                    l.cartItem().getVariantId(),
                    l.product() == null ? "Unknown" : l.product().getName(),
                    l.variant() == null ? null : l.variant().getName(),
                    l.product() == null ? "UNKNOWN" : l.product().getSku(),
                    l.unitPrice(), l.qty(), l.lineTotal(), l.taxRate(), l.taxAmount()));
        }

        Payment.Method method = "ONLINE".equals(req.paymentMethod())
                ? Payment.Method.ONLINE : Payment.Method.COD;
        String provider = method == Payment.Method.COD ? "COD" : "RAZORPAY";
        Payment payment = paymentRepository.save(Payment.of(order.getId(), provider, method, q.grandTotal(),
                idempotencyKey + ":payment"));
        // SEC-04: the provider call is deliberately NOT here — it runs after
        // this transaction commits (see place()/ensureGatewayInit), so gateway
        // latency never extends the inventory-locking critical section. A
        // failure leaves an INITIATED payment that replay/reconciliation retry.

        // transactional stock reservation — failure rolls back the whole order
        for (PricedLine l : q.lines()) {
            inventoryService.reserve(order.getStoreId(), l.cartItem().getProductId(),
                    l.cartItem().getVariantId(), l.qty(), InventoryService.REF_ORDER,
                    order.getId(), RESERVATION_TTL_MINUTES);
        }

        if (q.coupon() != null) {
            redemptionRepository.save(CouponRedemption.of(q.coupon().getId(), userId,
                    order.getId(), q.discount()));
        }
        // Order items are independent snapshots, so the cart's line items are
        // consumed by this order. Clear them and mark the cart CHECKED_OUT; the
        // customer's next cart interaction lazily reactivates it as a fresh
        // ACTIVE cart (see CartService#getOrCreate). All of this is in the same
        // transaction — any failure above rolls back order, items, reservations
        // and this cart update together.
        cartItemRepository.deleteByCartId(cart.getId());
        cart.setStatus("CHECKED_OUT");
        cartRepository.save(cart);
        // Delivered post-commit by TransactionalEmailListener; skipped for
        // customers without a verified email. Published once — idempotent
        // replays return earlier and never reach this point.
        domainEvents.emit(new com.farmers2customers.common.event.OrderPlacedEvent(
                userId, order.getOrderNumber(), order.getTotalAmount(), order.getCurrency()),
                "ORDER", order.getOrderNumber());
        return new Placement(order, payment);
    }

    private String orderNumber(Long id) {
        int year = java.time.Year.now(IST).getValue();
        return String.format("F2C-%d-%06d", year, id);
    }

    private Instant scheduledInstant(DeliverySlot slot) {
        LocalDate d = LocalDate.now(IST);
        return d.atTime(slot.getStartTime() == null ? LocalTime.of(8, 0) : slot.getStartTime())
                .atZone(IST).toInstant();
    }

    private String addressJson(Address a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("addressId", a.getId());
        m.put("label", a.getLabel());
        m.put("contactName", a.getContactName());
        m.put("contactPhone", a.getContactPhone());
        m.put("line1", a.getLine1());
        m.put("line2", a.getLine2());
        m.put("landmark", a.getLandmark());
        m.put("city", a.getCity());
        m.put("state", a.getState());
        m.put("pincode", a.getPincode());
        m.put("latitude", a.getLatitude());
        m.put("longitude", a.getLongitude());
        try {
            return objectMapper.writeValueAsString(m);
        } catch (Exception e) {
            return "{}";
        }
    }

    private OrderPlacedDto placedDto(Order o) {
        Payment p = paymentRepository.findFirstByOrderIdOrderByIdDesc(o.getId()).orElse(null);
        OrderPlacedDto.PaymentInfo pi = p == null ? null
                : new OrderPlacedDto.PaymentInfo(p.getProviderOrderId(), p.getAmount(), p.getCurrency(),
                        paymentService.razorpayKeyId());
        return new OrderPlacedDto(o.getOrderNumber(), o.getStatus(), pi);
    }

    @Transactional(readOnly = true)
    public CartDto cartDto(Long userId) {
        return cartService.toDto(cartRepository.findByUserId(userId).orElse(null));
    }
}
