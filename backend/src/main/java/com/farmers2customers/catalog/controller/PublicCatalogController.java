package com.farmers2customers.catalog.controller;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.catalog.dto.AvailabilityEntryDto;
import com.farmers2customers.catalog.dto.CategoryDto;
import com.farmers2customers.catalog.dto.OutletProductDto;
import com.farmers2customers.catalog.dto.ProductDetailDto;
import com.farmers2customers.catalog.service.CatalogAdminService;
import com.farmers2customers.catalog.service.OutletCatalogService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;

/**
 * Public catalogue reads (contract §catalog/stores): category tree, product
 * detail in an outlet context, outlet-scoped product list and bulk
 * availability. All endpoints are permitAll in SecurityConfig.
 */
@RestController
@RequestMapping("/api/v1")
public class PublicCatalogController {

    /** Roles allowed to see inactive categories via ?all=true. */
    private static final Set<String> STAFF_ROLES = Set.of(
            "SUPER_ADMIN", "BUSINESS_OWNER", "ADMIN", "OUTLET_MANAGER",
            "INVENTORY_STAFF", "ORDER_STAFF", "SUPPORT_STAFF", "FINANCE_STAFF");

    private final CatalogAdminService catalogAdmin;
    private final OutletCatalogService outletCatalog;
    private final org.springframework.core.env.Environment springEnv;
    private final String envLabel;

    public PublicCatalogController(CatalogAdminService catalogAdmin, OutletCatalogService outletCatalog,
                                   org.springframework.core.env.Environment springEnv,
                                   @org.springframework.beans.factory.annotation.Value("${f2c.env-label:dev}") String envLabel) {
        this.catalogAdmin = catalogAdmin;
        this.outletCatalog = outletCatalog;
        this.springEnv = springEnv;
        this.envLabel = envLabel;
    }

    /**
     * Non-sensitive environment identity so tooling (E2E fixture seeding) can
     * prove it is talking to a disposable backend, not just a familiar port.
     * Exposes only the label and active Spring profiles — no DB details.
     */
    @GetMapping("/environment")
    public Map<String, Object> environment() {
        return Map.of("env", envLabel, "profiles", String.join(",", springEnv.getActiveProfiles()));
    }

    @GetMapping("/categories")
    public List<CategoryDto> categories(@RequestParam(required = false, defaultValue = "false") boolean all,
                                        @AuthenticationPrincipal AppUserPrincipal principal) {
        boolean includeInactive = all && principal != null && principal.roles() != null
                && principal.roles().stream().anyMatch(STAFF_ROLES::contains);
        return catalogAdmin.categoryTree(includeInactive);
    }

    @GetMapping("/products/{slug}")
    public ProductDetailDto productDetail(@PathVariable String slug,
                                          @RequestParam Long storeId) {
        return outletCatalog.productDetail(slug, storeId);
    }

    @GetMapping("/stores/{storeId}/products")
    public Page<OutletProductDto> outletProducts(@PathVariable Long storeId,
                                                 @RequestParam(required = false) Long categoryId,
                                                 @RequestParam(required = false) String q,
                                                 @RequestParam(required = false) String availability,
                                                 @RequestParam(required = false) BigDecimal minPrice,
                                                 @RequestParam(required = false) BigDecimal maxPrice,
                                                 @RequestParam(required = false) String sort,
                                                 @PageableDefault(size = 20) Pageable pageable) {
        return outletCatalog.outletProducts(storeId, categoryId, q, availability,
                minPrice, maxPrice, sort, pageable);
    }

    @GetMapping("/stores/{storeId}/availability")
    public Map<String, Object> availability(@PathVariable Long storeId,
                                            @RequestParam String variantIds) {
        List<Long> ids;
        try {
            ids = Arrays.stream(variantIds.split(","))
                    .map(String::trim).filter(s -> !s.isEmpty())
                    .map(Long::valueOf).toList();
        } catch (NumberFormatException e) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "variantIds must be a comma-separated list of integers");
        }
        List<AvailabilityEntryDto> items = outletCatalog.availability(storeId, ids);
        return Map.of("storeId", storeId, "items", items);
    }
}
