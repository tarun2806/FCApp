package com.farmers2customers.catalog.controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.farmers2customers.catalog.dto.CategoryDto;
import com.farmers2customers.catalog.dto.CategoryInput;
import com.farmers2customers.catalog.dto.ProductDetailDto;
import com.farmers2customers.catalog.dto.ProductInput;
import com.farmers2customers.catalog.dto.VariantInput;
import com.farmers2customers.catalog.entity.Product;
import com.farmers2customers.catalog.entity.ProductImage;
import com.farmers2customers.catalog.entity.ProductVariant;
import com.farmers2customers.catalog.repository.ProductRepository;
import com.farmers2customers.catalog.repository.ProductVariantRepository;
import com.farmers2customers.catalog.service.CatalogAdminService;
import com.farmers2customers.catalog.service.OutletCatalogService;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;

import jakarta.validation.Valid;

/** Staff catalogue administration (contract §admin-catalog). */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') "
        + "or hasRole('OUTLET_MANAGER') or hasRole('INVENTORY_STAFF')")
public class AdminCatalogController {

    private final CatalogAdminService catalogAdmin;
    private final OutletCatalogService outletCatalog;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final AuditService auditService;

    public AdminCatalogController(CatalogAdminService catalogAdmin, OutletCatalogService outletCatalog,
                                  ProductRepository productRepository, ProductVariantRepository variantRepository,
                                  AuditService auditService) {
        this.catalogAdmin = catalogAdmin;
        this.outletCatalog = outletCatalog;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.auditService = auditService;
    }

    // ---------- categories ----------

    @GetMapping("/categories")
    public List<CategoryDto> categories(@RequestParam(required = false, defaultValue = "false") boolean all) {
        return catalogAdmin.categoryTree(all);
    }

    @PostMapping("/categories")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public ResponseEntity<CategoryDto> createCategory(@AuthenticationPrincipal AppUserPrincipal principal,
                                                      @Valid @RequestBody CategoryInput input) {
        CategoryDto created = catalogAdmin.createCategory(input);
        auditService.recordChange(principal.userId(), "STAFF", "CATEGORY_CREATED",
                "category", String.valueOf(created.id()), null, null, null, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public CategoryDto updateCategory(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @PathVariable Long id, @Valid @RequestBody CategoryInput input) {
        CategoryDto updated = catalogAdmin.updateCategory(id, input);
        auditService.recordChange(principal.userId(), "STAFF", "CATEGORY_UPDATED",
                "category", String.valueOf(id), null, null, null, null);
        return updated;
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public void deleteCategory(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable Long id) {
        catalogAdmin.deactivateCategory(id);
        auditService.recordChange(principal.userId(), "STAFF", "CATEGORY_DEACTIVATED",
                "category", String.valueOf(id), null, null, null, null);
    }

    // ---------- products ----------

    @GetMapping("/products")
    public PagedModel<Product> listProducts(@RequestParam(required = false) String q,
                                            @RequestParam(required = false) Long categoryId,
                                            @PageableDefault(size = 20) Pageable pageable) {
        // entity returned for staff admin list; passwordHash-free catalogue entity
        return new org.springframework.data.web.PagedModel<>(
                productRepository.search(categoryId, q, pageable));
    }

    @PostMapping("/products")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public ResponseEntity<Product> createProduct(@AuthenticationPrincipal AppUserPrincipal principal,
                                                 @Valid @RequestBody ProductInput input) {
        Product created = catalogAdmin.createProduct(input);
        auditService.recordChange(principal.userId(), "STAFF", "PRODUCT_CREATED",
                "product", String.valueOf(created.getId()), null, null, null, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/products/{id}")
    public java.util.Map<String, Object> productDetail(@PathVariable Long id) {
        Product p = outletCatalog.requireProduct(id);
        List<ProductVariant> variants = variantRepository.findByProductIdOrderBySortOrderAscIdAsc(id);
        List<ProductImage> images = outletCatalog.imagesFor(id);
        return java.util.Map.of("product", p, "variants", variants, "images", images);
    }

    /** Cross-outlet price comparison for one product (all-outlet roles only). */
    @GetMapping("/products/{id}/price-comparison")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER')")
    public List<java.util.Map<String, Object>> priceComparison(@PathVariable Long id) {
        return catalogAdmin.priceComparison(id);
    }

    @PutMapping("/products/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public Product updateProduct(@AuthenticationPrincipal AppUserPrincipal principal,
                                 @PathVariable Long id, @Valid @RequestBody ProductInput input) {
        Product updated = catalogAdmin.updateProduct(id, input);
        auditService.recordChange(principal.userId(), "STAFF", "PRODUCT_UPDATED",
                "product", String.valueOf(id), null, null, null, null);
        return updated;
    }

    // ---------- variants ----------

    @PostMapping("/products/{id}/variants")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public ResponseEntity<ProductVariant> createVariant(@AuthenticationPrincipal AppUserPrincipal principal,
                                                        @PathVariable Long id,
                                                        @Valid @RequestBody VariantInput input) {
        ProductVariant created = catalogAdmin.createVariant(id, input);
        auditService.recordChange(principal.userId(), "STAFF", "VARIANT_CREATED",
                "product", String.valueOf(id), null, null, null, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/products/{id}/variants/{variantId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public ProductVariant updateVariant(@AuthenticationPrincipal AppUserPrincipal principal,
                                        @PathVariable Long id, @PathVariable Long variantId,
                                        @Valid @RequestBody VariantInput input) {
        ProductVariant updated = catalogAdmin.updateVariant(id, variantId, input);
        auditService.recordChange(principal.userId(), "STAFF", "VARIANT_UPDATED",
                "product", String.valueOf(id), null, null, null, null);
        return updated;
    }

    @DeleteMapping("/products/{id}/variants/{variantId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public void deactivateVariant(@AuthenticationPrincipal AppUserPrincipal principal,
                                  @PathVariable Long id, @PathVariable Long variantId) {
        catalogAdmin.deactivateVariant(id, variantId);
        auditService.recordChange(principal.userId(), "STAFF", "VARIANT_DEACTIVATED",
                "product", String.valueOf(id), null, null, null, null);
    }

    // ---------- images ----------

    @PostMapping("/products/{id}/images")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public ResponseEntity<java.util.Map<String, Object>> addImage(@AuthenticationPrincipal AppUserPrincipal principal,
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String altText,
            @RequestParam(required = false) Integer sortOrder) throws java.io.IOException {
        ProductImage img = catalogAdmin.addImage(id, file.getBytes(), file.getOriginalFilename(),
                file.getContentType(), altText, sortOrder);
        auditService.recordChange(principal.userId(), "STAFF", "PRODUCT_IMAGE_UPLOADED",
                "product", String.valueOf(id), null, null, null, null);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(java.util.Map.of("id", img.getId(), "imageUrl", img.getImageUrl(),
                        "altText", img.getAltText() == null ? "" : img.getAltText(),
                        "sortOrder", img.getSortOrder(), "primary", img.isPrimary()));
    }

    @DeleteMapping("/products/{id}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('OUTLET_MANAGER')")
    public void removeImage(@AuthenticationPrincipal AppUserPrincipal principal,
                            @PathVariable Long id, @PathVariable Long imageId) {
        catalogAdmin.removeImage(id, imageId);
        auditService.recordChange(principal.userId(), "STAFF", "PRODUCT_IMAGE_REMOVED",
                "product", String.valueOf(id), null, null, null, null);
    }
}
