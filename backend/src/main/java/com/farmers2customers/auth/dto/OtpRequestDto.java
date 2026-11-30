package com.farmers2customers.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * OTP request. {@code channel} is SMS (default) or EMAIL. The destination is
 * {@code phone} for SMS or {@code email} for EMAIL; channel/destination
 * consistency is validated in OtpService.
 */
public record OtpRequestDto(
        String channel,
        String phone,
        String email) {
}
