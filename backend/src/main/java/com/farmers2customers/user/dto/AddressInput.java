package com.farmers2customers.user.dto;

import java.math.BigDecimal;

public record AddressInput(String label, String contactName, String contactPhone,
                           String line1, String line2, String landmark, String area,
                           String city, String state, String pincode,
                           BigDecimal latitude, BigDecimal longitude, Boolean isDefault) {
}
