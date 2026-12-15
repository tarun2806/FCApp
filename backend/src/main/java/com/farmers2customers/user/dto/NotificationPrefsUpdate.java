package com.farmers2customers.user.dto;

import jakarta.validation.constraints.NotNull;

public record NotificationPrefsUpdate(
        @NotNull Boolean orderUpdates,
        @NotNull Boolean deliveryUpdates,
        @NotNull Boolean paymentUpdates,
        @NotNull Boolean refundUpdates,
        @NotNull Boolean promotions,
        @NotNull Boolean newProducts,
        @NotNull Boolean announcements,
        @NotNull Boolean supportUpdates) {
}
