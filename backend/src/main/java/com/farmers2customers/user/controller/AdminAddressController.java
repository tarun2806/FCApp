package com.farmers2customers.user.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.user.dto.AddressDedupeReport;
import com.farmers2customers.user.service.AddressService;

/** Platform-level address maintenance — dry-run by default. */
@RestController
@RequestMapping("/api/v1/admin/users/{userId}/addresses")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminAddressController {

    private final AddressService addressService;

    public AdminAddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    /**
     * Finds and consolidates duplicate saved addresses for one customer.
     * dryRun=true (default) reports what would change without mutating.
     */
    @PostMapping("/dedupe")
    public AddressDedupeReport dedupe(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @PathVariable Long userId,
                                      @RequestParam(defaultValue = "true") boolean dryRun) {
        return addressService.dedupeForUser(userId, dryRun, principal.userId());
    }
}
