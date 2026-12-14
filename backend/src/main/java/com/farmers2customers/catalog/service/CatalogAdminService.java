package com.farmers2customers.catalog.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.catalog.dto.CategoryDto;
import com.farmers2customers.catalog.dto.CategoryInput;
import com.farmers2customers.catalog.dto.ProductInput;
import com.farmers2customers.catalog.dto.VariantInput;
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
import com.farmers2customers.catalog.repository.TaxClassRepository;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;

import tools.jackson.databind.ObjectMapper;

/** Admin catalogue management: categories, products, variants, images. */
@Service
@Transactional(readOnly = true)
public class CatalogAdminService {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> ALLOWED_HIGHLIGHT_KEYS = Set.of(
            "productType", "variety", "dietaryPreference", "originCountry",
            "seasonality", "goodFor", "topNutrients", "keyFeatures",
            "packagingType", "storageType", "freshness", "usage");

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final TaxClassRepository taxClassRepository;
    private final ImageStorageService imageStorage;
    private final StoreProductRepository storeProductRepository;
    private final StoreInventoryRepository storeInventoryRepository;
    private final StoreProductPriceRepository priceRepository;
    private final StoreRepository storeRepository;

    public CatalogAdminService(CategoryRepository categoryRepository, ProductRepository productRepository,
                               ProductVariantRepository variantRepository, ProductImageRepository imageRepository,
                               TaxClassRepository taxClassRepository, ImageStorageService imageStorage,
                               StoreProductRepository storeProductRepository,
                               StoreInventoryRepository storeInventoryRepository,
                               StoreProductPriceRepository priceRepository, StoreRepository storeRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.taxClassRepository = taxClassRepository;
        this.imageStorage = imageStorage;
        this.storeProductRepository = storeProductRepository;
        this.storeInventoryRepository = storeInventoryRepository;
        this.priceRepository = priceRepository;
        this.storeRepository = storeRepository;
    }

    // ---------- categories ----------

    public List<CategoryDto> categoryTree(boolean includeInactive) {
        List<Category> all = includeInactive
                ? categoryRepository.findAllByOrderBySortOrderAscNameAsc()
                : categoryRepository.findByActiveTrueOrderBySortOrderAscNameAsc();
        Map<Long, List<Category>> byParent = all.stream()
                .collect(Collectors.groupingBy(c -> c.getParentId() == null ? -1L : c.getParentId()));
        return byParent.getOrDefault(-1L, List.of()).stream()
                .map(c -> CategoryDto.from(c, childrenOf(c, byParent, includeInactive)))
                .toList();
    }

    private List<CategoryDto> childrenOf(Category parent, Map<Long, List<Category>> byParent, boolean all) {
        return byParent.getOrDefault(parent.getId(), List.of()).stream()
                .filter(c -> all || c.isActive())
                .map(c -> CategoryDto.from(c, childrenOf(c, byParent, all)))
                .toList();
    }

    @Transactional
    public CategoryDto createCategory(CategoryInput in) {
        String slug = uniqueSlug(in.name());
        Category c = Category.create(in.name().trim(), slug);
        c.setParentId(in.parentId());
        c.setImageUrl(in.imageUrl());
        c.setSortOrder(in.sortOrder() == null ? 0 : in.sortOrder());
        c.setActive(in.active() == null || in.active());
        validateParent(c.getParentId());
        return CategoryDto.from(categoryRepository.save(c), List.of());
    }

    @Transactional
    public CategoryDto updateCategory(Long id, CategoryInput in) {
        Category c = categoryRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Category not found"));
        if (in.name() != null) c.setName(in.name().trim());
        if (in.imageUrl() != null) c.setImageUrl(in.imageUrl());
        if (in.sortOrder() != null) c.setSortOrder(in.sortOrder());
        if (in.active() != null) c.setActive(in.active());
        if (in.parentId() != null) {
            if (in.parentId().equals(id)) {
                throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Category cannot be its own parent");
            }
            c.setParentId(in.parentId());
        }
        validateParent(c.getParentId());
        return CategoryDto.from(categoryRepository.save(c), List.of());
    }

    @Transactional
    public void deactivateCategory(Long id) {
        Category c = categoryRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Category not found"));
        if (!productRepository.findByCategoryId(id).isEmpty()) {
            // referenced — soft deactivate only
        }
        c.setActive(false);
        categoryRepository.save(c);
    }

    private void validateParent(Long parentId) {
        if (parentId != null && !categoryRepository.existsById(parentId)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Parent category not found");
        }
    }

    private String uniqueSlug(String name) {
        String base = name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (base.isEmpty()) base = "category";
        String slug = base;
        int i = 2;
        while (categoryRepository.existsBySlug(slug)) {
            slug = base + "-" + i++;
        }
        return slug;
    }

    // ---------- products ----------

    @Transactional
    public Product createProduct(ProductInput in) {
        String sku = (in.sku() == null || in.sku().isBlank())
                ? generateSku(in.name()) : in.sku().trim().toUpperCase();
        if (productRepository.existsBySku(sku)) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "SKU already exists");
        }
        validateCategory(in.categoryId());
        if (in.taxClassId() != null && !taxClassRepository.existsById(in.taxClassId())) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Tax class not found");
        }
        Product p = Product.create(sku, uniqueProductSlug(in.name()), in.name(),
                in.categoryId(), in.baseUnit());
        p.setTaxClassId(in.taxClassId());
        if (in.nameKn() != null) p.setNameKn(in.nameKn().isBlank() ? null : in.nameKn().trim());
        p.setDescription(in.description());
        p.setCustomUnitLabel(in.customUnitLabel());
        p.setTrackByVariant("PER_VARIANT".equals(in.stockTracking()));
        p.setActive(in.active() == null || in.active());
        applyRichMetadata(p, in);
        return productRepository.save(p);
    }

    @Transactional
    public Product updateProduct(Long id, ProductInput in) {
        Product p = productRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        validateCategory(in.categoryId());
        p.setCategoryId(in.categoryId());
        p.setTaxClassId(in.taxClassId());
        if (in.sku() != null && !in.sku().isBlank() && !in.sku().equals(p.getSku())) {
            String sku = in.sku().trim().toUpperCase();
            if (productRepository.existsBySku(sku)) {
                throw ApiException.conflict(ErrorCode.CONFLICT, "SKU already exists");
            }
            p.setSku(sku);
        }
        p.setName(in.name());
        if (in.nameKn() != null) p.setNameKn(in.nameKn().isBlank() ? null : in.nameKn().trim());
        p.setDescription(in.description());
        p.setBaseUnit(in.baseUnit());
        p.setCustomUnitLabel(in.customUnitLabel());
        if (in.stockTracking() != null) {
            p.setTrackByVariant("PER_VARIANT".equals(in.stockTracking()));
        }
        if (in.active() != null) p.setActive(in.active());
        applyRichMetadata(p, in);
        return productRepository.save(p);
    }

    private static String trimOrNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private void applyRichMetadata(Product p, ProductInput in) {
        if (in.brand() != null) p.setBrand(trimOrNull(in.brand()));
        if (in.productType() != null) p.setProductType(trimOrNull(in.productType()));
        if (in.originCountry() != null) p.setOriginCountry(trimOrNull(in.originCountry()));
        if (in.dietaryPreference() != null) p.setDietaryPreference(trimOrNull(in.dietaryPreference()));
        if (in.shelfLife() != null) p.setShelfLife(trimOrNull(in.shelfLife()));
        if (in.storageType() != null) p.setStorageType(trimOrNull(in.storageType()));
        if (in.storageInstructions() != null) p.setStorageInstructions(trimOrNull(in.storageInstructions()));
        if (in.usageInstructions() != null) p.setUsageInstructions(trimOrNull(in.usageInstructions()));
        if (in.ingredients() != null) p.setIngredients(trimOrNull(in.ingredients()));
        if (in.nutritionalInfo() != null) p.setNutritionalInfo(trimOrNull(in.nutritionalInfo()));
        if (in.healthBenefits() != null) p.setHealthBenefits(trimOrNull(in.healthBenefits()));
        if (in.badgeText() != null) p.setBadgeText(trimOrNull(in.badgeText()));
        if (in.highlightsJson() != null) {
            String clean = trimOrNull(in.highlightsJson());
            if (clean != null) {
                try {
                    var node = JSON.readTree(clean);
                    if (!node.isObject()) {
                        throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "highlightsJson must be a JSON object");
                    }
                    for (var entry : node.properties()) {
                        if (!ALLOWED_HIGHLIGHT_KEYS.contains(entry.getKey())) {
                            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                                    "Unsupported highlight key: " + entry.getKey());
                        }
                        if (!entry.getValue().isString()) {
                            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                                    "Highlight value must be a string for key: " + entry.getKey());
                        }
                    }
                } catch (ApiException e) {
                    throw e;
                } catch (Exception e) {
                    throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "highlightsJson must be valid JSON");
                }
            }
            p.setHighlightsJson(clean);
        }
    }

    private void validateCategory(Long categoryId) {
        if (!categoryRepository.existsById(categoryId)) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Category not found");
        }
    }

    private String uniqueProductSlug(String name) {
        String base = name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (base.isEmpty()) base = "product";
        String slug = base;
        int i = 2;
        while (productRepository.existsBySlug(slug)) {
            slug = base + "-" + i++;
        }
        return slug;
    }

    /** Auto SKU for manually created products: PRD-<slug>-<random>. */
    private String generateSku(String name) {
        String base = name == null ? "" : name.toLowerCase()
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (base.isEmpty()) base = "item";
        if (base.length() > 20) base = base.substring(0, 20);
        String sku;
        do {
            sku = "PRD-" + base.toUpperCase() + "-" + java.util.UUID.randomUUID().toString()
                    .substring(0, 6).toUpperCase();
        } while (productRepository.existsBySku(sku));
        return sku;
    }

    /** Auto variant SKU: <productSku>-V<random>, guaranteed unique. */
    private String generateVariantSku(Long productId, String name) {
        String productSku = productRepository.findById(productId).map(Product::getSku).orElse("PRD");
        String sku;
        do {
            sku = productSku + "-V" + java.util.UUID.randomUUID().toString()
                    .substring(0, 6).toUpperCase();
        } while (variantRepository.existsBySku(sku));
        return sku.length() <= 100 ? sku : sku.substring(0, 100);
    }

    // ---------- variants ----------

    @Transactional
    public ProductVariant createVariant(Long productId, VariantInput in) {
        Product p = productRepository.findById(productId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        String sku = (in.sku() == null || in.sku().isBlank())
                ? generateVariantSku(productId, in.name()) : in.sku().trim().toUpperCase();
        if (variantRepository.existsBySku(sku)) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Variant SKU already exists");
        }
        ProductVariant v = ProductVariant.create(productId, in.name(), sku);
        v.setUnit(in.unit());
        v.setUnitQuantity(in.unitQuantity());
        v.setBaseUnitQuantity(in.baseUnitQuantity());
        v.setSortOrder(in.sortOrder() == null ? 0 : in.sortOrder());
        v.setActive(in.active() == null || in.active());
        v.setAttributes(in.attributes());
        ProductVariant saved = variantRepository.save(v);
        propagateVariantToOutlets(saved);
        return saved;
    }

    /**
     * Outlets that already offer this product get a matching per-variant offer
     * row (and, for PER_VARIANT stock, an inventory row) so the new variant is
     * immediately sellable there. SHARED products draw from the existing
     * variantId NULL pool, so only the offer row is needed.
     */
    private void propagateVariantToOutlets(ProductVariant v) {
        Product p = productRepository.findById(v.getProductId()).orElse(null);
        if (p == null) return;
        for (StoreProduct sp : storeProductRepository.findByProductId(p.getId())) {
            if (sp.getVariantId() != null || !sp.isOffered()) continue;
            StoreProduct vp = StoreProduct.of(sp.getStoreId(), p.getId(), v.getId());
            vp.setOffered(true);
            vp.setAvailabilityStatus(sp.getAvailabilityStatus());
            storeProductRepository.save(vp);
            if (p.isTrackByVariant()) {
                storeInventoryRepository
                        .findByStoreIdAndProductIdAndVariantId(sp.getStoreId(), p.getId(), v.getId())
                        .orElseGet(() -> storeInventoryRepository.save(
                                StoreInventory.of(sp.getStoreId(), p.getId(), v.getId())));
            }
        }
    }

    @Transactional
    public ProductVariant updateVariant(Long productId, Long variantId, VariantInput in) {
        ProductVariant v = variantRepository.findById(variantId)
                .filter(x -> x.getProductId().equals(productId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Variant not found"));
        if (in.sku() != null && !in.sku().isBlank() && !in.sku().equals(v.getSku())) {
            String sku = in.sku().trim().toUpperCase();
            if (variantRepository.existsBySku(sku)) {
                throw ApiException.conflict(ErrorCode.CONFLICT, "Variant SKU already exists");
            }
            v.setSku(sku);
        }
        if (in.name() != null) v.setName(in.name());
        if (in.unit() != null) v.setUnit(in.unit());
        if (in.unitQuantity() != null) v.setUnitQuantity(in.unitQuantity());
        if (in.baseUnitQuantity() != null) v.setBaseUnitQuantity(in.baseUnitQuantity());
        if (in.sortOrder() != null) v.setSortOrder(in.sortOrder());
        if (in.active() != null) v.setActive(in.active());
        if (in.attributes() != null) v.setAttributes(in.attributes());
        return variantRepository.save(v);
    }

    @Transactional
    public void deactivateVariant(Long productId, Long variantId) {
        ProductVariant v = variantRepository.findById(variantId)
                .filter(x -> x.getProductId().equals(productId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Variant not found"));
        v.setActive(false);
        variantRepository.save(v);
    }

    // ---------- price comparison ----------

    /**
     * Cross-outlet price view for one product: every currently-effective
     * price row (product-level and per-variant) with cost, MRP, competitor
     * reference, gross margin and last-update timestamp. Restricted to
     * all-outlet roles at the controller.
     */
    public List<java.util.Map<String, Object>> priceComparison(Long productId) {
        productRepository.findById(productId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        LocalDate today = LocalDate.now();
        List<StoreProductPrice> rows = priceRepository.findByProductId(productId).stream()
                .filter(p -> !p.getEffectiveFrom().isAfter(today)
                        && (p.getEffectiveTo() == null || !p.getEffectiveTo().isBefore(today)))
                .toList();
        Map<Long, String> storeNames = storeRepository.findAll().stream()
                .collect(Collectors.toMap(Store::getId, Store::getName, (a, b) -> a));
        Map<Long, String> variantNames = variantRepository
                .findByProductIdOrderBySortOrderAscIdAsc(productId).stream()
                .collect(Collectors.toMap(ProductVariant::getId, ProductVariant::getName, (a, b) -> a));
        return rows.stream().map(p -> {
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("storeId", p.getStoreId());
            m.put("storeName", storeNames.getOrDefault(p.getStoreId(), "Outlet " + p.getStoreId()));
            m.put("variantId", p.getVariantId());
            m.put("variantName", p.getVariantId() == null ? "(product)" : variantNames.getOrDefault(p.getVariantId(), "Variant " + p.getVariantId()));
            m.put("sellingPrice", p.getPrice());
            m.put("mrp", p.getCompareAt());
            m.put("costPrice", p.getCostPrice());
            m.put("competitorPrice", p.getCompetitorPrice());
            m.put("provisional", p.isProvisional());
            m.put("grossMarginPercent", marginPercent(p.getPrice(), p.getCostPrice()));
            m.put("effectiveFrom", p.getEffectiveFrom().toString());
            m.put("priceUpdatedAt", p.getUpdatedAt() == null ? null : p.getUpdatedAt().toString());
            return m;
        }).toList();
    }

    private static BigDecimal marginPercent(BigDecimal price, BigDecimal cost) {
        if (price == null || cost == null || price.signum() == 0) return null;
        return price.subtract(cost).multiply(BigDecimal.valueOf(100))
                .divide(price, 2, java.math.RoundingMode.HALF_UP);
    }

    // ---------- images ----------

    @Transactional
    public ProductImage addImage(Long productId, byte[] content, String originalName,
                                 String contentType, String altText, Integer sortOrder) {
        productRepository.findById(productId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Product not found"));
        String url = imageStorage.store(productId, content, originalName, contentType);
        int sort = sortOrder == null ? imageRepository.findByProductIdOrderBySortOrderAscIdAsc(productId).size() : sortOrder;
        boolean first = imageRepository.findByProductIdOrderBySortOrderAscIdAsc(productId).isEmpty();
        return imageRepository.save(ProductImage.of(productId, url, altText, sort, first));
    }

    @Transactional
    public void removeImage(Long productId, Long imageId) {
        ProductImage img = imageRepository.findById(imageId)
                .filter(i -> i.getProductId().equals(productId))
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Image not found"));
        imageStorage.delete(img.getImageUrl());
        imageRepository.delete(img);
    }
}
