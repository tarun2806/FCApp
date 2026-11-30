package com.farmers2customers.user.service;

import java.util.Set;

/** Read-only projection of a user account used by auth and profile flows. */
public record UserAccount(Long id, String userType, String status, String fullName,
                          String phone, String email, String passwordHash, Set<String> roles) {

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }

    public boolean hasRole(String code) {
        return roles != null && roles.contains(code);
    }
}
