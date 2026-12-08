package com.farmers2customers.user.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AddressResponse(Long id, String label, String contactName, String contactPhone,
                              String line1, String line2, String landmark, String area,
                              String city, String state, String pincode,
                              BigDecimal latitude, BigDecimal longitude,
                              boolean isDefault, Instant createdAt, boolean matchedExisting) {

    public static AddressResponse from(com.farmers2customers.user.entity.Address a) {
        return from(a, false);
    }

    public static AddressResponse from(com.farmers2customers.user.entity.Address a, boolean matchedExisting) {
        return new AddressResponse(a.getId(), a.getLabel(), a.getContactName(), a.getContactPhone(),
                a.getLine1(), a.getLine2(), a.getLandmark(), a.getArea(),
                a.getCity(), a.getState(), a.getPincode(),
                a.getLatitude(), a.getLongitude(), a.isDefault(), a.getCreatedAt(), matchedExisting);
    }
}
