package com.farmers2customers.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Staff (email + password) login request per api-contract §Auth. */
public record StaffLoginDto(
        @NotBlank @Email @Size(max = 190) String email,
        @NotBlank @Size(max = 255) String password) {
}
