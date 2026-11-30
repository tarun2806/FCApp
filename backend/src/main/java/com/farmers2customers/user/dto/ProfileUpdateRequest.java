package com.farmers2customers.user.dto;

public record ProfileUpdateRequest(String fullName, String email, Boolean marketingConsent) {
}
