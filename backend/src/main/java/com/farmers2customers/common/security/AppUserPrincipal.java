package com.farmers2customers.common.security;

import java.util.Set;

/**
 * Authenticated principal carried in the Spring Security context and as the
 * JWT subject claims. {@code userType} is CUSTOMER or STAFF; {@code roles}
 * are the stable role codes (e.g. SUPER_ADMIN, OUTLET_MANAGER) also embedded
 * as {@code ROLE_*} authorities.
 */
public record AppUserPrincipal(Long userId, String userType, Set<String> roles) {

    public boolean hasRole(String code) {
        return roles != null && roles.contains(code);
    }
}
