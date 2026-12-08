package com.farmers2customers.order.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Order list row. */
public record OrderSummaryDto(Long id, String orderNumber, String status, Long storeId,
                              String storeName, BigDecimal totalAmount, String currency,
                              Instant placedAt, int itemCount,
                              String contactName, String contactPhone,
                              String paymentMethod, String paymentStatus,
                              String deliveryStatus) {}
