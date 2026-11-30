package com.farmers2customers.store.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record StaffInput(
        @NotBlank String fullName,
        @NotBlank String email,
        String password,
        @NotNull java.util.List<String> roles,
        @NotNull java.util.List<Long> storeIds,
        String status) {
}
