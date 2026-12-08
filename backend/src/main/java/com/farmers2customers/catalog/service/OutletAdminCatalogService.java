package com.farmers2customers.catalog.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.catalog.dto.AdminOutletProductDto;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.entity.StoreProduct;
import com.farmers2customers.catalog.entity.StoreProductPrice;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.catalog.repository.StoreProductPriceRepository;
import com.farmers2customers.catalog.repository.StoreProductRepository;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.store.repository.StoreRepository;

/** Outlet-scoped catalogue administration: offering, pricing, inventory reads. */
@Service
@Transactional(readOnly = true)
public class OutletAdminCatalogService {

    private final StoreRepository storeRepository;
    private final StoreProductRepository storeProductRepository;
    private final StoreProductPriceRepository priceRepository;
    private final StoreInventoryRepository inventoryRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;

    public OutletAdminCatalogService(StoreRepository storeRepository,
                                     StoreProductRepository storeProductRepository,
                                     StoreProductPriceRepository priceRepository,
                                     StoreInventoryRepository inventoryRepository,
                                     ProductRepository productRepository,
                                     ProductVariantRepository variantRepository) {
        this.storeRepository = storeRepository;
        this.storeProductRepository = storeProductRepository;
        this.priceRepository = priceRepository;
        this.inventoryRepository = inventoryRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
    }

    public Page<AdminOutletProductDto> outletProducts(Long storeId, Pageable pageable) {
        requireStore(storeId);
        List<StoreProduct> rows = storeProductRepository.findByStoreId(storeId);
        // group by product
        Map<Long, List<StoreProduct>> byProduct = new HashMap<>();
        rows.forEach(sp -> byProduct.computeIfAbsent(sp.getProductId(), k -> new ArrayList<>()).add(sp));
        List<AdminOutletProductDto> dtos = new ArrayList<>();
        for (Map.Entry<Long, List<StoreProduct>> e : byProduct.entrySet()) {
            Product p = productRepository.findById(e.getKey()).orElse(null);
            if (p == null) continue;
            List<AdminOutletProductDto.VariantStock> variants = e.getValue().stream()
                    .map(sp -> variantStock(storeId, p, sp.getVariantId()))
                    .toList();
            StoreProduct first = e.getValue().get(0);
            dtos.add(new AdminOutletProductDto(p.getId(), p.getSku(), p.getSlug(), p.getName(), p.getNameKn(),
                    p.getCategoryId(), p.isActive(), first.isOffered(),
                    deriveStatus(p.isActive(), first, variants), variants));
        }
        dtos.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        int from = (int) Math.min(pageable.getOffset(), dtos.size());
        int to = Math.min(from + pageable.getPageSize(), dtos.size());
        return new org.springframework.data.domain.PageImpl<>(dtos.subList(from, to), pageable, dtos.size());
    }

    @Transactional
    public StoreProduct setAvailability(Long storeId, Long productId, boolean available) {
        requireStore(storeId);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        StoreProduct sp = storeProductRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, productId, null)
                .orElseGet(() -> StoreProduct.of(storeId, productId, null));
        sp.setOffered(available);
        sp.setAvailabilityStatus(available ? "IN_STOCK" : "NOT_OFFERED");
        StoreProduct saved = storeProductRepository.save(sp);

        // Offer state is tracked per variant whenever variants exist. Stock,
        // however, is pooled (variantId NULL, product base units) for SHARED
        // products and per-variant for PER_VARIANT products — ensure the right
        // inventory rows exist so stock can be adjusted via the inventory API.
        List<Long> variantIds = variantRepository
                .findByProductIdOrderBySortOrderAscIdAsc(productId).stream()
                .filter(ProductVariant::isActive).map(ProductVariant::getId).toList();
        if (variantIds.isEmpty()) {
            ensureInventory(storeId, productId, null);
        } else {
            for (Long vid : variantIds) {
                StoreProduct vp = storeProductRepository
                        .findByStoreIdAndProductIdAndVariantId(storeId, productId, vid)
                        .orElseGet(() -> StoreProduct.of(storeId, productId, vid));
                vp.setOffered(available);
                vp.setAvailabilityStatus(available ? "IN_STOCK" : "NOT_OFFERED");
                storeProductRepository.save(vp);
                if (product.isTrackByVariant()) {
                    ensureInventory(storeId, productId, vid);
                }
            }
            if (!product.isTrackByVariant()) {
                ensureInventory(storeId, productId, null);
            }
        }
        return saved;
    }

    private void ensureInventory(Long storeId, Long productId, Long variantId) {
        inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId)
                .orElseGet(() -> inventoryRepository.save(
                        StoreInventory.of(storeId, productId, variantId)));
    }

    @Transactional
    public StoreProductPrice setPrice(Long storeId, Long variantId, BigDecimal sellingPrice, BigDecimal mrp) {
        return setPrice(storeId, variantId, sellingPrice, mrp, null, null);
    }

    @Transactional
    public StoreProductPrice setPrice(Long storeId, Long variantId, BigDecimal sellingPrice, BigDecimal mrp,
                                      BigDecimal costPrice, BigDecimal competitorPrice) {
        return setPrice(storeId, variantId, sellingPrice, mrp, costPrice, competitorPrice, false);
    }

    @Transactional
    public StoreProductPrice setPrice(Long storeId, Long variantId, BigDecimal sellingPrice, BigDecimal mrp,
                                      BigDecimal costPrice, BigDecimal competitorPrice, boolean provisional) {
        requireStore(storeId);
        validatePrices(sellingPrice, mrp, costPrice, competitorPrice);
        ProductVariant v = variantRepository.findById(variantId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Variant not found"));
        return savePrice(storeId, v.getProductId(), variantId, sellingPrice, mrp, costPrice, competitorPrice, provisional);
    }

    /** Product-level (variantId NULL) price for SHARED/non-variant-tracked products. */
    @Transactional
    public StoreProductPrice setProductPrice(Long storeId, Long productId, BigDecimal sellingPrice, BigDecimal mrp) {
        return setProductPrice(storeId, productId, sellingPrice, mrp, null, null);
    }

    /** Product-level (variantId NULL) price for SHARED/non-variant-tracked products. */
    @Transactional
    public StoreProductPrice setProductPrice(Long storeId, Long productId, BigDecimal sellingPrice, BigDecimal mrp,
                                             BigDecimal costPrice, BigDecimal competitorPrice) {
        return setProductPrice(storeId, productId, sellingPrice, mrp, costPrice, competitorPrice, false);
    }

    /** Product-level (variantId NULL) price for SHARED/non-variant-tracked products. */
    @Transactional
    public StoreProductPrice setProductPrice(Long storeId, Long productId, BigDecimal sellingPrice, BigDecimal mrp,
                                             BigDecimal costPrice, BigDecimal competitorPrice, boolean provisional) {
        requireStore(storeId);
        validatePrices(sellingPrice, mrp, costPrice, competitorPrice);
        productRepository.findById(productId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        return savePrice(storeId, productId, null, sellingPrice, mrp, costPrice, competitorPrice, provisional);
    }

    private void validatePrices(BigDecimal sellingPrice, BigDecimal mrp,
                                BigDecimal costPrice, BigDecimal competitorPrice) {
        if (sellingPrice == null || sellingPrice.signum() < 0) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "sellingPrice must be >= 0");
        }
        for (BigDecimal v : new BigDecimal[]{mrp, costPrice, competitorPrice}) {
            if (v != null && v.signum() < 0) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "price fields must be >= 0");
            }
        }
    }

    private StoreProductPrice savePrice(Long storeId, Long productId, Long variantId,
                                        BigDecimal sellingPrice, BigDecimal mrp,
                                        BigDecimal costPrice, BigDecimal competitorPrice) {
        return savePrice(storeId, productId, variantId, sellingPrice, mrp, costPrice, competitorPrice, false);
    }

    private StoreProductPrice savePrice(Long storeId, Long productId, Long variantId,
                                        BigDecimal sellingPrice, BigDecimal mrp,
                                        BigDecimal costPrice, BigDecimal competitorPrice, boolean provisional) {
        LocalDate today = LocalDate.now();
        // close any currently-effective open-ended row for this scope
        priceRepository.findEffective(storeId, productId, variantId, today).stream()
                .filter(p -> p.getEffectiveTo() == null)
                .findFirst()
                .ifPresent(old -> {
                    if (old.getEffectiveFrom().equals(today)) {
                        // Same-day reprice: the old row never covered a distinct
                        // past period — ending it "yesterday" would violate
                        // chk_spp_dates. Remove it; the new row supersedes it.
                        priceRepository.delete(old);
                    } else {
                        // effective-dated history: close the open row in place
                        // (a detached copy would leave the original open-ended
                        // and create a duplicate effective_from tie).
                        old.close(today.minusDays(1));
                    }
                });
        StoreProductPrice row = StoreProductPrice.of(storeId, productId, variantId,
                sellingPrice, mrp, costPrice, competitorPrice, today, null);
        row.setProvisional(provisional);
        return priceRepository.save(row);
    }

    public Page<StoreInventory> inventory(Long storeId, boolean lowStockOnly, Pageable pageable) {
        requireStore(storeId);
        return lowStockOnly ? inventoryRepository.findLowStock(storeId, pageable)
                : inventoryRepository.findByStore(storeId, pageable);
    }

    private AdminOutletProductDto.VariantStock variantStock(Long storeId, Product p, Long variantId) {
        ProductVariant v = variantId == null ? null : variantRepository.findById(variantId).orElse(null);
        StoreProductPrice price = priceRepository
                .findEffective(storeId, p.getId(), variantId, LocalDate.now()).stream().findFirst().orElse(null);
        Optional<StoreInventory> inv = inventoryRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, p.getId(), variantId);
        String status = deriveVariantStatus(p.isActive(), v, inv);
        return new AdminOutletProductDto.VariantStock(variantId, v == null ? p.getSku() : v.getSku(),
                v == null ? null : v.getName(), v == null ? p.getBaseUnit() : v.getUnit(),
                price == null ? null : price.getPrice(), price == null ? null : price.getCompareAt(),
                price == null ? null : price.getCostPrice(), price == null ? null : price.getCompetitorPrice(),
                price != null && price.isProvisional(),
                price == null ? null : price.getUpdatedAt(),
                inv.map(StoreInventory::getQuantityOnHand).orElse(null),
                inv.map(StoreInventory::getQuantityReserved).orElse(null),
                inv.map(StoreInventory::available).orElse(null),
                inv.map(StoreInventory::getLowStockThreshold).orElse(null),
                status, inv.map(StoreInventory::getUpdatedAt).orElse(null));
    }

    private String deriveStatus(boolean productActive, StoreProduct sp,
                                List<AdminOutletProductDto.VariantStock> variants) {
        if (!productActive) return "INACTIVE";
        if (!sp.isOffered()) return "NOT_OFFERED";
        if (variants.stream().anyMatch(v -> "IN_STOCK".equals(v.availabilityStatus())
                || "LOW_STOCK".equals(v.availabilityStatus()))) {
            return sp.getAvailabilityStatus() != null && !sp.getAvailabilityStatus().equals("IN_STOCK")
                    && !sp.getAvailabilityStatus().equals("LOW_STOCK")
                    ? sp.getAvailabilityStatus() : "IN_STOCK";
        }
        if (variants.stream().anyMatch(v -> "OUT_OF_STOCK".equals(v.availabilityStatus()))) return "OUT_OF_STOCK";
        return "INACTIVE";
    }

    private String deriveVariantStatus(boolean productActive, ProductVariant v,
                                       Optional<StoreInventory> inv) {
        if (!productActive || (v != null && !v.isActive())) return "INACTIVE";
        if (inv.isEmpty()) return "OUT_OF_STOCK";
        BigDecimal avail = inv.get().available();
        if (avail.compareTo(BigDecimal.ZERO) <= 0) return "OUT_OF_STOCK";
        if (avail.compareTo(inv.get().getLowStockThreshold()) <= 0) return "LOW_STOCK";
        return "IN_STOCK";
    }

    private void requireStore(Long storeId) {
        storeRepository.findById(storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
    }
}
