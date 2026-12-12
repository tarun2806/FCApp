package com.farmers2customers.cart.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.cart.dto.WishlistItemDto;
import com.farmers2customers.cart.entity.Wishlist;
import com.farmers2customers.cart.entity.WishlistItem;
import com.farmers2customers.cart.repository.WishlistItemRepository;
import com.farmers2customers.cart.repository.WishlistRepository;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.service.OutletCatalogService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

/** Per-user wishlists. Duplicate product entries are prevented by the unique key + check. */
@Service
@Transactional
public class WishlistService {

    private final WishlistRepository wishlistRepository;
    private final WishlistItemRepository itemRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final OutletCatalogService outletCatalog;

    public WishlistService(WishlistRepository wishlistRepository, WishlistItemRepository itemRepository,
                           ProductRepository productRepository, ProductVariantRepository variantRepository,
                           OutletCatalogService outletCatalog) {
        this.wishlistRepository = wishlistRepository;
        this.itemRepository = itemRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.outletCatalog = outletCatalog;
    }

    private Wishlist defaultWishlist(Long userId) {
        return wishlistRepository.findByUserId(userId)
                .orElseGet(() -> {
                    // Atomic on uk_wishlists_user; the FOR UPDATE re-read is a
                    // current read, so it sees a concurrently committed row.
                    wishlistRepository.insertIfAbsent(userId, java.time.Instant.now());
                    return wishlistRepository.findByUserIdForUpdate(userId)
                            .orElseThrow(() -> new IllegalStateException("Wishlist insert failed"));
                });
    }

    @Transactional(readOnly = true)
    public List<WishlistItem> items(Long userId) {
        Optional<Wishlist> w = wishlistRepository.findByUserId(userId);
        return w.map(x -> itemRepository.findByWishlistId(x.getId())).orElse(List.of());
    }

    @Transactional(readOnly = true)
    public List<WishlistItemDto> enrichedItems(Long userId, Long storeId) {
        List<WishlistItem> rows = items(userId);
        if (rows.isEmpty()) return List.of();
        List<Long> productIds = rows.stream().map(WishlistItem::getProductId).distinct().toList();
        Map<Long, Product> products = new java.util.HashMap<>();
        productRepository.findAllById(productIds).forEach(p -> products.put(p.getId(), p));

        return rows.stream().map(item -> {
            Product p = products.get(item.getProductId());
            if (p == null) {
                return new WishlistItemDto(item.getId(), item.getWishlistId(), item.getProductId(),
                        null, null, null, null, item.getVariantId(), null, null,
                        null, null, "INACTIVE", BigDecimal.ZERO, item.getCreatedAt());
            }
            String imageUrl = outletCatalog.primaryImageUrl(p.getId());
            Long itemVariantId = item.getVariantId();
            Long variantId = itemVariantId;
            String variantName = null;
            String unit = p.getBaseUnit();
            BigDecimal unitPrice = null;
            BigDecimal mrp = null;
            String status = p.isActive() ? "IN_STOCK" : "INACTIVE";
            BigDecimal availQty = null;

            if (storeId != null) {
                List<OutletCatalogService.VariantView> views = outletCatalog.variantViews(storeId, p);
                OutletCatalogService.VariantView match = views.stream()
                        .filter(v -> itemVariantId != null && itemVariantId.equals(v.variantId()))
                        .findFirst()
                        .orElse(views.isEmpty() ? null : views.get(0));
                if (match != null) {
                    variantId = match.variantId() != null ? match.variantId() : variantId;
                    variantName = match.name();
                    unit = match.unit() != null ? match.unit() : unit;
                    unitPrice = match.unitPrice();
                    mrp = match.mrp();
                    status = match.status();
                    availQty = match.availableQty();
                } else {
                    status = "NOT_OFFERED";
                }
            } else if (variantId != null) {
                ProductVariant v = variantRepository.findById(variantId).orElse(null);
                if (v != null) {
                    variantName = v.getName();
                    if (v.getUnit() != null) unit = v.getUnit();
                }
            }
            return new WishlistItemDto(
                    item.getId(), item.getWishlistId(), p.getId(), p.getSlug(), p.getName(), p.getNameKn(),
                    imageUrl, variantId, variantName, unit, unitPrice, mrp, status, availQty, item.getCreatedAt());
        }).toList();
    }

    public WishlistItem add(Long userId, Long productId) {
        Product p = productRepository.findById(productId)
                .filter(Product::isActive)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        Wishlist w = defaultWishlist(userId);
        // contract adds by productId; pick first active variant if present, else null
        Long variantId = variantRepository.findByProductIdOrderBySortOrderAscIdAsc(p.getId()).stream()
                .filter(ProductVariant::isActive).findFirst().map(ProductVariant::getId).orElse(null);
        Long wid = w.getId();
        boolean exists = itemRepository
                .findByWishlistIdAndProductIdAndVariantId(wid, productId, variantId).isPresent();
        if (!exists) {
            itemRepository.insertIfAbsent(wid, productId, variantId, java.time.Instant.now());
        }
        return (variantId == null
                ? itemRepository.findForUpdateByWishlistIdAndProductIdAndVariantIdIsNull(wid, productId)
                : itemRepository.findForUpdateByWishlistIdAndProductIdAndVariantId(wid, productId, variantId))
                .orElseThrow(() -> new IllegalStateException("Wishlist item insert failed"));
    }

    public void remove(Long userId, Long productId) {
        Optional<Wishlist> w = wishlistRepository.findByUserId(userId);
        if (w.isEmpty()) return;
        // remove all wishlist rows for this product across variants
        itemRepository.findByWishlistId(w.get().getId()).stream()
                .filter(i -> i.getProductId().equals(productId))
                .forEach(itemRepository::delete);
    }
}
