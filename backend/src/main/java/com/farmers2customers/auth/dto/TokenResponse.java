package com.farmers2customers.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Token pair response per api-contract §Auth (`TokenResponse`), or MFA challenge/enrollment. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TokenResponse(String accessToken, String refreshToken, String tokenType,
                            long expiresIn, UserProfileDto user,
                            Boolean mfaRequired, String challengeToken,
                            Boolean mfaEnrollmentRequired, String mfaEnrollmentToken) {

    public TokenResponse(String accessToken, String refreshToken, String tokenType,
                         long expiresIn, UserProfileDto user) {
        this(accessToken, refreshToken, tokenType, expiresIn, user, null, null, null, null);
    }

    public TokenResponse(String accessToken, String refreshToken, String tokenType,
                         long expiresIn, UserProfileDto user,
                         Boolean mfaRequired, String challengeToken) {
        this(accessToken, refreshToken, tokenType, expiresIn, user, mfaRequired, challengeToken, null, null);
    }

    public static TokenResponse of(String accessToken, String refreshToken,
                                   long expiresInSeconds, UserProfileDto user) {
        return new TokenResponse(accessToken, refreshToken, "Bearer", expiresInSeconds, user, null, null, null, null);
    }

    public static TokenResponse mfaChallenge(String challengeToken, long expiresInSeconds) {
        return new TokenResponse(null, null, "MfaChallenge", expiresInSeconds, null, true, challengeToken, null, null);
    }

    public static TokenResponse mfaEnrollment(String mfaEnrollmentToken, long expiresInSeconds) {
        return new TokenResponse(null, null, "MfaEnrollmentRequired", expiresInSeconds, null, null, null, true, mfaEnrollmentToken);
    }
}
