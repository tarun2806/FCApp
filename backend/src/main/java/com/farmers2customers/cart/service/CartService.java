package com.farmers2customers.cart.service;

import java.math.BigDecimal;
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

    public Cart getOrCreate(Long userId) {
        return cartRepository.findByUserId(userId)
                .map(this::reactivate)
                .orElseGet(() -> cartRepository.save(Cart.forUser(userId)));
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
                    view == null ? null : view.availableQty()));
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
        Cart cart = getOrCreate(userId);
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
        CartItem item = itemRepository
                .findByCartIdAndProductIdAndVariantId(cart.getId(), v.getProductId(), variantId)
                .orElseGet(() -> CartItem.of(cart.getId(), v.getProductId(), variantId, qty));
        item.setQuantity(qty);
        itemRepository.save(item);
        return toDto(cart);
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
        Cart cart = getOrCreate(userId);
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
        CartItem item = itemRepository
                .findByCartIdAndProductIdAndVariantIdIsNull(cart.getId(), productId)
                .orElseGet(() -> CartItem.of(cart.getId(), productId, null, qty));
        item.setQuantity(qty);
        itemRepository.save(item);
        return toDto(cart);
    }

    public CartDto removeProductItem(Long userId, Long productId) {
        Cart cart = requireCartOrEmpty(userId);
        if (cart != null) {
            itemRepository.findByCartIdAndProductIdAndVariantIdIsNull(cart.getId(), productId)
                    .ifPresent(itemRepository::delete);
        }
        return toDto(cart);
    }

    public CartDto removeItem(Long userId, Long variantId) {
        Cart cart = requireCartOrEmpty(userId);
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
        Cart cart = requireCart(userId);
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

    private Cart requireCartOrEmpty(Long userId) {
        return cartRepository.findByUserId(userId).orElse(null);
    }

    // context + migration live in CartMigrationService (needs discovery + preview)
}
