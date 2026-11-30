package com.farmers2customers.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** Refresh-token request body. The httpOnly cookie is the preferred transport;
 *  this body field exists for non-browser clients. */
public record RefreshTokenDto(@NotBlank String refreshToken) {
}
