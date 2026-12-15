package com.farmers2customers.user.dto;

public record NotificationPrefsDto(
        boolean orderUpdates,
        boolean deliveryUpdates,
        boolean paymentUpdates,
        boolean refundUpdates,
        boolean promotions,
        boolean newProducts,
        boolean announcements,
        boolean supportUpdates,
        boolean marketingConsent) {
}
