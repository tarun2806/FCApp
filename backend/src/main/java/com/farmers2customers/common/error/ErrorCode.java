package com.farmers2customers.common.error;

/** Stable machine-readable error codes returned in the API error envelope. */
public enum ErrorCode {
    VALIDATION_ERROR,
    UNAUTHENTICATED,
    FORBIDDEN,
    NOT_FOUND,
    CONFLICT,
    INVALID_CREDENTIALS,
    ACCOUNT_DISABLED,
    OTP_INVALID,
    OTP_EXPIRED,
    OTP_ATTEMPTS_EXCEEDED,
    OTP_RATE_LIMITED,
    TOKEN_INVALID,
    TOKEN_EXPIRED,
    REFRESH_TOKEN_REUSE,
    RATE_LIMITED,
    METHOD_NOT_ALLOWED,
    PAYLOAD_TOO_LARGE,
    INTERNAL_ERROR,
    SERVICE_UNAVAILABLE
}
