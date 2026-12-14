package com.farmers2customers.auth.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.auth.dto.OtpRequestDto;
import com.farmers2customers.auth.dto.OtpVerifyDto;
import com.farmers2customers.auth.dto.RefreshTokenDto;
import com.farmers2customers.auth.dto.StaffLoginDto;
import com.farmers2customers.auth.dto.TokenResponse;
import com.farmers2customers.auth.service.OtpService;
import com.farmers2customers.auth.service.ProfileAssembler;
import com.farmers2customers.auth.service.StaffAuthService;
import com.farmers2customers.auth.service.StaffMfaService;
import com.farmers2customers.auth.service.TokenService;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.common.security.SecurityProperties;
import com.farmers2customers.user.service.UserAccountService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * Public auth endpoints per docs/api/api-contract.md §Auth. All responses use
 * the standard error envelope via GlobalExceptionHandler.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final OtpService otpService;
    private final StaffAuthService staffAuthService;
    private final TokenService tokenService;
    private final UserAccountService userAccountService;
    private final ProfileAssembler profileAssembler;
    private final SecurityProperties securityProperties;
    private final StaffMfaService staffMfaService;

    /** Refresh cookie: path-scoped to auth endpoints only, never readable by JS. */
    static final String REFRESH_COOKIE = "f2c_refresh";
    static final String ADMIN_REFRESH_COOKIE = "f2c_admin_refresh";
    private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

    public AuthController(OtpService otpService, StaffAuthService staffAuthService,
                          TokenService tokenService, UserAccountService userAccountService,
                          ProfileAssembler profileAssembler, SecurityProperties securityProperties,
                          StaffMfaService staffMfaService) {
        this.otpService = otpService;
        this.staffAuthService = staffAuthService;
        this.tokenService = tokenService;
        this.userAccountService = userAccountService;
        this.profileAssembler = profileAssembler;
        this.securityProperties = securityProperties;
        this.staffMfaService = staffMfaService;
    }


    @PostMapping("/otp/request")
    public ResponseEntity<Map<String, Object>> requestOtp(@Valid @RequestBody OtpRequestDto dto,
                                                          HttpServletRequest request) {
        String channel = channel(dto.channel());
        // Customer sign-in is mobile-number OTP only; email is a profile
        // field, never a login identity.
        String destination = dto.phone();
        int expiresIn = otpService.requestOtp(channel, destination, clientIp(request), userAgent(request));
        // Always 200 — never reveal whether the destination is registered.
        return ResponseEntity.ok(Map.of("expiresInSeconds", expiresIn));
    }

    @PostMapping("/otp/verify")
    public ResponseEntity<TokenResponse> verifyOtp(@Valid @RequestBody OtpVerifyDto dto,
                                                   HttpServletRequest request, HttpServletResponse response) {
        String channel = channel(dto.channel());
        String destination = dto.phone();
        otpService.verifyOtp(channel, destination, dto.code(), clientIp(request), userAgent(request));
        var user = userAccountService.findOrCreateCustomerByPhone(destination);
        TokenService.IssuedTokens tokens = tokenService.issuePair(user, userAgent(request), clientIp(request));
        setRefreshCookie(response, REFRESH_COOKIE, tokens.refreshToken());
        String bodyRefresh = isWebClient(request) ? null : tokens.refreshToken();
        return ResponseEntity.ok(TokenResponse.of(tokens.accessToken(), bodyRefresh,
                tokens.expiresInSeconds(), profileAssembler.toProfile(user)));
    }

    @PostMapping("/staff/login")
    public ResponseEntity<TokenResponse> staffLogin(@Valid @RequestBody StaffLoginDto dto,
                                                    HttpServletRequest request, HttpServletResponse response) {
        var result = staffAuthService.login(dto.email(), dto.password(), userAgent(request), clientIp(request));
        if (result.mfaRequired()) {
            return ResponseEntity.ok(TokenResponse.mfaChallenge(
                    result.challengeToken(), result.challengeExpiresIn()));
        }
        if (result.mfaEnrollmentRequired()) {
            return ResponseEntity.ok(TokenResponse.mfaEnrollment(
                    result.mfaEnrollmentToken(), result.challengeExpiresIn()));
        }
        setRefreshCookie(response, cookieNameFor(request), result.tokens().refreshToken());
        String bodyRefresh = isWebClient(request) ? null : result.tokens().refreshToken();
        return ResponseEntity.ok(TokenResponse.of(result.tokens().accessToken(), bodyRefresh,
                result.tokens().expiresInSeconds(), profileAssembler.toProfile(result.user())));
    }

    @GetMapping("/staff/mfa/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','MFA_BOOTSTRAP')")
    public ResponseEntity<StaffMfaService.MfaStatus> staffMfaStatus(
            @AuthenticationPrincipal AppUserPrincipal principal) {
        return ResponseEntity.ok(staffMfaService.status(principal.userId()));
    }

    @PostMapping("/staff/mfa/enroll")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','MFA_BOOTSTRAP')")
    public ResponseEntity<StaffMfaService.EnrollResult> enrollStaffMfa(
            @AuthenticationPrincipal AppUserPrincipal principal,
            HttpServletRequest request) {
        return ResponseEntity.ok(staffMfaService.enroll(
                principal.userId(), clientIp(request), userAgent(request)));
    }

    @PostMapping("/staff/mfa/confirm")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER','MFA_BOOTSTRAP')")
    public ResponseEntity<Map<String, Object>> confirmStaffMfa(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestBody Map<String, String> body,
            HttpServletRequest request, HttpServletResponse response) {
        boolean isBootstrap = principal.hasRole("MFA_BOOTSTRAP");
        var res = staffMfaService.confirm(
                principal.userId(), body.get("code"), isBootstrap, clientIp(request), userAgent(request));
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("mfaEnabled", res.mfaEnabled());
        out.put("recoveryCodes", res.recoveryCodes());
        if (res.tokens() != null && res.user() != null) {
            setRefreshCookie(response, cookieNameFor(request), res.tokens().refreshToken());
            out.put("accessToken", res.tokens().accessToken());
            if (!isWebClient(request)) {
                out.put("refreshToken", res.tokens().refreshToken());
            }
            out.put("tokenType", "Bearer");
            out.put("expiresIn", res.tokens().expiresInSeconds());
            out.put("user", profileAssembler.toProfile(res.user()));
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping("/staff/mfa/verify")
    public ResponseEntity<TokenResponse> verifyStaffMfa(
            @RequestBody Map<String, String> body,
            HttpServletRequest request, HttpServletResponse response) {
        var result = staffMfaService.verifyChallenge(
                body.get("challengeToken"), body.get("code"), body.get("recoveryCode"),
                clientIp(request), userAgent(request));
        setRefreshCookie(response, cookieNameFor(request), result.tokens().refreshToken());
        String bodyRefresh = isWebClient(request) ? null : result.tokens().refreshToken();
        return ResponseEntity.ok(TokenResponse.of(result.tokens().accessToken(), bodyRefresh,
                result.tokens().expiresInSeconds(), profileAssembler.toProfile(result.user())));
    }

    @PostMapping("/staff/mfa/disable")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','BUSINESS_OWNER')")
    public ResponseEntity<Map<String, Object>> disableStaffMfa(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestBody Map<String, String> body,
            HttpServletRequest request) {
        staffMfaService.disable(
                principal.userId(), body.get("password"), body.get("code"), body.get("recoveryCode"),
                clientIp(request), userAgent(request));
        return ResponseEntity.ok(Map.of("mfaEnabled", false));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@RequestBody(required = false) RefreshTokenDto dto,
                                                 @CookieValue(value = REFRESH_COOKIE, required = false) String customerCookieToken,
                                                 @CookieValue(value = ADMIN_REFRESH_COOKIE, required = false) String adminCookieToken,
                                                 HttpServletRequest request, HttpServletResponse response) {
        String cookieToken = selectRefreshCookie(request, customerCookieToken, adminCookieToken);
        boolean hasBodyToken = dto != null && dto.refreshToken() != null && !dto.refreshToken().isBlank();
        if (!hasBodyToken) {
            requireTrustedOriginForCookieAuth(request);
        }
        String presented = hasBodyToken ? dto.refreshToken() : cookieToken;
        if (presented == null || presented.isBlank()) {
            throw com.farmers2customers.common.error.ApiException
                    .badRequest(com.farmers2customers.common.error.ErrorCode.VALIDATION_ERROR,
                            "refreshToken is required");
        }
        var result = tokenService.refresh(presented, userAgent(request), clientIp(request));
        // Rotate the cookie too — otherwise the stale cookie triggers reuse
        // detection and revokes the whole session on the next refresh.
        setRefreshCookie(response, cookieNameFor(request), result.tokens().refreshToken());
        String bodyRefresh = isWebClient(request) ? null : result.tokens().refreshToken();
        return ResponseEntity.ok(TokenResponse.of(result.tokens().accessToken(), bodyRefresh,
                result.tokens().expiresInSeconds(), profileAssembler.toProfile(result.user())));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshTokenDto dto,
                                       @CookieValue(value = REFRESH_COOKIE, required = false) String customerCookieToken,
                                       @CookieValue(value = ADMIN_REFRESH_COOKIE, required = false) String adminCookieToken,
                                       HttpServletRequest request, HttpServletResponse response) {
        String cookieToken = selectRefreshCookie(request, customerCookieToken, adminCookieToken);
        boolean hasBodyToken = dto != null && dto.refreshToken() != null && !dto.refreshToken().isBlank();
        if (!hasBodyToken && cookieToken != null && !cookieToken.isBlank()) {
            requireTrustedOriginForCookieAuth(request);
        }
        String presented = hasBodyToken ? dto.refreshToken() : cookieToken;
        if (presented != null && !presented.isBlank()) {
            tokenService.logout(presented, clientIp(request), userAgent(request));
        }
        clearRefreshCookie(response, cookieNameFor(request));
        return ResponseEntity.noContent().build();
    }

    private static boolean isWebClient(HttpServletRequest request) {
        return "web".equalsIgnoreCase(request.getHeader("X-Client-Platform"));
    }

    private static boolean isAdminApp(HttpServletRequest request) {
        return "admin".equalsIgnoreCase(request.getHeader("X-Client-App"));
    }

    private static String cookieNameFor(HttpServletRequest request) {
        return isAdminApp(request) ? ADMIN_REFRESH_COOKIE : REFRESH_COOKIE;
    }

    private static String selectRefreshCookie(HttpServletRequest request,
                                              String customerCookieToken,
                                              String adminCookieToken) {
        if (isAdminApp(request)) {
            return (adminCookieToken != null && !adminCookieToken.isBlank())
                    ? adminCookieToken : customerCookieToken;
        }
        return customerCookieToken;
    }

    private void requireTrustedOriginForCookieAuth(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin != null && !origin.isBlank()
                && !securityProperties.getCors().getAllowedOrigins().contains(origin)) {
            throw com.farmers2customers.common.error.ApiException
                    .forbidden(com.farmers2customers.common.error.ErrorCode.FORBIDDEN,
                            "Untrusted request origin");
        }
    }

    private void setRefreshCookie(HttpServletResponse response, String cookieName, String token) {
        long maxAge = securityProperties.getJwt().getRefreshTokenTtl().toSeconds();
        response.addHeader("Set-Cookie", cookieName + "=" + token
                + "; Path=" + REFRESH_COOKIE_PATH
                + "; HttpOnly; SameSite=Strict; Max-Age=" + maxAge
                + (securityProperties.isCookieSecure() ? "; Secure" : ""));
    }

    private void clearRefreshCookie(HttpServletResponse response, String cookieName) {
        response.addHeader("Set-Cookie", cookieName + "="
                + "; Path=" + REFRESH_COOKIE_PATH
                + "; HttpOnly; SameSite=Strict; Max-Age=0"
                + (securityProperties.isCookieSecure() ? "; Secure" : ""));
    }

    /**
     * Customer OTP channel. Only SMS (mobile number) is accepted — email OTP
     * login was removed; email remains an optional profile/communication
     * field verified through a separate flow.
     */
    private static String channel(String raw) {
        if (raw == null || raw.isBlank()) {
            return OtpService.CHANNEL_SMS;
        }
        String c = raw.trim().toUpperCase();
        if (OtpService.CHANNEL_SMS.equals(c)) {
            return c;
        }
        if (OtpService.CHANNEL_EMAIL.equals(c)) {
            throw com.farmers2customers.common.error.ApiException
                    .badRequest(com.farmers2customers.common.error.ErrorCode.VALIDATION_ERROR,
                            "Email sign-in is not supported. Sign in with your mobile number.");
        }
        throw com.farmers2customers.common.error.ApiException
                .badRequest(com.farmers2customers.common.error.ErrorCode.VALIDATION_ERROR,
                        "channel must be SMS");
    }

    private String clientIp(HttpServletRequest request) {
        // X-Forwarded-For is honored only from configured trusted proxies —
        // same rule as RateLimitFilter, so audit/IP records cannot be spoofed.
        String remote = request.getRemoteAddr();
        if (com.farmers2customers.common.security.TrustedProxyMatcher
                .isTrusted(remote, securityProperties.getTrustedProxies())) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return remote;
    }

    private String userAgent(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        return ua == null ? null : ua.substring(0, Math.min(ua.length(), 255));
    }
}
