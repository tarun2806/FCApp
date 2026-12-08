package com.farmers2customers.store.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Admin write payload for a delivery zone. {@code boundary} is a GeoJSON
 * Polygon string ({"type":"Polygon","coordinates":[[[lng,lat],...]]}, ring
 * closed); it is fully validated server-side before persistence.
 */
public record DeliveryZoneInput(
        @NotBlank @Size(max = 150) String name,
        @NotNull String boundary,
        Boolean active,
        @Min(1) Integer priority) {}
