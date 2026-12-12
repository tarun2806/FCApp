package com.farmers2customers.cart.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.cart.dto.CartDto;
import com.farmers2customers.cart.dto.CartValidationDto;
import com.farmers2customers.cart.entity.Cart;
import com.farmers2customers.cart.entity.CartItem;
import com.farmers2customers.cart.repository.CartItemRepository;
import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.service.OutletCatalogService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.user.service.AddressService;

/** Cart reads/writes. Prices and availability are always resolved server-side. */
@Service
@Transactional
public class CartService {

    /** Matches Cart.forGuest expiry: guest carts live for 30 days. */
    private static final long GUEST_CART_TTL_SECONDS = 30L * 24 * 3600;

    private final CartRepository cartRepository;
    private final CartItemRepository itemRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final OutletCatalogService outletCatalog;
    private final StoreRepository storeRepository;
    private final AddressService addressService;

    public CartService(CartRepository cartRepository, CartItemRepository itemRepository,
                       ProductRepository productRepository, ProductVariantRepository variantRepository,
                       OutletCatalogService outletCatalog, StoreRepository storeRepository,
                       AddressService addressService) {
        this.cartRepository = cartRepository;
        this.itemRepository = itemRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.outletCatalog = outletCatalog;
        this.storeRepository = storeRepository;
        this.addressService = addressService;
    }

    @Transactional(readOnly = true)
    public Cart requireCart(Long userId) {
        return cartRepository.findByUserId(userId).orElse(null);
    }

    @Transactional(readOnly = true)
    public Cart requireCartGuest(String guestToken) {
        return cartRepository.findByGuestToken(guestToken).orElse(null);
    }

    public Cart getOrCreate(Long userId) {
        return cartRepository.findByUserId(userId)
                .map(this::reactivate)
                .orElseGet(() -> createUserCart(userId));
    }

    public Cart getOrCreateGuest(String guestToken) {
        return cartRepository.findByGuestToken(guestToken)
                .map(this::reactivate)
                .orElseGet(() -> createGuestCart(guestToken));
    }

    /**
     * insertIfAbsent is atomic on uk_carts_user: a concurrent creator turns
     * into a no-op, and the FOR UPDATE re-read (a current read) sees the
     * committed winner even though this tx's repeatable-read snapshot does
     * not. Returns a managed entity attached to this transaction.
     */
    private Cart createUserCart(Long userId) {
        Instant now = Instant.now();
        cartRepository.insertIfAbsent(userId, null, null, now);
        return cartRepository.findByUserIdForUpdate(userId)
                .map(this::reactivate)
                .orElseThrow(() -> new IllegalStateException("Cart insert failed for user " + userId));
    }

    private Cart createGuestCart(String guestToken) {
        Instant now = Instant.now();
        cartRepository.insertIfAbsent(null, guestToken, now.plusSeconds(GUEST_CART_TTL_SECONDS), now);
        return cartRepository.findByGuestTokenForUpdate(guestToken)
                .map(this::reactivate)
                .orElseThrow(() -> new IllegalStateException("Cart insert failed for guest cart"));
    }

    /**
     * carts.user_id is unique — there is exactly one cart row per customer.
     * After checkout the row stays CHECKED_OUT (items already consumed into
     * order snapshots); the next cart interaction turns it back into the
     * customer's fresh ACTIVE cart, keeping its outlet/address context.
     */
    private Cart reactivate(Cart cart) {
        if ("CHECKED_OUT".equals(cart.getStatus())) {
            // Items were consumed into order snapshots at checkout. Drop any
            // rows left by checkouts that predate the fix so they cannot
            // resurrect into a new order; post-fix carts are already empty.
            itemRepository.deleteByCartId(cart.getId());
            cart.setStatus("ACTIVE");
            cartRepository.save(cart);
        } else if (!"ACTIVE".equals(cart.getStatus())) {
            cart.setStatus("ACTIVE");
            cartRepository.save(cart);
        }
        return cart;
    }

    @Transactional(readOnly = true)
    public CartDto toDto(Cart cart) {
        if (cart == null) {
            return emptyDto(null);
        }
        List<CartItem> items = itemRepository.findByCartId(cart.getId());
        List<CartDto.Item> rows = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartItem ci : items) {
            Product p = productRepository.findById(ci.getProductId()).orElse(null);
            ProductVariant v = ci.getVariantId() == null ? null
                    : variantRepository.findById(ci.getVariantId()).orElse(null);
            OutletCatalogService.VariantView view = cart.getStoreId() == null ? null
                    : outletCatalog.viewFor(cart.getStoreId(), ci.getProductId(), ci.getVariantId());
            BigDecimal unitPrice = view == null ? null : view.unitPrice();
            BigDecimal lineTotal = unitPrice == null ? null : unitPrice.multiply(ci.getQuantity());
            if (lineTotal != null) subtotal = subtotal.add(lineTotal);
            rows.add(new CartDto.Item(ci.getVariantId(), ci.getProductId(),
                    p == null ? "Unknown product" : p.getName(),
                    v == null ? null : v.getName(),
                    ci.getQuantity(),
                    view == null ? null : view.unit(),
                    unitPrice, lineTotal,
                    view == null ? "NOT_OFFERED" : view.status(),
                    view == null ? null : view.availableQty(),
                    p == null ? null : p.getSlug(),
                    p == null ? null : outletCatalog.primaryImageUrl(p.getId())));
        }
        String storeName = cart.getStoreId() == null ? null
                : storeRepository.findById(cart.getStoreId()).map(Store::getName).orElse(null);
        return new CartDto(cart.getId(), cart.getStoreId(), storeName, cart.getAddressId(), rows,
                new CartDto.Totals(subtotal, subtotal));
    }

    private CartDto emptyDto(Long cartId) {
        return new CartDto(cartId, null, null, null, List.of(),
                new CartDto.Totals(BigDecimal.ZERO, BigDecimal.ZERO));
    }

    /** Add/update quantity for a variant (qty<=0 removes). Requires store context. */
    public CartDto addItem(Long userId, Long variantId, BigDecimal qty) {
        if (qty == null || qty.signum() < 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "quantity must be >= 0");
        }
        ProductVariant v = variantRepository.findById(variantId)
                .filter(ProductVariant::isActive)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Variant not found"));
        return addItemFor(getOrCreate(userId), v, qty);
    }

    public CartDto addItemGuest(String guestToken, Long variantId, BigDecimal qty) {
        if (qty == null || qty.signum() < 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "quantity must be >= 0");
        }
        ProductVariant v = variantRepository.findById(variantId)
                .filter(ProductVariant::isActive)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Variant not found"));
        return addItemFor(getOrCreateGuest(guestToken), v, qty);
    }

    private CartDto addItemFor(Cart cart, ProductVariant v, BigDecimal qty) {
        Long variantId = v.getId();
        if (qty.signum() == 0) {
            itemRepository.findByCartIdAndProductIdAndVariantId(cart.getId(), v.getProductId(), variantId)
                    .ifPresent(itemRepository::delete);
            return toDto(cart);
        }
        if (cart.getStoreId() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Delivery context not set — call PUT /cart/context first");
        }
        OutletCatalogService.VariantView view = outletCatalog.viewFor(cart.getStoreId(), v.getProductId(), variantId);
        if ("NOT_OFFERED".equals(view.status()) || "INACTIVE".equals(view.status())) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Item is not available at the selected outlet");
        }
        if (view.availableQty() != null && qty.compareTo(view.availableQty()) > 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Requested quantity exceeds available stock (" + view.availableQty() + ")");
        }
        upsertItem(cart.getId(), v.getProductId(), variantId, qty);
        return toDto(cart);
    }

    /**
     * Set-quantity upsert on uk_cart_items. The plain find may miss a row a
     * concurrent request just committed (repeatable-read snapshot); the
     * insert-or-update plus FOR UPDATE re-read makes duplicate adds safe.
     */
    private void upsertItem(Long cartId, Long productId, Long variantId, BigDecimal qty) {
        boolean exists = variantId == null
                ? itemRepository.findByCartIdAndProductIdAndVariantIdIsNull(cartId, productId).isPresent()
                : itemRepository.findByCartIdAndProductIdAndVariantId(cartId, productId, variantId).isPresent();
        if (!exists) {
            itemRepository.insertOrUpdateQuantity(cartId, productId, variantId, qty, Instant.now());
        }
        CartItem item = (variantId == null
                ? itemRepository.findForUpdateByCartIdAndProductIdAndVariantIdIsNull(cartId, productId)
                : itemRepository.findForUpdateByCartIdAndProductIdAndVariantId(cartId, productId, variantId))
                .orElseThrow(() -> new IllegalStateException("Cart item upsert failed"));
        item.setQuantity(qty);
        itemRepository.save(item);
    }

    /**
     * Product-scoped cart line for variantless products. Only SHARED-tracking
     * products without active variants are sellable at product level —
     * PER_VARIANT products must pick a variant first.
     */
    public CartDto addProductItem(Long userId, Long productId, BigDecimal qty) {
        if (qty == null || qty.signum() < 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "quantity must be >= 0");
        }
        Product product = productRepository.findById(productId)
                .filter(Product::isActive)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        boolean hasVariants = variantRepository
                .findByProductIdAndActiveTrueOrderBySortOrderAscIdAsc(productId).stream().findFirst().isPresent();
        if (product.isTrackByVariant() || hasVariants) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "This product requires a variant selection");
        }
        return addProductItemFor(getOrCreate(userId), product, qty);
    }

    public CartDto addProductItemGuest(String guestToken, Long productId, BigDecimal qty) {
        if (qty == null || qty.signum() < 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "quantity must be >= 0");
        }
        Product product = productRepository.findById(productId)
                .filter(Product::isActive)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        boolean hasVariants = variantRepository
                .findByProductIdAndActiveTrueOrderBySortOrderAscIdAsc(productId).stream().findFirst().isPresent();
        if (product.isTrackByVariant() || hasVariants) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "This product requires a variant selection");
        }
        return addProductItemFor(getOrCreateGuest(guestToken), product, qty);
    }

    private CartDto addProductItemFor(Cart cart, Product product, BigDecimal qty) {
        Long productId = product.getId();
        if (qty.signum() == 0) {
            itemRepository.findByCartIdAndProductIdAndVariantIdIsNull(cart.getId(), productId)
                    .ifPresent(itemRepository::delete);
            return toDto(cart);
        }
        if (cart.getStoreId() == null) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Delivery context not set — call PUT /cart/context first");
        }
        OutletCatalogService.VariantView view = outletCatalog.viewFor(cart.getStoreId(), productId, null);
        if ("NOT_OFFERED".equals(view.status()) || "INACTIVE".equals(view.status())) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Item is not available at the selected outlet");
        }
        if (view.availableQty() != null && qty.compareTo(view.availableQty()) > 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Requested quantity exceeds available stock (" + view.availableQty() + ")");
        }
        upsertItem(cart.getId(), productId, null, qty);
        return toDto(cart);
    }

    public CartDto removeProductItem(Long userId, Long productId) {
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        if (cart != null) {
            itemRepository.findByCartIdAndProductIdAndVariantIdIsNull(cart.getId(), productId)
                    .ifPresent(itemRepository::delete);
        }
        return toDto(cart);
    }

    public CartDto removeProductItemGuest(String guestToken, Long productId) {
        Cart cart = cartRepository.findByGuestToken(guestToken).orElse(null);
        if (cart != null) {
            itemRepository.findByCartIdAndProductIdAndVariantIdIsNull(cart.getId(), productId)
                    .ifPresent(itemRepository::delete);
        }
        return toDto(cart);
    }

    public CartDto removeItem(Long userId, Long variantId) {
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        if (cart != null) {
            ProductVariant v = variantRepository.findById(variantId).orElse(null);
            if (v != null) {
                itemRepository.findByCartIdAndProductIdAndVariantId(cart.getId(), v.getProductId(), variantId)
                        .ifPresent(itemRepository::delete);
            }
        }
        return toDto(cart);
    }

    public CartDto removeItemGuest(String guestToken, Long variantId) {
        Cart cart = cartRepository.findByGuestToken(guestToken).orElse(null);
        if (cart != null) {
            ProductVariant v = variantRepository.findById(variantId).orElse(null);
            if (v != null) {
                itemRepository.findByCartIdAndProductIdAndVariantId(cart.getId(), v.getProductId(), variantId)
                        .ifPresent(itemRepository::delete);
            }
        }
        return toDto(cart);
    }

    public CartValidationDto validate(Long userId) {
        return validateFor(cartRepository.findByUserId(userId).orElse(null));
    }

    public CartValidationDto validateGuest(String guestToken) {
        return validateFor(cartRepository.findByGuestToken(guestToken).orElse(null));
    }

    private CartValidationDto validateFor(Cart cart) {
        if (cart == null || cart.getStoreId() == null) {
            return new CartValidationDto(cart != null && !itemRepository.findByCartId(cart.getId()).isEmpty(),
                    cart == null || cart.getStoreId() == null,
                    List.of(new CartValidationDto.Issue(null, "NO_CONTEXT", "Delivery context not set")));
        }
        List<CartValidationDto.Issue> issues = new ArrayList<>();
        for (CartItem ci : itemRepository.findByCartId(cart.getId())) {
            OutletCatalogService.VariantView view =
                    outletCatalog.viewFor(cart.getStoreId(), ci.getProductId(), ci.getVariantId());
            if ("NOT_OFFERED".equals(view.status()) || "INACTIVE".equals(view.status())) {
                issues.add(new CartValidationDto.Issue(ci.getVariantId(), "UNAVAILABLE",
                        "Item no longer available at this outlet"));
            } else if (view.availableQty() != null && ci.getQuantity().compareTo(view.availableQty()) > 0) {
                issues.add(new CartValidationDto.Issue(ci.getVariantId(), "INSUFFICIENT_STOCK",
                        "Only " + view.availableQty() + " available"));
            }
        }
        return new CartValidationDto(issues.isEmpty(), false, issues);
    }

    /**
     * Associate a guest cart with an authenticated user. With no existing user
     * cart the guest cart is adopted outright (keeps outlet context and items);
     * otherwise guest items are merged in — quantities summed and clamped to
     * current outlet stock, unavailable items skipped — and the guest cart is
     * deleted. Idempotent: an unknown/consumed token is a no-op.
     */
    public CartDto mergeGuestCart(Long userId, String guestToken) {
        Cart guest = cartRepository.findByGuestToken(guestToken).orElse(null);
        if (guest == null) {
            return toDto(cartRepository.findByUserId(userId).orElse(null));
        }
        Cart userCart = cartRepository.findByUserId(userId).orElse(null);
        if (userCart == null) {
            guest.setUserId(userId);
            guest.setGuestToken(null);
            guest.setExpiresAt(null);
            return toDto(cartRepository.save(guest));
        }
        reactivate(userCart);
        if (userCart.getStoreId() == null) {
            userCart.setStoreId(guest.getStoreId());
        }
        if (userCart.getAddressId() == null) {
            userCart.setAddressId(guest.getAddressId());
        }
        for (CartItem gi : itemRepository.findByCartId(guest.getId())) {
            CartItem existing = gi.getVariantId() != null
                    ? itemRepository.findByCartIdAndProductIdAndVariantId(
                            userCart.getId(), gi.getProductId(), gi.getVariantId()).orElse(null)
                    : itemRepository.findByCartIdAndProductIdAndVariantIdIsNull(
                            userCart.getId(), gi.getProductId()).orElse(null);
            BigDecimal combined = gi.getQuantity()
                    .add(existing == null ? BigDecimal.ZERO : existing.getQuantity());
            if (userCart.getStoreId() != null) {
                OutletCatalogService.VariantView view = outletCatalog.viewFor(
                        userCart.getStoreId(), gi.getProductId(), gi.getVariantId());
                if ("NOT_OFFERED".equals(view.status()) || "INACTIVE".equals(view.status())) {
                    continue;
                }
                if (view.availableQty() != null && combined.compareTo(view.availableQty()) > 0) {
                    combined = view.availableQty();
                }
            }
            CartItem target = existing != null ? existing
                    : CartItem.of(userCart.getId(), gi.getProductId(), gi.getVariantId(), combined);
            target.setQuantity(combined);
            itemRepository.save(target);
        }
        itemRepository.deleteByCartId(guest.getId());
        cartRepository.delete(guest);
        return toDto(userCart);
    }

    // context + migration live in CartMigrationService (needs discovery + preview)
}
