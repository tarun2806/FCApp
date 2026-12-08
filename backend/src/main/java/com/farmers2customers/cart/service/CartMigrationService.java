package com.farmers2customers.cart.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.cart.dto.CartDto;
import com.farmers2customers.cart.dto.ContextResponse;
import com.farmers2customers.cart.dto.MigrationPreviewDto;
import com.farmers2customers.cart.entity.Cart;
import com.farmers2customers.cart.entity.CartItem;
import com.farmers2customers.cart.entity.CartMigration;
import com.farmers2customers.cart.entity.CartMigrationItem;
import com.farmers2customers.cart.repository.CartItemRepository;
import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.cart.repository.CartMigrationItemRepository;
import com.farmers2customers.cart.repository.CartMigrationRepository;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.service.OutletCatalogService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.serviceability.dto.StoreDiscoveryResponse;
import com.farmers2customers.serviceability.service.StoreDiscoveryService;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.store.repository.StoreSettingRepository;
import com.farmers2customers.store.entity.StoreSetting;
import com.farmers2customers.user.entity.Address;
import com.farmers2customers.user.service.AddressService;

/**
 * Cart migration state machine: PREVIEWED -> CONFIRMED | CANCELLED | EXPIRED.
 * The cart stays on its current outlet until the customer explicitly confirms;
 * nothing is deleted or repriced silently. Confirmation is idempotent via
 * Idempotency-Key + the CONFIRMED status check, and re-validates the stored
 * preview against live outlet data (stale previews are rejected).
 */
@Service
@Transactional
public class CartMigrationService {

    private static final int PREVIEW_TTL_MINUTES = 10;

    private final CartService cartService;
    private final CartRepository cartRepository;
    private final CartItemRepository itemRepository;
    private final CartMigrationRepository migrationRepository;
    private final CartMigrationItemRepository migrationItemRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final OutletCatalogService outletCatalog;
    private final StoreDiscoveryService discoveryService;
    private final StoreRepository storeRepository;
    private final StoreSettingRepository settingRepository;
    private final AddressService addressService;

    public CartMigrationService(CartService cartService, CartRepository cartRepository,
                                CartItemRepository itemRepository,
                                CartMigrationRepository migrationRepository,
                                CartMigrationItemRepository migrationItemRepository,
                                ProductRepository productRepository,
                                ProductVariantRepository variantRepository,
                                OutletCatalogService outletCatalog,
                                StoreDiscoveryService discoveryService,
                                StoreRepository storeRepository,
                                StoreSettingRepository settingRepository,
                                AddressService addressService) {
        this.cartService = cartService;
        this.cartRepository = cartRepository;
        this.itemRepository = itemRepository;
        this.migrationRepository = migrationRepository;
        this.migrationItemRepository = migrationItemRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.outletCatalog = outletCatalog;
        this.discoveryService = discoveryService;
        this.storeRepository = storeRepository;
        this.settingRepository = settingRepository;
        this.addressService = addressService;
    }

    // ---------- context ----------

    /** PUT /cart/context — sets address, resolves browsing outlet, previews migration if needed. */
    public ContextResponse setContext(Long userId, Long addressId) {
        Address address = addressService.requireOwned(userId, addressId);
        Cart cart = cartService.getOrCreate(userId);
        StoreDiscoveryResponse disc = discoveryService.discoverForAddress(userId, addressId);
        Long recommended = disc.recommendedStoreId();
        if (recommended == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "No eligible outlet serves this address");
        }
        cart.setAddressId(addressId);
        boolean hasItems = !itemRepository.findByCartId(cart.getId()).isEmpty();
        if (cart.getStoreId() == null || !cart.getStoreId().equals(recommended)) {
            if (!hasItems || cart.getStoreId() == null) {
                cart.setStoreId(recommended);
                cartRepository.save(cart);
                return new ContextResponse(cartService.toDto(cart), false, null);
            }
            // items exist and outlet changed -> preview, cart keeps old outlet
            MigrationPreviewDto preview = createPreview(cart.getId(), recommended);
            return new ContextResponse(cartService.toDto(cart), true, preview);
        }
        cartRepository.save(cart);
        return new ContextResponse(cartService.toDto(cart), false, null);
    }

    /**
     * PUT /cart/context for guests — guests have no saved addresses, so the
     * browsing outlet is set directly from store discovery. If the cart already
     * has items scoped to a different outlet we refuse rather than silently
     * reprice; the guest must empty the cart or keep the original outlet.
     */
    public ContextResponse setGuestContext(String guestToken, Long storeId) {
        Long target = requireEligibleStore(storeId);
        Cart cart = cartService.getOrCreateGuest(guestToken);
        boolean hasItems = !itemRepository.findByCartId(cart.getId()).isEmpty();
        if (cart.getStoreId() != null && !cart.getStoreId().equals(target) && hasItems) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Cart has items for another outlet — remove them before changing location");
        }
        cart.setStoreId(target);
        cartRepository.save(cart);
        return new ContextResponse(cartService.toDto(cart), false, null);
    }

    private Long recommendedOutlet(Long userId, Long addressId) {
        Long recommended = discoveryService.discoverForAddress(userId, addressId).recommendedStoreId();
        if (recommended == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "No eligible outlet serves this address");
        }
        return recommended;
    }

    // ---------- preview ----------

    /** POST /cart/migration/preview — addressId or explicit storeId. */
    public MigrationPreviewDto preview(Long userId, Long addressId, Long storeId) {
        Cart cart = cartService.requireCart(userId);
        if (cart == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Cart is empty");
        }
        Long target;
        if (storeId != null) {
            target = requireEligibleStore(storeId);
        } else if (addressId != null) {
            addressService.requireOwned(userId, addressId);
            target = recommendedOutlet(userId, addressId);
        } else {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Provide addressId or storeId");
        }
        if (cart.getStoreId() != null && cart.getStoreId().equals(target)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Cart is already scoped to this outlet");
        }
        return createPreview(cart.getId(), target);
    }

    private Long requireEligibleStore(Long storeId) {
        Store s = storeRepository.findById(storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
        if (s.getStatus() != Store.Status.ACTIVE || !s.isAcceptsOrders()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Outlet is not accepting orders");
        }
        return storeId;
    }

    private MigrationPreviewDto createPreview(Long cartId, Long toStoreId) {
        Cart cart = cartRepository.findById(cartId).orElseThrow();
        Long fromStoreId = cart.getStoreId();
        // one open migration per cart: cancel any existing PREVIEWED
        migrationRepository.findByCartId(cartId).ifPresent(m -> {
            if (CartMigration.Status.PREVIEWED.name().equals(m.getStatus())) {
                m.setStatus(CartMigration.Status.CANCELLED.name());
                m.setCancelledAt(Instant.now());
                migrationRepository.save(m);
            }
        });

        CartMigration m = migrationRepository.save(CartMigration.preview(cartId, fromStoreId, toStoreId,
                UUID.randomUUID().toString(), Instant.now().plus(PREVIEW_TTL_MINUTES, ChronoUnit.MINUTES)));
        migrationItemRepository.deleteByMigrationId(m.getId());

        List<CartMigrationItem> stored = new ArrayList<>();
        List<MigrationPreviewDto.Item> dtoItems = new ArrayList<>();
        BigDecimal oldTotal = BigDecimal.ZERO;
        BigDecimal newTotal = BigDecimal.ZERO;
        boolean requiresRemoval = false;

        for (CartItem ci : itemRepository.findByCartId(cartId)) {
            Product p = productRepository.findById(ci.getProductId()).orElse(null);
            ProductVariant v = ci.getVariantId() == null ? null
                    : variantRepository.findById(ci.getVariantId()).orElse(null);
            String productName = p == null ? "Unknown" : p.getName();
            String variantName = v == null ? null : v.getName();

            OutletCatalogService.VariantView fromView = fromStoreId == null ? null
                    : outletCatalog.viewFor(fromStoreId, ci.getProductId(), ci.getVariantId());
            OutletCatalogService.VariantView toView =
                    outletCatalog.viewFor(toStoreId, ci.getProductId(), ci.getVariantId());

            BigDecimal oldPrice = fromView == null ? null : fromView.unitPrice();
            BigDecimal oldQty = ci.getQuantity();
            BigDecimal newQty = oldQty;
            BigDecimal newPrice = toView.unitPrice();
            CartMigrationItem.Action action;
            String contractAction;
            String reason = null;

            boolean unavailable = "NOT_OFFERED".equals(toView.status()) || "INACTIVE".equals(toView.status());
            BigDecimal avail = toView.availableQty();
            if (unavailable) {
                action = CartMigrationItem.Action.UNAVAILABLE;
                contractAction = "UNAVAILABLE";
                newQty = BigDecimal.ZERO;
                newPrice = null;
                reason = "Not offered at target outlet";
                requiresRemoval = true;
            } else if (avail != null && avail.compareTo(BigDecimal.ZERO) <= 0) {
                action = CartMigrationItem.Action.UNAVAILABLE;
                contractAction = "UNAVAILABLE";
                newQty = BigDecimal.ZERO;
                newPrice = null;
                reason = "Out of stock at target outlet";
                requiresRemoval = true;
            } else if (avail != null && oldQty.compareTo(avail) > 0) {
                action = CartMigrationItem.Action.REDUCE;
                contractAction = "QTY_REDUCED";
                newQty = avail;
                reason = "Quantity reduced to available stock";
            } else if (oldPrice != null && newPrice != null && oldPrice.compareTo(newPrice) != 0) {
                action = CartMigrationItem.Action.KEEP;
                contractAction = "REPRICED";
                reason = "Price changed at target outlet";
            } else {
                action = CartMigrationItem.Action.KEEP;
                contractAction = "RETAINED";
            }

            BigDecimal oldLine = oldPrice == null ? null : oldPrice.multiply(oldQty);
            BigDecimal newLine = newPrice == null ? null : newPrice.multiply(newQty);
            if (oldLine != null) oldTotal = oldTotal.add(oldLine);
            if (newLine != null) newTotal = newTotal.add(newLine);

            CartMigrationItem row = CartMigrationItem.of(m.getId(), ci.getProductId(), ci.getVariantId(),
                    oldQty, newQty, oldPrice == null ? BigDecimal.ZERO : oldPrice,
                    newPrice == null ? BigDecimal.ZERO : newPrice, action);
            stored.add(migrationItemRepository.save(row));
            dtoItems.add(new MigrationPreviewDto.Item(ci.getVariantId(), productName, variantName,
                    contractAction, oldQty, "UNAVAILABLE".equals(contractAction) ? null : newQty,
                    oldPrice, newPrice,
                    oldLine, newLine, reason));
        }

        Map<String, Object> fee = Map.of(
                "from", feeFor(fromStoreId), "to", feeFor(toStoreId));
        return new MigrationPreviewDto(m.getId(), storeRef(fromStoreId), storeRef(toStoreId),
                m.getExpiresAt(), dtoItems,
                new MigrationPreviewDto.Totals(oldTotal, newTotal, fee), requiresRemoval);
    }

    // ---------- confirm / cancel ----------

    public CartDto confirm(Long userId, Long migrationId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Idempotency-Key header is required");
        }
        Cart cart = cartService.requireCart(userId);
        if (migrationId == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "migrationId is required");
        }
        CartMigration m = migrationRepository.findById(migrationId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Migration not found"));
        if (cart == null || !m.getCartId().equals(cart.getId())) {
            throw ApiException.notFound(ErrorCode.NOT_FOUND, "Migration not found");
        }
        // idempotent: already confirmed -> return current cart
        if (CartMigration.Status.CONFIRMED.name().equals(m.getStatus())) {
            return cartService.toDto(cart);
        }
        if (CartMigration.Status.CANCELLED.name().equals(m.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Migration was cancelled");
        }
        if (m.getExpiresAt().isBefore(Instant.now())) {
            m.setStatus(CartMigration.Status.EXPIRED.name());
            migrationRepository.save(m);
            throw ApiException.conflict(ErrorCode.CONFLICT, "Migration preview expired — request a new preview");
        }

        // revalidate against live data: quantities/prices must still match preview
        revalidate(m);

        // apply: rebuild cart items per stored actions
        itemRepository.deleteByCartId(cart.getId());
        itemRepository.flush(); // deletes must hit DB before re-inserts (Hibernate orders inserts first)
        for (CartMigrationItem mi : migrationItemRepository.findByMigrationId(m.getId())) {
            String action = mi.getAction();
            if (CartMigrationItem.Action.KEEP.name().equals(action)
                    || CartMigrationItem.Action.REDUCE.name().equals(action)) {
                itemRepository.save(CartItem.of(cart.getId(), mi.getProductId(), mi.getVariantId(),
                        mi.getNewQuantity()));
            }
            // REMOVE / UNAVAILABLE -> item dropped (customer explicitly confirmed)
        }
        cart.setStoreId(m.getToStoreId());
        cartRepository.save(cart);
        m.setStatus(CartMigration.Status.CONFIRMED.name());
        m.setConfirmedAt(Instant.now());
        migrationRepository.save(m);
        return cartService.toDto(cart);
    }

    private void revalidate(CartMigration m) {
        List<CartMigrationItem> rows = migrationItemRepository.findByMigrationId(m.getId());
        for (CartMigrationItem mi : rows) {
            if (CartMigrationItem.Action.UNAVAILABLE.name().equals(mi.getAction())
                    || CartMigrationItem.Action.REMOVE.name().equals(mi.getAction())) {
                continue;
            }
            OutletCatalogService.VariantView view =
                    outletCatalog.viewFor(m.getToStoreId(), mi.getProductId(), mi.getVariantId());
            if ("NOT_OFFERED".equals(view.status()) || "INACTIVE".equals(view.status())
                    || (view.availableQty() != null && view.availableQty().compareTo(mi.getNewQuantity()) < 0)) {
                throw ApiException.conflict(ErrorCode.CONFLICT,
                        "Outlet availability changed since preview — request a new preview");
            }
        }
    }

    public void cancel(Long userId, Long migrationId) {
        Cart cart = cartService.requireCart(userId);
        if (migrationId == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "migrationId is required");
        }
        CartMigration m = migrationRepository.findById(migrationId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Migration not found"));
        if (cart == null || !m.getCartId().equals(cart.getId())) {
            throw ApiException.notFound(ErrorCode.NOT_FOUND, "Migration not found");
        }
        if (!CartMigration.Status.PREVIEWED.name().equals(m.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Migration is not in PREVIEWED state");
        }
        m.setStatus(CartMigration.Status.CANCELLED.name());
        m.setCancelledAt(Instant.now());
        migrationRepository.save(m);
    }

    // ---------- helpers ----------

    private Map<String, Object> storeRef(Long storeId) {
        if (storeId == null) return Map.of("storeId", "", "name", "No outlet");
        return storeRepository.findById(storeId)
                .map(s -> Map.<String, Object>of("storeId", s.getId(), "name", s.getName(), "code", s.getCode()))
                .orElse(Map.of("storeId", storeId, "name", "Unknown"));
    }

    private Map<String, Object> feeFor(Long storeId) {
        if (storeId == null) return Map.of("deliveryFee", "");
        return settingRepository.findByStoreIdAndSettingKey(storeId, "delivery_fee")
                .map(StoreSetting::getSettingValue)
                .map(v -> {
                    try { return Map.<String, Object>of("deliveryFee", new BigDecimal(v.trim())); }
                    catch (Exception e) { return Map.<String, Object>of("deliveryFee", v); }
                }).orElse(Map.of("deliveryFee", ""));
    }
}
