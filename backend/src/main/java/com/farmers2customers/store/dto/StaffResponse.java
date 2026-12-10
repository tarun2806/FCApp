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
        String phone = maskPhone(u.getPhone());
        String name = u.getFullName() == null || u.getFullName().isBlank()
                ? (phone != null ? "Staff " + phone : "Staff #" + u.getId())
                : u.getFullName();
        // Phone-OTP staff may have no email; fall back to the masked phone so
        // the UI always has a human-readable identifier.
        String email = u.getEmail() == null || u.getEmail().isBlank() ? phone : u.getEmail();
        return new StaffResponse(u.getId(), name, email, phone,
                u.getRoles().stream().map(r -> r.getCode()).sorted().toList(),
                storeIds, u.getStatus() == null ? null : u.getStatus().name());
    }

    /** "+919876543210" -> "+91 98••••3210"; shorter numbers keep first/last digits only. */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String p = phone.trim();
        if (p.startsWith("+91") && p.length() >= 10) {
            String national = p.substring(3);
            return "+91 " + national.substring(0, 2) + "••••" + national.substring(national.length() - 4);
        }
        if (p.length() <= 4) {
            return "••••";
        }
        return p.substring(0, Math.min(3, p.length() - 4)) + "••••" + p.substring(p.length() - 4);
    }
}
