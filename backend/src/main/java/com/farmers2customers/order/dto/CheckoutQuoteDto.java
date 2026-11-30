package com.farmers2customers.order.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Priced cart preview returned by POST /checkout/quote. */
public record CheckoutQuoteDto(
        Long storeId,
        String storeName,
        List<Item> items,
        BigDecimal itemsSubtotal,
        BigDecimal discountTotal,
        BigDecimal deliveryCharge,
        BigDecimal taxTotal,
        BigDecimal grandTotal,
        CouponInfo coupon,
        DeliveryInfo delivery,
        List<String> paymentMethods,
        BigDecimal minOrderValue,
        boolean eligible,
        List<String> issues) {

    public record Item(Long variantId, Long productId, String productName, String variantName,
                       BigDecimal quantity, String unit, BigDecimal unitPrice, BigDecimal lineTotal,
                       BigDecimal taxAmount, String status) {}

    public record CouponInfo(String code, boolean valid) {}

    public record DeliveryInfo(String mode, Integer etaMinutes, Map<String, Object> slot) {}
}
