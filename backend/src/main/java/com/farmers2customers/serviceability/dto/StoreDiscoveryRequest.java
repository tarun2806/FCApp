package com.farmers2customers.serviceability.dto;

import java.math.BigDecimal;

/**
 * Store discovery request (contract §store-discovery). Exactly one location
 * source is required: latitude+longitude, addressId, or pincode. cartId is an
 * optional ranking hint (cart coverage).
 */
public record StoreDiscoveryRequest(
        BigDecimal latitude,
        BigDecimal longitude,
        Long addressId,
        String pincode,
        Long cartId) {
}
