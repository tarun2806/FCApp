package com.farmers2customers.geo.provider;

/**
 * Provider-level failure (timeout, HTTP error, rate limit, malformed
 * response). The controller maps this to a graceful 503/429 — the address
 * workflow must degrade, never 500.
 */
public class GeoProviderException extends Exception {

    public enum Kind { UNAVAILABLE, RATE_LIMITED }

    private final Kind kind;

    public GeoProviderException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public GeoProviderException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() { return kind; }
}
