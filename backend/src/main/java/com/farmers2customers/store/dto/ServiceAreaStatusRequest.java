package com.farmers2customers.store.dto;

import jakarta.validation.constraints.NotNull;

public record ServiceAreaStatusRequest(@NotNull Boolean active) {
}
