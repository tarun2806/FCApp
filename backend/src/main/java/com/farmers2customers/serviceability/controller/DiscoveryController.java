package com.farmers2customers.serviceability.controller;

import java.math.BigDecimal;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.serviceability.dto.StoreDiscoveryRequest;
import com.farmers2customers.serviceability.dto.StoreDiscoveryResponse;
import com.farmers2customers.serviceability.service.StoreDiscoveryService;

import jakarta.validation.Valid;

/**
 * Outlet discovery endpoints (contract §store-discovery / §serviceability).
 * POST /store-discovery is the canonical endpoint and is permitAll; saved
 * addressId resolution requires an authenticated caller.
 */
@RestController
@RequestMapping("/api/v1")
public class DiscoveryController {

    private final StoreDiscoveryService discoveryService;

    public DiscoveryController(StoreDiscoveryService discoveryService) {
        this.discoveryService = discoveryService;
    }

    @PostMapping("/store-discovery")
    public StoreDiscoveryResponse discover(@Valid @RequestBody StoreDiscoveryRequest req,
                                           @AuthenticationPrincipal AppUserPrincipal principal) {
        return discoveryService.discover(req, principal == null ? null : principal.userId());
    }

    /** Compatibility alias: coordinate form of store-discovery. */
    @GetMapping("/serviceability")
    public StoreDiscoveryResponse serviceability(@RequestParam BigDecimal lat,
                                                 @RequestParam BigDecimal lng) {
        return discoveryService.discoverByCoords(lat, lng);
    }

    /** Discovery for a saved address — caller must own the address. */
    @GetMapping("/serviceability/address/{addressId}")
    public StoreDiscoveryResponse serviceabilityForAddress(@PathVariable Long addressId,
                                                           @AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal == null) {
            throw ApiException.unauthorized(ErrorCode.UNAUTHENTICATED, "Authentication required");
        }
        return discoveryService.discoverForAddress(principal.userId(), addressId);
    }
}
