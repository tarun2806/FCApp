package com.farmers2customers.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * OTP verify. {@code channel} is SMS (default) or EMAIL; destination is
 * {@code phone} or {@code email} accordingly. Code must be 6 digits.
 */
public record OtpVerifyDto(
        String channel,
        String phone,
        String email,
        @NotBlank(message = "OTP code is required")
        @Size(min = 6, max = 6, message = "OTP must be 6 digits")
        @Pattern(regexp = "^\\d{6}$", message = "OTP must be 6 digits")
        String code) {
}
