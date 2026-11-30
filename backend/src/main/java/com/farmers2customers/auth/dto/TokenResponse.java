package com.farmers2customers.auth.dto;

/** Token pair response per api-contract §Auth (`TokenResponse`). */
public record TokenResponse(String accessToken, String refreshToken, String tokenType,
                            long expiresIn, UserProfileDto user) {

    public static TokenResponse of(String accessToken, String refreshToken,
                                   long expiresInSeconds, UserProfileDto user) {
        return new TokenResponse(accessToken, refreshToken, "Bearer", expiresInSeconds, user);
    }
}
