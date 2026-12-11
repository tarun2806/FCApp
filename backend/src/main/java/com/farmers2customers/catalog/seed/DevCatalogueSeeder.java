package com.farmers2customers.catalog.seed;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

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
import com.farmers2customers.catalog.service.ImageStorageService;
import com.farmers2customers.store.entity.Store;
import com.farmers2customers.store.repository.StoreRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * DEV-ONLY catalogue seed (profile "dev"). Idempotently loads the curated
 * product list from {@code classpath:dev-seed/catalogue.json}: products,
 * variants, per-outlet offers, provisional prices and synthetic inventory
 * fixtures. Never runs in production — synthetic stock must not reach real
 * outlets. Existing rows are never overwritten: products match by SKU/slug,
 * offers/inventory/prices are only inserted when absent.
 */
@Component
@Profile("dev")
public class DevCatalogueSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevCatalogueSeeder.class);
    private static final String DATA = "dev-seed/catalogue.json";
    private static final String IMG_DIR = "dev-seed/images/";

    private final ObjectMapper objectMapper;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final CategoryRepository categoryRepository;
    private final StoreProductRepository storeProductRepository;
    private final StoreProductPriceRepository priceRepository;
    private final StoreInventoryRepository inventoryRepository;
    private final StoreRepository storeRepository;
    private final ImageStorageService imageStorage;
    private final String envLabel;

    public DevCatalogueSeeder(ObjectMapper objectMapper, ProductRepository productRepository,
                              ProductVariantRepository variantRepository, ProductImageRepository imageRepository,
                              CategoryRepository categoryRepository, StoreProductRepository storeProductRepository,
                              StoreProductPriceRepository priceRepository, StoreInventoryRepository inventoryRepository,
                              StoreRepository storeRepository, ImageStorageService imageStorage,
                              @org.springframework.beans.factory.annotation.Value("${f2c.env-label:dev}") String envLabel) {
        this.objectMapper = objectMapper;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.categoryRepository = categoryRepository;
        this.storeProductRepository = storeProductRepository;
        this.priceRepository = priceRepository;
        this.inventoryRepository = inventoryRepository;
        this.storeRepository = storeRepository;
        this.imageStorage = imageStorage;
        this.envLabel = envLabel;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        // E2E runs on the dev profile against a disposable schema — the 87-product
        // dev catalogue would bury the deterministic E2E fixtures off the
        // home page's top-20 rail and make UI specs flaky. Skip it there.
        if ("e2e".equalsIgnoreCase(envLabel)) {
            log.info("DevCatalogueSeeder: env=e2e — skipping dev catalogue seed");
            return;
        }
        JsonNode root = objectMapper.readTree(new ClassPathResource(DATA).getInputStream());
        List<Store> stores = storeRepository.findAll().stream()
                .filter(s -> s.getStatus() == Store.Status.ACTIVE).toList();
        if (stores.isEmpty()) {
            log.warn("DevCatalogueSeeder: no ACTIVE stores — skipping catalogue seed");
            return;
        }
        int created = 0, reused = 0;
        for (JsonNode p : root.path("products")) {
            if (seedProduct(p, stores)) created++; else reused++;
        }
        for (JsonNode p : root.path("existingProducts")) {
            seedExisting(p, stores);
        }
        log.info("DevCatalogueSeeder complete: {} products created, {} already present, {} active outlets",
                created, reused, stores.size());
    }

    /** Returns true when a new product row was created. */
    private boolean seedProduct(JsonNode spec, List<Store> stores) {
        String sku = spec.path("sku").asText();
        Product product = productRepository.findBySku(sku).orElse(null);
        boolean isNew = product == null;
        if (isNew) {
            Long categoryId = categoryRepository.findBySlug(spec.path("categorySlug").asText())
                    .map(Category::getId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Seed category not found: " + spec.path("categorySlug").asText()));
            product = Product.create(sku, spec.path("slug").asText(), spec.path("name").asText(),
                    categoryId, spec.path("baseUnit").asText());
            if (!spec.path("nameKn").isNull()) product.setNameKn(spec.path("nameKn").asText());
            product.setSearchKeywords(spec.path("name").asText().toLowerCase());
            product = productRepository.save(product);
        }
        Long productId = product.getId();

        // Variants (SHARED products: variants are sale units over the pooled
        // variantId-NULL stock; per-variant prices still apply).
        int sort = 0;
        for (JsonNode v : spec.path("variants")) {
            String vName = v.path("name").asText();
            String variantSku = sku + "-" + slug(vName);
            ProductVariant variant = variantRepository
                    .findByProductIdOrderBySortOrderAscIdAsc(productId).stream()
                    .filter(x -> variantSku.equals(x.getSku()) || vName.equals(x.getName()))
                    .findFirst().orElse(null);
            if (variant == null) {
                variant = ProductVariant.create(productId, vName, variantSku);
                variant.setUnit(v.path("unit").asText());
                variant.setUnitQuantity(new BigDecimal(v.path("baseUnitQty").asText()));
                variant.setBaseUnitQuantity(new BigDecimal(v.path("baseUnitQty").asText()));
                variant.setSortOrder(sort);
                variant.setActive(true);
                variant = variantRepository.save(variant);
            }
            for (Store s : stores) {
                ensurePrice(s.getId(), productId, variant.getId(),
                        dec(v, "price"), decOrNull(v, "mrp"));
            }
            sort++;
        }

        for (Store s : stores) {
            boolean offered = spec.path("offer").path(String.valueOf(s.getId())).asBoolean(true);
            ensureOffer(s.getId(), productId, null, offered);
            BigDecimal qty = decOrNull(spec.path("stock"), String.valueOf(s.getId()));
            if (qty == null) qty = decOrNull(spec, "stockDefault");
            ensureInventory(s.getId(), productId, null, qty);
            if (spec.path("variants").isEmpty()) {
                ensurePrice(s.getId(), productId, null, dec(spec, "price"), decOrNull(spec, "mrp"));
            }
        }

        attachImage(productId, spec.path("image").asText(null), spec.path("name").asText());
        return isNew;
    }

    /** Backfills offer/inventory/price for a pre-existing product (e.g. Fresh Tomatoes). */
    private void seedExisting(JsonNode spec, List<Store> stores) {
        Product product = productRepository.findBySlug(spec.path("slug").asText()).orElse(null);
        if (product == null) {
            log.warn("DevCatalogueSeeder: existing product {} not found — skipped", spec.path("slug").asText());
            return;
        }
        Long productId = product.getId();
        for (Store s : stores) {
            ensureOffer(s.getId(), productId, null, true);
            BigDecimal qty = decOrNull(spec.path("stock"), String.valueOf(s.getId()));
            ensureInventory(s.getId(), productId, null, qty == null ? BigDecimal.TEN : qty);
            ensurePrice(s.getId(), productId, null, dec(spec, "price"), decOrNull(spec, "mrp"));
        }
        attachImage(productId, spec.path("image").asText(null), spec.path("name").asText());
    }

    private void ensureOffer(Long storeId, Long productId, Long variantId, boolean offered) {
        StoreProduct sp = storeProductRepository
                .findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId)
                .orElseGet(() -> StoreProduct.of(storeId, productId, variantId));
        if (sp.getId() == null) {
            sp.setOffered(offered);
            sp.setAvailabilityStatus(offered ? "IN_STOCK" : "NOT_OFFERED");
            storeProductRepository.save(sp);
        }
    }

    private void ensureInventory(Long storeId, Long productId, Long variantId, BigDecimal qty) {
        if (qty == null) return;
        inventoryRepository.findByStoreIdAndProductIdAndVariantId(storeId, productId, variantId)
                .orElseGet(() -> {
                    StoreInventory inv = StoreInventory.of(storeId, productId, variantId);
                    inv.setQuantityOnHand(qty);
                    inv.setQuantityReserved(BigDecimal.ZERO);
                    inv.setLowStockThreshold(qty.multiply(new BigDecimal("0.2")));
                    return inventoryRepository.save(inv);
                });
    }

    private void ensurePrice(Long storeId, Long productId, Long variantId,
                             BigDecimal price, BigDecimal mrp) {
        if (price == null) return;
        LocalDate today = LocalDate.now();
        boolean exists = priceRepository
                .findEffective(storeId, productId, variantId, today).stream().findFirst().isPresent();
        if (exists) return;
        StoreProductPrice row = StoreProductPrice.of(storeId, productId, variantId,
                price, mrp, null, null, today.minusDays(1), null);
        row.setProvisional(true);
        priceRepository.save(row);
    }

    private void attachImage(Long productId, String file, String alt) {
        if (file == null || file.isBlank()) return;
        if (!imageRepository.findByProductIdOrderBySortOrderAscIdAsc(productId).isEmpty()) return;
        try {
            ClassPathResource res = new ClassPathResource(IMG_DIR + file);
            if (!res.exists()) return;
            byte[] bytes;
            try (InputStream in = res.getInputStream()) {
                bytes = in.readAllBytes();
            }
            String contentType = file.endsWith(".png") ? "image/png" : "image/jpeg";
            String url = imageStorage.store(productId, bytes, file, contentType);
            imageRepository.save(ProductImage.of(productId, url, alt, 0, true));
        } catch (IOException e) {
            log.warn("DevCatalogueSeeder: could not attach image {} for product {}", file, productId, e);
        }
    }

    private static BigDecimal dec(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isNumber() ? v.decimalValue() : new BigDecimal(v.asText());
    }

    private static BigDecimal decOrNull(JsonNode n, String field) {
        JsonNode v = n.path(field);
        if (v.isMissingNode() || v.isNull()) return null;
        return v.isNumber() ? v.decimalValue() : new BigDecimal(v.asText());
    }

    private static String slug(String s) {
        return s.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
    }
}
