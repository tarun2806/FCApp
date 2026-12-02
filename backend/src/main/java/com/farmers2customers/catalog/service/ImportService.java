package com.farmers2customers.catalog.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.farmers2customers.catalog.entity.ProductImport;
import com.farmers2customers.catalog.repository.CategoryRepository;
import com.farmers2customers.catalog.repository.ProductImportRepository;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.StoreInventoryRepository;
import com.farmers2customers.catalog.entity.StoreInventory;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.inventory.service.InventoryService;
import com.farmers2customers.store.repository.StoreRepository;

/**
 * CSV product import: upload → validation preview → explicit apply.
 * Preview rows are persisted as JSON in product_imports.preview_json so the
 * flow works across multiple application instances; apply re-validates
 * server-side and never silently overwrites prices (UPDATE_EXISTING requires
 * confirm=true, enforced by the controller contract).
 */
@Service
public class ImportService {

    private final ProductImportRepository importRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final StoreRepository storeRepository;
    private final CatalogAdminService catalogAdmin;
    private final OutletAdminCatalogService outletCatalog;
    private final InventoryService inventoryService;
    private final StoreInventoryRepository inventoryRepository;

    public ImportService(ProductImportRepository importRepository, ProductRepository productRepository,
                         CategoryRepository categoryRepository, StoreRepository storeRepository,
                         CatalogAdminService catalogAdmin,
                         OutletAdminCatalogService outletCatalog, InventoryService inventoryService,
                         StoreInventoryRepository inventoryRepository) {
        this.importRepository = importRepository;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.storeRepository = storeRepository;
        this.catalogAdmin = catalogAdmin;
        this.outletCatalog = outletCatalog;
        this.inventoryService = inventoryService;
        this.inventoryRepository = inventoryRepository;
    }

    public org.springframework.data.domain.Page<ProductImport> history(
            org.springframework.data.domain.Pageable pageable) {
        return importRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    public static final String TEMPLATE =
            "sku,name,categorySlug,baseUnit,description,price,stock\n" +
            "APPLE-001,Apple (1 kg),fruits,KG,Fresh seasonal apples,120.00,50\n";

    @Transactional
    public ProductImport upload(MultipartFile file, String mode, Long storeId, Long userId) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "File is required");
        }
        String name = file.getOriginalFilename() == null ? "import.csv" : file.getOriginalFilename();
        if (!name.toLowerCase().endsWith(".csv")) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Only CSV files are supported");
        }
        if (storeId != null) {
            storeRepository.findById(storeId)
                    .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Store not found"));
        }
        ProductImport imp = ProductImport.of(name, userId);
        imp.setStatus(ProductImport.Status.PROCESSING.name());
        ProductImport saved = importRepository.save(imp);
        try {
            List<Map<String, Object>> preview = parseAndValidate(file.getBytes(), mode, storeId);
            saved.setPreviewJson(toJson(preview));
            long errors = preview.stream().filter(r -> r.get("error") != null).count();
            saved.setTotalRows(preview.size());
            saved.setFailedRows((int) errors);
            saved.setSuccessRows(preview.size() - (int) errors);
            saved.setStatus(errors == preview.size() && !preview.isEmpty()
                    ? ProductImport.Status.FAILED.name() : ProductImport.Status.COMPLETED.name());
            saved.setCompletedAt(Instant.now());
        } catch (IOException e) {
            saved.setStatus(ProductImport.Status.FAILED.name());
            saved.setCompletedAt(Instant.now());
        }
        return importRepository.save(saved);
    }

    public Map<String, Object> preview(Long importId) {
        ProductImport imp = requireImport(importId);
        List<Map<String, Object>> rows = readPreview(imp);
        return Map.of("id", imp.getId(), "fileName", imp.getFileName(), "status", imp.getStatus(),
                "totalRows", imp.getTotalRows() == null ? 0 : imp.getTotalRows(),
                "successRows", imp.getSuccessRows() == null ? 0 : imp.getSuccessRows(),
                "failedRows", imp.getFailedRows() == null ? 0 : imp.getFailedRows(),
                "rows", rows);
    }

    @Transactional
    public Map<String, Object> apply(Long importId, String mode, boolean confirm, Long userId) {
        ProductImport imp = requireImport(importId);
        if (!ProductImport.Status.COMPLETED.name().equals(imp.getStatus())
                && !ProductImport.Status.PROCESSING.name().equals(imp.getStatus())) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "Import is not in an appliable state: " + imp.getStatus());
        }
        if ("UPDATE_EXISTING".equals(mode) && !confirm) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "UPDATE_EXISTING requires confirm=true; review the preview first");
        }
        List<Map<String, Object>> rows = readPreview(imp);
        int applied = 0;
        List<String> failures = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (row.get("error") != null) {
                failures.add(String.valueOf(row.get("row")) + ": " + row.get("error"));
                continue;
            }
            try {
                applyRow(row, mode, userId);
                applied++;
            } catch (RuntimeException e) {
                failures.add(String.valueOf(row.get("row")) + ": " + e.getMessage());
            }
        }
        imp.setStatus(ProductImport.Status.COMPLETED.name());
        imp.setCompletedAt(Instant.now());
        importRepository.save(imp);
        return Map.of("importId", importId, "applied", applied, "failed", failures.size(),
                "failures", failures);
    }

    // ---------- parsing / validation ----------

    private List<Map<String, Object>> parseAndValidate(byte[] bytes, String mode, Long storeId) throws IOException {
        String content = new String(bytes, StandardCharsets.UTF_8).replace("\uFEFF", "");
        String[] lines = content.split("\\R");
        List<Map<String, Object>> rows = new ArrayList<>();
        if (lines.length < 2) {
            return rows;
        }
        String[] header = splitCsv(lines[0]);
        Map<String, Integer> idx = new LinkedHashMap<>();
        for (int i = 0; i < header.length; i++) idx.put(header[i].trim().toLowerCase(), i);
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] cols = splitCsv(line);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("row", i + 1);
            row.put("sku", col(cols, idx, "sku"));
            row.put("name", col(cols, idx, "name"));
            row.put("nameKn", col(cols, idx, "name_kn") != null ? col(cols, idx, "name_kn") : col(cols, idx, "namekn"));
            row.put("categorySlug", col(cols, idx, "categoryslug"));
            row.put("baseUnit", col(cols, idx, "baseunit"));
            row.put("description", col(cols, idx, "description"));
            row.put("price", col(cols, idx, "price"));
            row.put("stock", col(cols, idx, "stock"));
            row.put("mode", mode);
            row.put("storeId", storeId);
            row.put("error", validate(row));
            rows.add(row);
        }
        return rows;
    }

    private String validate(Map<String, Object> row) {
        if (isBlank((String) row.get("sku"))) return "sku is required";
        if (isBlank((String) row.get("name"))) return "name is required";
        String catSlug = (String) row.get("categorySlug");
        if (!isBlank(catSlug) && categoryRepository.findBySlug(catSlug).isEmpty()) {
            return "unknown categorySlug: " + catSlug;
        }
        String unit = (String) row.get("baseUnit");
        if (!isBlank(unit) && !List.of("KG", "G", "PIECE", "BUNCH", "PACKET", "CUSTOM").contains(unit.toUpperCase())) {
            return "invalid baseUnit: " + unit;
        }
        String price = (String) row.get("price");
        if (!isBlank(price)) {
            try { new BigDecimal(price.trim()); } catch (Exception e) { return "invalid price: " + price; }
        }
        if (row.get("storeId") == null && !isBlank(price)) {
            return "price column requires storeId scope";
        }
        String stock = (String) row.get("stock");
        if (!isBlank(stock)) {
            try {
                if (new BigDecimal(stock.trim()).signum() < 0) return "stock must be >= 0";
            } catch (Exception e) { return "invalid stock: " + stock; }
            if (row.get("storeId") == null) return "stock column requires storeId scope";
        }
        return null;
    }

    private void applyRow(Map<String, Object> row, String mode, Long userId) {
        String sku = ((String) row.get("sku")).trim();
        var existing = productRepository.findBySku(sku);
        if (existing.isPresent() && "CREATE_ONLY".equals(mode)) {
            throw new IllegalStateException("SKU exists (CREATE_ONLY mode)");
        }
        com.farmers2customers.catalog.dto.ProductInput in =
                new com.farmers2customers.catalog.dto.ProductInput(
                        categoryIdFor((String) row.get("categorySlug")), null, sku,
                        (String) row.get("name"), (String) row.get("nameKn"), (String) row.get("description"),
                        ((String) row.get("baseUnit") == null || ((String) row.get("baseUnit")).isBlank())
                                ? "PIECE" : ((String) row.get("baseUnit")).toUpperCase(),
                        null, "SHARED", true);
        var product = existing.isPresent()
                ? catalogAdmin.updateProduct(existing.get().getId(), in)
                : catalogAdmin.createProduct(in);
        String price = (String) row.get("price");
        Long storeId = (Long) row.get("storeId");
        if (storeId != null) {
            // Outlet-scoped import must produce a sellable product: offer it at
            // the outlet (creates offer + inventory rows), then set the
            // product-level price through the close-aware path and stock via
            // the audited adjustment flow.
            outletCatalog.setAvailability(storeId, product.getId(), true);
            if (!isBlank(price)) {
                outletCatalog.setProductPrice(storeId, product.getId(),
                        new BigDecimal(price.trim()), null);
            }
            String stock = (String) row.get("stock");
            if (!isBlank(stock)) {
                StoreInventory inv = inventoryRepository
                        .findByStoreIdAndProductIdAndVariantId(storeId, product.getId(), null)
                        .orElseThrow(() -> new IllegalStateException("inventory row missing after offer"));
                inventoryService.adjust(storeId, inv.getId(), "RECEIPT",
                        new BigDecimal(stock.trim()), "CSV import " + sku, userId);
            }
        }
    }

    private Long categoryIdFor(String slug) {
        if (isBlank(slug)) {
            // default to first active category if none supplied
            return categoryRepository.findAll().stream().findFirst()
                    .orElseThrow(() -> new IllegalStateException("No categories configured"))
                    .getId();
        }
        return categoryRepository.findBySlug(slug).orElseThrow()
                .getId();
    }

    // ---------- preview persistence ----------

    private List<Map<String, Object>> readPreview(ProductImport imp) {
        String json = imp.getPreviewJson();
        if (json == null || json.isBlank()) return List.of();
        return parseSimpleJsonArray(json);
    }

    // minimal JSON writer/parser for flat row maps (values are strings/numbers/null)
    private String toJson(List<Map<String, Object>> rows) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('{');
            var it = rows.get(i).entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                sb.append('"').append(e.getKey()).append("\":");
                Object v = e.getValue();
                if (v == null) sb.append("null");
                else if (v instanceof Number) sb.append(v);
                else sb.append('"').append(escape(String.valueOf(v))).append('"');
                if (it.hasNext()) sb.append(',');
            }
            sb.append('}');
        }
        return sb.append(']').toString();
    }

    private List<Map<String, Object>> parseSimpleJsonArray(String json) {
        // rows were written by toJson: flat objects with string/number/null values
        List<Map<String, Object>> out = new ArrayList<>();
        String[] objs = json.substring(1, json.length() - 1).split("\\},\\{");
        for (String o : objs) {
            o = o.replaceAll("^[\\[{]|[\\]}]$", "");
            Map<String, Object> m = new LinkedHashMap<>();
            for (String pair : o.split(",(?=\"[^\"]*\":)")) {
                int c = pair.indexOf("\":");
                if (c < 0) continue;
                String k = pair.substring(1, c);
                String v = pair.substring(c + 2).trim();
                if (v.startsWith("\"") && v.endsWith("\"")) {
                    m.put(k, v.substring(1, v.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\"));
                } else if ("null".equals(v)) {
                    m.put(k, null);
                } else {
                    try { m.put(k, Long.valueOf(v)); } catch (NumberFormatException e) { m.put(k, v); }
                }
            }
            out.add(m);
        }
        return out;
    }

    private String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private ProductImport requireImport(Long id) {
        return importRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "Import not found"));
    }

    private String[] splitCsv(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                else inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                out.add(cur.toString()); cur.setLength(0);
            } else cur.append(c);
        }
        out.add(cur.toString());
        return out.toArray(new String[0]);
    }

    private String col(String[] cols, Map<String, Integer> idx, String name) {
        Integer i = idx.get(name);
        return i == null || i >= cols.length ? null : cols[i].trim();
    }

    private boolean isBlank(String s) { return s == null || s.isBlank(); }
}
