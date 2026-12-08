package com.farmers2customers.auth.dto;

import java.util.List;
import java.util.Set;

/** Authenticated-user profile embedded in {@link TokenResponse} and returned
 *  by GET/PATCH /users/me (api-contract §Auth, §users). */
public record UserProfileDto(Long id, String userType, String fullName,
                             String phone, String email,
                             Set<String> roles, List<Long> storeIds,
                             Boolean emailVerified) {
}
