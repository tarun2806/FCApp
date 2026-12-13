package com.farmers2customers.common.security;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import tools.jackson.databind.ObjectMapper;
import com.farmers2customers.common.error.ErrorResponse;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Rate limiter for unauthenticated auth endpoints (/api/v1/auth/**).
 * Per SECURITY_ARCHITECTURE §5: 5/min/IP on login & OTP verify, 10/hour/IP on
 * OTP request. Delegates counting to {@link RateLimiter} — in-memory by
 * default, Redis-backed when f2c.security.rate-limit-backend=redis for
 * horizontally scaled deployments.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String AUTH_PREFIX = "/api/v1/auth/";
    private static final String CART_PREFIX = "/api/v1/cart";
    private static final String GEO_PREFIX = "/api/v1/geo/";
    private static final String STORE_DISCOVERY_PATH = "/api/v1/store-discovery";

    private final SecurityProperties properties;
    private final ObjectMapper objectMapper;
    private final RateLimiter rateLimiter;

    public RateLimitFilter(SecurityProperties properties, ObjectMapper objectMapper, RateLimiter rateLimiter) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.rateLimiter = rateLimiter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.isRateLimitEnabled()) {
            return true;
        }
        String uri = request.getRequestURI();
        if (uri.startsWith(AUTH_PREFIX)) {
            return false;
        }
        // Geocoding proxy is permitAll (guests search before logging in) —
        // throttle per IP so search-as-you-type cannot become an open relay
        // to the upstream provider quota.
        if (uri.startsWith(GEO_PREFIX)) {
            return false;
        }
        if (uri.equals(STORE_DISCOVERY_PATH) || uri.equals("/api/v1/admin/mcp")) {
            return false;
        }
        // Guest carts are unauthenticated (X-Guest-Token capability) — throttle
        // them per IP. Authenticated cart calls carry a Bearer token and are
        // already behind auth; they skip this bucket.
        return !(isCartPath(uri) && request.getHeader("Authorization") == null);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri.startsWith(GEO_PREFIX)) {
            // Debounced search-as-you-type: a human typing continuously for a
            // minute stays well under this; scripted abuse does not.
            Limit geoLimit = new Limit("geo-search", 300, 60);
            if (!allow(request, response, geoLimit)) {
                return;
            }
            chain.doFilter(request, response);
            return;
        }
        if (uri.equals("/api/v1/admin/mcp")) {
            Limit mcpLimit = new Limit("admin-mcp", 60, 60);
            if (!allow(request, response, mcpLimit)) {
                return;
            }
            chain.doFilter(request, response);
            return;
        }
        if (uri.equals(STORE_DISCOVERY_PATH)) {
            // Public store-discovery (anonymous + authenticated): generous per-IP
            // cap preserves normal location picking while preventing scraping.
            Limit discoveryLimit = new Limit("store-discovery", 60, 60);
            if (!allow(request, response, discoveryLimit)) {
                return;
            }
            chain.doFilter(request, response);
            return;
        }
        if (isCartPath(uri)) {
            // Generous bucket: guest cart traffic is low-frequency; this only
            // stops scripted abuse of the unauthenticated cart surface.
            Limit guestLimit = new Limit("guest-cart", 300, 3600);
            if (!allow(request, response, guestLimit)) {
                return;
            }
            chain.doFilter(request, response);
            return;
        }
        String path = uri.substring(AUTH_PREFIX.length());
        // Separate buckets per endpoint (SEC-03): OTP verify and staff login no
        // longer share a budget, so attacks on one surface cannot starve the
        // other or a shared-IP user population.
        Limit limit = switch (path) {
            case "otp/request" -> new Limit("otp-request", 10, 3600);
            case "otp/verify" -> new Limit("otp-verify", 5, 60);
            case "staff/login" -> new Limit("staff-login", 5, 60);
            case "staff/mfa/verify", "staff/mfa/confirm" -> new Limit("staff-mfa-verify", 10, 60);
            case "refresh", "logout" -> new Limit("auth-refresh", 60, 3600);
            default -> null;
        };
        if (limit == null) {
            chain.doFilter(request, response);
            return;
        }
        if (allow(request, response, limit)) {
            chain.doFilter(request, response);
        }
    }

    /** Acquires the bucket and writes 429 + rate-limit headers on denial. */
    private boolean allow(HttpServletRequest request, HttpServletResponse response, Limit limit)
            throws IOException {
        RateLimiter.Result result = rateLimiter.tryAcquireStrict(
                clientIp(request) + "|" + limit.name(), limit.maxRequests(), limit.windowSeconds());
        if (!result.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Retry-After", String.valueOf(result.retryAfterSeconds()));
            response.setHeader("RateLimit-Limit", String.valueOf(limit.maxRequests()));
            response.setHeader("RateLimit-Remaining", "0");
            response.setHeader("RateLimit-Reset", String.valueOf(result.resetEpochSeconds()));
            objectMapper.writeValue(response.getWriter(), ErrorResponse.of(
                    429, "Too Many Requests", "Rate limit exceeded. Try again later.", "RATE_LIMITED"));
            return false;
        }
        response.setHeader("RateLimit-Limit", String.valueOf(limit.maxRequests()));
        response.setHeader("RateLimit-Remaining", String.valueOf(result.remaining()));
        response.setHeader("RateLimit-Reset", String.valueOf(result.resetEpochSeconds()));
        return true;
    }

    /**
     * Client IP: X-Forwarded-For is honored ONLY when the direct peer is a
     * configured trusted proxy (ALB/ingress). Otherwise the peer address is
     * used — a spoofed XFF header cannot shift the rate-limit identity.
     */
    private String clientIp(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (TrustedProxyMatcher.isTrusted(remote, properties.getTrustedProxies())) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return remote;
    }

    /** Matches /api/v1/cart exactly and /api/v1/cart/<anything>, nothing else. */
    private static boolean isCartPath(String uri) {
        return uri.equals(CART_PREFIX) || uri.startsWith(CART_PREFIX + "/");
    }

    private record Limit(String name, int maxRequests, int windowSeconds) {}
}
