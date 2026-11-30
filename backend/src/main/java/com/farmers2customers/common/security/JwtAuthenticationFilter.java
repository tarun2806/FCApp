package com.farmers2customers.common.security;

import java.io.IOException;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import tools.jackson.databind.ObjectMapper;
import com.farmers2customers.common.error.ErrorResponse;
import com.nimbusds.jwt.JWTClaimsSet;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Validates Bearer JWTs and populates the SecurityContext with an
 * {@link AppUserPrincipal}. Signature, issuer, audience and expiry are verified
 * by {@link JwtTokenProvider}; user status is enforced separately per request.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider, ObjectMapper objectMapper) {
        this.tokenProvider = tokenProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            try {
                JWTClaimsSet claims = tokenProvider.verify(header.substring(7));
                AppUserPrincipal principal = toPrincipal(claims);
                var auth = new UsernamePasswordAuthenticationToken(
                        principal, null, authorities(principal));
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (JwtTokenProvider.TokenValidationException e) {
                writeUnauthorized(response, e.getMessage());
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private AppUserPrincipal toPrincipal(JWTClaimsSet claims) {
        Long userId = Long.valueOf(claims.getSubject());
        String userType;
        try {
            userType = claims.getStringClaim("userType");
        } catch (java.text.ParseException e) {
            userType = null;
        }
        Object rolesClaim = claims.getClaim("roles");
        Set<String> roles = rolesClaim instanceof List<?> list
                ? list.stream().map(String::valueOf).collect(java.util.stream.Collectors.toSet())
                : Set.of();
        return new AppUserPrincipal(userId, userType, roles);
    }

    private List<SimpleGrantedAuthority> authorities(AppUserPrincipal principal) {
        return principal.roles().stream()
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                .toList();
    }

    private void writeUnauthorized(HttpServletResponse response, String detail) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ErrorResponse.of(
                401, "Unauthorized", detail, "TOKEN_INVALID"));
    }
}
