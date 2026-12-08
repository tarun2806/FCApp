package com.farmers2customers.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * OTP request. Customer sign-in is SMS (mobile number) only — {@code channel}
 * defaults to SMS and EMAIL is rejected by the controller. The destination is
 * {@code phone}; channel/destination consistency is validated in OtpService.
 */
public record OtpRequestDto(
        String channel,
        String phone,
        String email) {
}
