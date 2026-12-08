package com.farmers2customers.store.dto;

import java.math.BigDecimal;

/** Admin "test point" request: a coordinate to check against an outlet's zones. */
public record ZoneCheckRequest(
        BigDecimal latitude,
        BigDecimal longitude) {}
