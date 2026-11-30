package com.farmers2customers.user.service;

import java.util.Optional;

public interface UserAccountService {

    Optional<UserAccount> findByPhone(String phone);

    Optional<UserAccount> findByEmail(String email);

    Optional<UserAccount> findById(Long id);

    /**
     * Returns the customer account for the phone, creating one with the
     * CUSTOMER role on first verified OTP login. Marks the phone verified.
     */
    UserAccount findOrCreateCustomerByPhone(String phone);

    /**
     * Returns the customer account for a <b>verified</b> email, creating one
     * with the CUSTOMER role on first successful email-OTP login. An email
     * that exists but is unverified is rejected — email OTP must never be a
     * backdoor into a phone-based account (account-takeover guard).
     */
    UserAccount findOrCreateCustomerByEmail(String email);

    /** Records a DPDP consent grant/revocation for the user. */
    void recordConsent(Long userId, String consentType, boolean granted, String source, String ipAddress);

    /** Updates last-login timestamp. */
    void touchLastLogin(Long userId);

    /**
     * Updates mutable profile fields (fullName, email, marketingConsent).
     * Email uniqueness is enforced; returns the updated account.
     */
    UserAccount updateProfile(Long userId, String fullName, String email, Boolean marketingConsent);

    /** DPDP account-deletion request: marks the account DELETED. */
    void requestAccountDeletion(Long userId);

    /** Customer notification preferences (transactional + optional categories). */
    com.farmers2customers.user.dto.NotificationPrefsDto notificationPrefs(Long userId);

    /** Updates notification preferences; returns the stored values. */
    com.farmers2customers.user.dto.NotificationPrefsDto updateNotificationPrefs(
            Long userId, com.farmers2customers.user.dto.NotificationPrefsUpdate req);
}
