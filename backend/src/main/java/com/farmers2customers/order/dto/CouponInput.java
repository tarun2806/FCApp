package com.farmers2customers.order.dto;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Admin coupon create/update payload. */
public record CouponInput(
        @NotBlank String code,
        String description,
        @NotBlank String discountType,
        @NotNull BigDecimal discountValue,
        BigDecimal maxDiscount,
        BigDecimal minOrderValue,
        Integer usageLimit,
        Integer perUserLimit,
        Long storeId,
        Instant startsAt,
        Instant endsAt,
        Boolean isActive) {}
