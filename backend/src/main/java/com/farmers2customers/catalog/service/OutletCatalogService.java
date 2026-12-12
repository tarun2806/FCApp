package com.farmers2customers.catalog.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.catalog.dto.AvailabilityEntryDto;
import com.farmers2customers.catalog.dto.CategoryDto;
import com.farmers2customers.catalog.dto.OutletProductDto;
import com.farmers2customers.catalog.dto.ProductDetailDto;
import com.farmers2customers.catalog.entity.Category;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductImage;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.catalog.entity.StoreProduct;
import com.farmers2customers.catalog.entity.StoreProductPrice;
import com.farmers2customers.catalog.repository.CategoryRepository;
import com.farmers2customers.catalog.repository.ProductImageRepository;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.catalog.repository.StoreProductPriceRepository;
import com.farmers2customers.catalog.repository.StoreProductRepository;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;

/**
 * Resolves outlet-scoped availability, pricing and stock for catalogue reads.
 * Status derivation (never fabricated):
 *  - product/variant inactive or no store_products row offered=false -> NOT_OFFERED/INACTIVE
 *  - offered but no inventory row -> OUT_OF_STOCK
 *  - available qty <= 0 -> OUT_OF_STOCK; <= low_stock_threshold -> LOW_STOCK; else IN_STOCK
 */
@Service
@Transactional(readOnly = true)
public class OutletCatalogService {

    private final StoreRepository storeRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final CategoryRepository categoryRepository;
    private final StoreProductRepository storeProductRepository;
    private final StoreProductPriceRepository priceRepository;
    private final StoreInventoryRepository inventoryRepository;
    private final ObjectMapper objectMapper;

    public OutletCatalogService(StoreRepository storeRepository, ProductRepository productRepository,
                                ProductVariantRepository variantRepository, ProductImageRepository imageRepository,
                                CategoryRepository categoryRepository, StoreProductRepository storeProductRepository,
                                StoreProductPriceRepository priceRepository, StoreInventoryRepository inventoryRepository,
                                ObjectMapper objectMapper) {
        this.storeRepository = storeRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.categoryRepository = categoryRepository;
        this.storeProductRepository = storeProductRepository;
        this.priceRepository = priceRepository;
        this.inventoryRepository = inventoryRepository;
        this.objectMapper = objectMapper;
    }

    public record VariantView(Long variantId, String name, String unit, String status,
                              BigDecimal availableQty, BigDecimal unitPrice, BigDecimal mrp) {}

    /** All availability states for one product's variants at an outlet. */
    public List<VariantView> variantViews(Long storeId, Product product) {
        List<ProductVariant> variants = variantRepository
                .findByProductIdOrderBySortOrderAscIdAsc(product.getId()).stream()
                .filter(ProductVariant::isActive).toList();
        if (variants.isEmpty()) {
            if (product.isTrackByVariant()) {
                // PER_VARIANT product with no variants has nothing sellable
                return List.of();
            }
            // SHARED product without variants sells by the product base unit
            // from the shared (variantId NULL) stock pool.
            return List.of(buildView(storeId, product.getId(), null, product.getBaseUnit()));
        }
        return variants.stream()
                .map(v -> buildView(storeId, product.getId(), v.getId(), v.getUnit() != null ? v.getUnit() : product.getBaseUnit()))
                .toList();
    }

    private VariantView buildView(Long storeId, Long productId, Long variantId, String unit) {
        String status;
        BigDecimal qty = null;
        Product p = productRepository.findById(productId).orElseThrow();
        ProductVariant v = variantId == null ? null : variantRepository.findById(variantId).orElse(null);
        boolean entityActive = p.isActive() && (v == null || v.isActive());

        StoreProduct sp = storeProductRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId).orElse(null);
        if (sp == null && variantId != null && !p.isTrackByVariant()) {
            // SHARED products may only carry a product-level offer row
            sp = storeProductRepository
                    .findByStoreIdAndProductIdAndVariantId(storeId, productId, null).orElse(null);
        }

        if (!entityActive) {
            status = "INACTIVE";
        } else if (sp == null || !sp.isOffered()) {
            status = "NOT_OFFERED";
        } else if ("INACTIVE".equals(sp.getAvailabilityStatus())) {
            status = "INACTIVE";
        } else {
            // SHARED products draw from the variantId NULL pool measured in the
            // product base unit; each variant consumes baseUnitQuantity pool
            // units per sale, so availability is reported in sale units.
            boolean pooled = variantId != null && v != null && !p.isTrackByVariant();
            Long invVariantId = pooled ? null : variantId;
            Optional<StoreInventory> inv = inventoryRepository
                    .findByStoreIdAndProductIdAndVariantId(storeId, productId, invVariantId);
            if (inv.isEmpty()) {
                status = "OUT_OF_STOCK";
                qty = BigDecimal.ZERO;
            } else {
                BigDecimal poolAvail = inv.get().available();
                BigDecimal avail = poolAvail;
                if (pooled) {
                    BigDecimal per = v.getBaseUnitQuantity() != null
                            && v.getBaseUnitQuantity().signum() > 0
                            ? v.getBaseUnitQuantity() : BigDecimal.ONE;
                    avail = poolAvail.divide(per, 0, java.math.RoundingMode.FLOOR);
                }
                qty = avail;
                if (poolAvail.compareTo(BigDecimal.ZERO) <= 0 || avail.compareTo(BigDecimal.ZERO) <= 0) {
                    status = "OUT_OF_STOCK";
                } else if (poolAvail.compareTo(inv.get().getLowStockThreshold()) <= 0) {
                    status = "LOW_STOCK";
                } else {
                    status = "IN_STOCK";
                }
            }
        }

        StoreProductPrice price = priceRepository
                .findEffective(storeId, productId, variantId, LocalDate.now()).stream().findFirst().orElse(null);
        BigDecimal unitPrice = price == null ? null : price.getPrice();
        BigDecimal mrp = price == null ? null : price.getCompareAt();
        return new VariantView(variantId, v == null ? null : v.getName(), unit, status, qty, unitPrice, mrp);
    }

    private static String scopeKey(Long productId, Long variantId) {
        return productId + ":" + (variantId == null ? "-" : variantId);
    }

    /** Same derivation as {@link #variantViews} but against pre-fetched maps. */
    private List<VariantView> batchedVariantViews(Product p, List<ProductVariant> activeVariants,
            Map<String, StoreProduct> offerMap, Map<String, StoreInventory> invMap,
            Map<String, StoreProductPrice> priceMap) {
        if (activeVariants.isEmpty()) {
            if (p.isTrackByVariant()) {
                return List.of();
            }
            return List.of(batchedView(p, null, null, offerMap, invMap, priceMap));
        }
        return activeVariants.stream()
                .map(v -> batchedView(p, v, v.getId(), offerMap, invMap, priceMap))
                .toList();
    }

    /** Same derivation as {@link #buildView} but against pre-fetched maps. */
    private VariantView batchedView(Product p, ProductVariant v, Long variantId,
            Map<String, StoreProduct> offerMap, Map<String, StoreInventory> invMap,
            Map<String, StoreProductPrice> priceMap) {
        String status;
        BigDecimal qty = null;
        boolean entityActive = p.isActive() && (v == null || v.isActive());

        StoreProduct sp = offerMap.get(scopeKey(p.getId(), variantId));
        if (sp == null && variantId != null && !p.isTrackByVariant()) {
            sp = offerMap.get(scopeKey(p.getId(), null));
        }

        if (!entityActive) {
            status = "INACTIVE";
        } else if (sp == null || !sp.isOffered()) {
            status = "NOT_OFFERED";
        } else if ("INACTIVE".equals(sp.getAvailabilityStatus())) {
            status = "INACTIVE";
        } else {
            boolean pooled = variantId != null && v != null && !p.isTrackByVariant();
            Long invVariantId = pooled ? null : variantId;
            StoreInventory inv = invMap.get(scopeKey(p.getId(), invVariantId));
            if (inv == null) {
                status = "OUT_OF_STOCK";
                qty = BigDecimal.ZERO;
            } else {
                BigDecimal poolAvail = inv.available();
                BigDecimal avail = poolAvail;
                if (pooled) {
                    BigDecimal per = v.getBaseUnitQuantity() != null
                            && v.getBaseUnitQuantity().signum() > 0
                            ? v.getBaseUnitQuantity() : BigDecimal.ONE;
                    avail = poolAvail.divide(per, 0, java.math.RoundingMode.FLOOR);
                }
                qty = avail;
                if (poolAvail.compareTo(BigDecimal.ZERO) <= 0 || avail.compareTo(BigDecimal.ZERO) <= 0) {
                    status = "OUT_OF_STOCK";
                } else if (poolAvail.compareTo(inv.getLowStockThreshold()) <= 0) {
                    status = "LOW_STOCK";
                } else {
                    status = "IN_STOCK";
                }
            }
        }

        StoreProductPrice price = priceMap.get(scopeKey(p.getId(), variantId));
        BigDecimal unitPrice = price == null ? null : price.getPrice();
        BigDecimal mrp = price == null ? null : price.getCompareAt();
        return new VariantView(variantId, v == null ? null : v.getName(),
                v != null && v.getUnit() != null ? v.getUnit() : p.getBaseUnit(),
                status, qty, unitPrice, mrp);
    }

    /** Single-variant availability/price view for cart and migration logic. */
    public VariantView viewFor(Long storeId, Long productId, Long variantId) {
        ProductVariant v = variantId == null ? null : variantRepository.findById(variantId).orElse(null);
        String unit = v != null && v.getUnit() != null ? v.getUnit()
                : productRepository.findById(productId).map(Product::getBaseUnit).orElse(null);
        return buildView(storeId, productId, variantId, unit);
    }

    public Map<Long, List<VariantView>> viewsForProducts(Long storeId, List<Product> products) {
        Map<Long, List<VariantView>> out = new HashMap<>();
        for (Product p : products) {
            out.put(p.getId(), variantViews(storeId, p));
        }
        return out;
    }

    public List<AvailabilityEntryDto> availability(Long storeId, List<Long> variantIds) {
        // variantIds refer to product_variants.id; resolve products then build views
        List<ProductVariant> variants = variantRepository.findAllById(variantIds);
        Map<Long, Product> products = new HashMap<>();
        variants.forEach(v -> products.put(v.getProductId(),
                productRepository.findById(v.getProductId()).orElseThrow()));
        List<AvailabilityEntryDto> out = new java.util.ArrayList<>();
        for (ProductVariant v : variants) {
            VariantView view = buildView(storeId, v.getProductId(), v.getId(), null);
            out.add(new AvailabilityEntryDto(v.getId(), view.status(), view.availableQty(), view.unitPrice()));
        }
        return out;
    }

    public OutletProductDto toOutletProduct(Product p, List<VariantView> views, String imageUrl) {
        List<OutletProductDto.VariantAvailability> vs = views.stream()
                .map(v -> new OutletProductDto.VariantAvailability(v.variantId(), v.name(), v.unit(),
                        v.unitPrice(), v.mrp(), v.status(), v.availableQty()))
                .toList();
        return new OutletProductDto(p.getId(), p.getSlug(), p.getName(), p.getNameKn(), p.getCategoryId(), imageUrl, vs,
                p.getBadgeText(), p.getBrand(), p.getProductType(), p.isFeatured());
    }

    /**
     * Outlet catalogue with all assigned products (including unavailable),
     * filtered and paginated. Catalogue sizes per outlet are bounded; filters
     * are applied in memory after loading the store's product set.
     */
    public org.springframework.data.domain.Page<OutletProductDto> outletProducts(
            Long storeId, Long categoryId, String q, String availability,
            BigDecimal minPrice, BigDecimal maxPrice, String sort,
            org.springframework.data.domain.Pageable pageable) {
        requireStore(storeId);
        List<StoreProduct> offered = storeProductRepository.findByStoreId(storeId);
        List<Long> productIds = offered.stream().map(StoreProduct::getProductId).distinct().toList();
        List<Product> products = productRepository.findAllById(productIds);

        // Batch-load everything variantViews needs — the per-product path issues
        // ~6 queries per variant and does not scale past a few hundred SKUs.
        LocalDate today = LocalDate.now();
        Map<Long, List<ProductVariant>> variantsByProduct = new HashMap<>();
        for (ProductVariant v : variantRepository.findByProductIdIn(productIds)) {
            if (v.isActive()) {
                variantsByProduct.computeIfAbsent(v.getProductId(), k -> new java.util.ArrayList<>()).add(v);
            }
        }
        variantsByProduct.values().forEach(l -> l.sort(
                Comparator.comparing(ProductVariant::getSortOrder).thenComparing(ProductVariant::getId)));

        Map<String, StoreProduct> offerMap = new HashMap<>();
        for (StoreProduct sp : offered) {
            offerMap.put(scopeKey(sp.getProductId(), sp.getVariantId()), sp);
        }
        Map<String, StoreInventory> invMap = new HashMap<>();
        for (StoreInventory inv : inventoryRepository.findByStoreId(storeId)) {
            invMap.put(scopeKey(inv.getProductId(), inv.getVariantId()), inv);
        }
        Map<String, StoreProductPrice> priceMap = new HashMap<>();
        for (StoreProductPrice pr : priceRepository.findAllEffectiveForStore(storeId, today)) {
            priceMap.putIfAbsent(scopeKey(pr.getProductId(), pr.getVariantId()), pr);
        }
        Map<Long, String> imageMap = new HashMap<>();
        imageRepository.findByProductIdIn(productIds).stream()
                .sorted(Comparator.comparing(ProductImage::getSortOrder).thenComparing(ProductImage::getId))
                .forEach(i -> imageMap.putIfAbsent(i.getProductId(), i.getImageUrl()));

        Map<Long, List<VariantView>> views = new HashMap<>();
        for (Product p : products) {
            views.put(p.getId(), batchedVariantViews(p,
                    variantsByProduct.getOrDefault(p.getId(), List.of()),
                    offerMap, invMap, priceMap));
        }
        String query = q == null ? null : q.trim().toLowerCase();
        // A parent category aggregates products filed under its subcategories.
        java.util.Set<Long> categoryScope = categoryId == null ? null : descendantCategoryIds(categoryId);

        List<OutletProductDto> rows = new java.util.ArrayList<>();
        for (Product p : products) {
            if (categoryScope != null && !categoryScope.contains(p.getCategoryId())) continue;
            if (query != null && !p.getName().toLowerCase().contains(query)
                    && (p.getNameKn() == null || !p.getNameKn().toLowerCase().contains(query))
                    && (p.getSku() == null || !p.getSku().toLowerCase().contains(query))) continue;
            List<VariantView> vs = views.getOrDefault(p.getId(), List.of());
            if (availability != null && vs.stream().noneMatch(v -> availability.equals(v.status()))) continue;
            BigDecimal min = vs.stream().map(VariantView::unitPrice).filter(java.util.Objects::nonNull)
                    .min(BigDecimal::compareTo).orElse(null);
            BigDecimal max = vs.stream().map(VariantView::unitPrice).filter(java.util.Objects::nonNull)
                    .max(BigDecimal::compareTo).orElse(null);
            if (minPrice != null && (min == null || min.compareTo(minPrice) < 0)) continue;
            if (maxPrice != null && (max == null || max.compareTo(maxPrice) > 0)) continue;
            rows.add(toOutletProduct(p, vs, imageMap.get(p.getId())));
        }
        rows.sort(comparatorFor(sort));
        int from = (int) Math.min(pageable.getOffset(), rows.size());
        int to = Math.min(from + pageable.getPageSize(), rows.size());
        return new org.springframework.data.domain.PageImpl<>(rows.subList(from, to), pageable, rows.size());
    }

    /** Category id plus all descendant (sub)category ids. */
    private java.util.Set<Long> descendantCategoryIds(Long rootId) {
        java.util.Set<Long> ids = new java.util.HashSet<>();
        ids.add(rootId);
        Map<Long, List<Long>> children = new HashMap<>();
        for (Category c : categoryRepository.findAllByOrderBySortOrderAscNameAsc()) {
            if (c.getParentId() != null) {
                children.computeIfAbsent(c.getParentId(), k -> new java.util.ArrayList<>()).add(c.getId());
            }
        }
        java.util.ArrayDeque<Long> queue = new java.util.ArrayDeque<>(List.of(rootId));
        while (!queue.isEmpty()) {
            for (Long child : children.getOrDefault(queue.poll(), List.of())) {
                if (ids.add(child)) queue.add(child);
            }
        }
        return ids;
    }

    private java.util.Comparator<OutletProductDto> comparatorFor(String sort) {
        String field = "name";
        boolean desc = false;
        if (sort != null) {
            String[] parts = sort.split(",");
            field = parts[0];
            desc = parts.length > 1 && "desc".equalsIgnoreCase(parts[1]);
        }
        if ("price".equals(field)) {
            // Unpriced variants/products always sort last, in both directions.
            java.util.Comparator<BigDecimal> ord = desc
                    ? Comparator.nullsLast(Comparator.reverseOrder())
                    : Comparator.nullsLast(Comparator.naturalOrder());
            return Comparator.comparing(o -> o.variants().stream()
                    .map(OutletProductDto.VariantAvailability::unitPrice)
                    .filter(java.util.Objects::nonNull).findFirst().orElse(null), ord);
        }
        java.util.Comparator<OutletProductDto> c =
                Comparator.comparing(OutletProductDto::name, String.CASE_INSENSITIVE_ORDER);
        return desc ? c.reversed() : c;
    }

    public ProductDetailDto productDetail(String slug, Long storeId) {
        Product p = requireProductBySlug(slug);
        Store store = requireStore(storeId);
        Category catEntity = categoryRepository.findById(p.getCategoryId()).orElse(null);
        CategoryDto cat = catEntity == null ? null : CategoryDto.from(catEntity, List.of());
        List<Map<String, Object>> images = imageRepository
                .findByProductIdOrderBySortOrderAscIdAsc(p.getId()).stream()
                .map(i -> Map.<String, Object>of("id", i.getId(), "url", i.getImageUrl(),
                        "altText", i.getAltText() == null ? "" : i.getAltText(),
                        "sortOrder", i.getSortOrder(), "primary", i.isPrimary()))
                .toList();
        List<VariantView> views = variantViews(storeId, p);
        List<ProductDetailDto.VariantDetail> variants = views.stream()
                .map(v -> new ProductDetailDto.VariantDetail(v.variantId(), v.name(), v.unit(),
                        v.unitPrice(), v.mrp(), v.status(), v.availableQty()))
                .toList();
        Map<String, String> highlights = ProductMetadataDefaults.highlights(
                p, catEntity, parseHighlights(p.getHighlightsJson()));
        String sellerName = store.getName() != null ? "Farmers2Customers — " + store.getName() : "Farmers2Customers";
        return new ProductDetailDto(
                p.getId(), p.getSlug(), p.getName(), p.getNameKn(),
                ProductMetadataDefaults.description(p, catEntity), cat,
                images, variants, p.getBrand(),
                ProductMetadataDefaults.productType(p, catEntity),
                ProductMetadataDefaults.originCountry(p),
                ProductMetadataDefaults.dietaryPreference(p, catEntity),
                ProductMetadataDefaults.shelfLife(p, catEntity),
                ProductMetadataDefaults.storageType(p, catEntity),
                ProductMetadataDefaults.storageInstructions(p, catEntity),
                ProductMetadataDefaults.usageInstructions(p, catEntity),
                p.getIngredients(), p.getNutritionalInfo(), p.getHealthBenefits(),
                highlights, p.getBadgeText(), p.isFeatured(), sellerName);
    }

    private Map<String, String> parseHighlights(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {});
        } catch (Exception ignored) {
            return Map.of();
        }
    }

    public Product requireProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
    }

    public Product requireProductBySlug(String slug) {
        return productRepository.findBySlug(slug)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
    }

    public Category requireCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Category not found"));
    }

    public List<ProductImage> imagesFor(Long productId) {
        return imageRepository.findByProductIdOrderBySortOrderAscIdAsc(productId);
    }

    public String primaryImageUrl(Long productId) {
        return imageRepository.findByProductIdOrderBySortOrderAscIdAsc(productId).stream()
                .findFirst().map(ProductImage::getImageUrl).orElse(null);
    }

    public List<Category> categories(boolean includeInactive) {
        return includeInactive ? categoryRepository.findAllByOrderBySortOrderAscNameAsc()
                : categoryRepository.findByActiveTrueOrderBySortOrderAscNameAsc();
    }

    public com.farmers2customers.store.entity.Store requireStore(Long storeId) {
        return storeRepository.findById(storeId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
    }
}
