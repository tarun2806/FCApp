package com.farmers2customers.order.dto;

import jakarta.validation.constraints.NotNull;

/** Checkout request: delivery address + payment/delivery choices. */
public record CheckoutRequestDto(
        @NotNull Long addressId,
        String couponCode,
        @NotNull String paymentMethod,
        String deliveryMode,
        Long slotId,
        String customerNote) {}
