package com.farmers2customers.store.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.store.dto.BrandConfigDto;
import com.farmers2customers.store.dto.BannerDto;
import com.farmers2customers.store.service.BannerService;
import com.farmers2customers.store.service.BrandService;

import jakarta.validation.Valid;

/**
 * Brand/business identity endpoints (contract §/brand public, §/admin/brand
 * staff). BrandService (backed by the brand_settings table) is owned by the
 * store package; this controller only adapts it to HTTP.
 */
@RestController
public class BrandController {

    private final BrandService brandService;
    private final BannerService bannerService;

    public BrandController(BrandService brandService, BannerService bannerService) {
        this.brandService = brandService;
        this.bannerService = bannerService;
    }

    @GetMapping("/api/v1/brand")
    public BrandConfigDto publicConfig() {
        return brandService.publicConfig();
    }

    @GetMapping("/api/v1/banners")
    public java.util.List<BannerDto> banners() {
        return bannerService.getBanners();
    }

    @GetMapping("/api/v1/admin/brand")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('ADMIN')")
    public BrandConfigDto adminConfig() {
        return brandService.adminConfig();
    }

    @PutMapping("/api/v1/admin/brand")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('BUSINESS_OWNER') or hasRole('ADMIN')")
    public BrandConfigDto update(@Valid @RequestBody BrandConfigDto input) {
        return brandService.update(input);
    }
}
