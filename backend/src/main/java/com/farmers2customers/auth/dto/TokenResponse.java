package com.farmers2customers.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Token pair response per api-contract §Auth (`TokenResponse`), or MFA challenge. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TokenResponse(String accessToken, String refreshToken, String tokenType,
                            long expiresIn, UserProfileDto user,
                            Boolean mfaRequired, String challengeToken) {

    public TokenResponse(String accessToken, String refreshToken, String tokenType,
                         long expiresIn, UserProfileDto user) {
        this(accessToken, refreshToken, tokenType, expiresIn, user, null, null);
    }

    public static TokenResponse of(String accessToken, String refreshToken,
                                   long expiresInSeconds, UserProfileDto user) {
        return new TokenResponse(accessToken, refreshToken, "Bearer", expiresInSeconds, user, null, null);
    }

    public static TokenResponse mfaChallenge(String challengeToken, long expiresInSeconds) {
        return new TokenResponse(null, null, "MfaChallenge", expiresInSeconds, null, true, challengeToken);
    }
}
