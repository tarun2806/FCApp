package com.farmers2customers.store.dto;

import java.util.List;

import com.farmers2customers.user.entity.User;

public record StaffResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        List<String> roles,
        List<Long> storeIds,
        String status) {

    public static StaffResponse from(User u, List<Long> storeIds) {
        return new StaffResponse(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(),
                u.getRoles().stream().map(r -> r.getCode()).sorted().toList(),
                storeIds, u.getStatus() == null ? null : u.getStatus().name());
    }
}
