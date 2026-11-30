package com.farmers2customers.order.dto;

import java.math.BigDecimal;

/** Result of a successful checkout placement. */
public record OrderPlacedDto(String orderNumber, String status, PaymentInfo payment) {

    public record PaymentInfo(String razorpayOrderId, BigDecimal amount, String currency,
                              String keyId) {}
}
