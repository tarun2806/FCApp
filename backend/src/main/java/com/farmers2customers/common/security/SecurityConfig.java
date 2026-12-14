package com.farmers2customers.common.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import tools.jackson.databind.ObjectMapper;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.common.error.ErrorResponse;

/**
 * Stateless JWT security. CSRF is disabled deliberately: the API is
 * bearer-token only (no cookie-based authentication for mutating endpoints),
 * per security-architecture.md §4. CORS is an explicit per-environment allow-list.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final RateLimitFilter rateLimitFilter;
    private final SecurityProperties properties;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtFilter, RateLimitFilter rateLimitFilter,
                          SecurityProperties properties, ObjectMapper objectMapper) {
        this.jwtFilter = jwtFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/error", "/actuator/health", "/actuator/health/**").permitAll()
                    .requestMatchers("/api/v1/auth/staff/mfa/enroll",
                            "/api/v1/auth/staff/mfa/confirm",
                            "/api/v1/auth/staff/mfa/status").hasAnyRole("SUPER_ADMIN", "BUSINESS_OWNER", "MFA_BOOTSTRAP")
                    .requestMatchers("/api/v1/auth/staff/mfa/disable").hasAnyRole("SUPER_ADMIN", "BUSINESS_OWNER")
                    .requestMatchers("/api/v1/auth/**").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/v1/brand", "/api/v1/banners", "/api/v1/categories",
                            "/api/v1/products/**", "/api/v1/stores", "/api/v1/stores/*",
                            "/api/v1/stores/*/products", "/api/v1/stores/*/availability",
                            "/api/v1/stores/*/config",
                            "/api/v1/serviceability", "/api/v1/environment").permitAll()
                    // Geocoding proxy: public (guest checkout needs search too),
                    // rate-limited per IP in RateLimitFilter, provider key stays
                    // server-side.
                    .requestMatchers(HttpMethod.GET, "/api/v1/geo/search",
                            "/api/v1/geo/reverse").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/v1/store-discovery").permitAll()
                    // guest carts: permitAll at the filter; CartController requires
                    // either an authenticated principal or a valid X-Guest-Token
                    .requestMatchers("/api/v1/cart/**").permitAll()
                    // product images are public catalogue assets; other /uploads
                    // content (import previews etc.) stays authenticated
                    .requestMatchers(HttpMethod.GET, "/uploads/products/**").permitAll()
                    // provider webhooks: public path, signature-verified in the handler
                    .requestMatchers(HttpMethod.POST, "/api/v1/webhooks/**").permitAll()
                    // delivery feedback: public path, authorized by the expiring
                    // unguessable token in the emailed link (validated in handler)
                    .requestMatchers("/api/v1/feedback/**").permitAll()
                    // Admin namespace is staff-only at the filter level too —
                    // rejects CUSTOMER tokens before controller validation runs.
                    .requestMatchers("/api/v1/admin/**").hasAnyRole(
                            "SUPER_ADMIN", "BUSINESS_OWNER", "OUTLET_MANAGER",
                            "ORDER_STAFF", "INVENTORY_STAFF", "SUPPORT_STAFF", "FINANCE_STAFF",
                            "DISPATCHER", "SUPPORT_AGENT")
                    .anyRequest().authenticated())
            .exceptionHandling(ex -> ex
                    .authenticationEntryPoint((req, res, e) -> writeError(res,
                            HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication required",
                            ErrorCode.UNAUTHENTICATED.name()))
                    .accessDeniedHandler((req, res, e) -> writeError(res,
                            HttpStatus.FORBIDDEN, "Forbidden", "Access denied", ErrorCode.FORBIDDEN.name())))
            .headers(headers -> headers
                    .contentTypeOptions(opt -> {})
                    .frameOptions(fo -> fo.deny())
                    // HSTS only on HTTPS requests — local plain-HTTP dev must not
                    // pin browsers to https://localhost.
                    .httpStrictTransportSecurity(hsts -> hsts.requestMatcher(
                            (jakarta.servlet.http.HttpServletRequest req) -> req.isSecure()))
                    .referrerPolicy(rp -> rp.policy(
                            org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter
                                    .ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                    .permissionsPolicyHeader(pp -> {}))
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private void writeError(jakarta.servlet.http.HttpServletResponse res, HttpStatus status,
                            String title, String detail, String code) throws java.io.IOException {
        res.setStatus(status.value());
        res.setContentType("application/json");
        objectMapper.writeValue(res.getWriter(), ErrorResponse.of(status.value(), title, detail, code));
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(properties.getCors().getAllowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Request-Id",
                "Idempotency-Key", "X-Guest-Token", "X-Client-Platform", "X-Client-App"));
        config.setExposedHeaders(List.of("X-Request-Id", "RateLimit-Limit", "RateLimit-Remaining", "RateLimit-Reset", "Retry-After"));
        // Required for the httpOnly web refresh cookie; origins are an explicit allow-list.
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
