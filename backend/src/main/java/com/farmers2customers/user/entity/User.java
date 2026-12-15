package com.farmers2customers.user.entity;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Maps the {@code users} table. Roles are stored in the {@code user_roles}
 * join table (managed by Hibernate as a collection of role codes — the codes
 * are the stable identifiers used in JWT claims and authorization).
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "user_type", nullable = false, length = 20)
    private UserType userType;

    @Column(name = "full_name", length = 150)
    private String fullName;

    @Column(length = 20, unique = true)
    private String phone;

    @Column(name = "phone_verified_at")
    private Instant phoneVerifiedAt;

    @Column(length = 190, unique = true)
    private String email;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Column(name = "mfa_enabled", nullable = false)
    private boolean mfaEnabled = false;

    @Column(name = "mfa_secret_enc", length = 512)
    private String mfaSecretEnc;

    @Column(name = "mfa_pending_secret_enc", length = 512)
    private String mfaPendingSecretEnc;

    @Column(name = "mfa_last_used_step")
    private Long mfaLastUsedStep;

    @Column(name = "mfa_enrolled_at")
    private Instant mfaEnrolledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "marketing_consent", nullable = false)
    private boolean marketingConsent = false;

    @Column(name = "notify_order_updates", nullable = false)
    private boolean notifyOrderUpdates = true;

    @Column(name = "notify_delivery_updates", nullable = false)
    private boolean notifyDeliveryUpdates = true;

    @Column(name = "notify_payment_updates", nullable = false)
    private boolean notifyPaymentUpdates = true;

    @Column(name = "notify_refund_updates", nullable = false)
    private boolean notifyRefundUpdates = true;

    @Column(name = "notify_promotions", nullable = false)
    private boolean notifyPromotions = false;

    @Column(name = "notify_new_products", nullable = false)
    private boolean notifyNewProducts = false;

    @Column(name = "notify_announcements", nullable = false)
    private boolean notifyAnnouncements = true;

    @Column(name = "notify_support_updates", nullable = false)
    private boolean notifySupportUpdates = true;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    protected User() {}

    public User(UserType userType) {
        this.userType = userType;
    }

    public Long getId() { return id; }
    public UserType getUserType() { return userType; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public Instant getPhoneVerifiedAt() { return phoneVerifiedAt; }
    public void setPhoneVerifiedAt(Instant phoneVerifiedAt) { this.phoneVerifiedAt = phoneVerifiedAt; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public void setEmailVerifiedAt(Instant emailVerifiedAt) { this.emailVerifiedAt = emailVerifiedAt; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public boolean isMfaEnabled() { return mfaEnabled; }
    public void setMfaEnabled(boolean mfaEnabled) { this.mfaEnabled = mfaEnabled; }
    public String getMfaSecretEnc() { return mfaSecretEnc; }
    public void setMfaSecretEnc(String mfaSecretEnc) { this.mfaSecretEnc = mfaSecretEnc; }
    public String getMfaPendingSecretEnc() { return mfaPendingSecretEnc; }
    public void setMfaPendingSecretEnc(String mfaPendingSecretEnc) { this.mfaPendingSecretEnc = mfaPendingSecretEnc; }
    public Long getMfaLastUsedStep() { return mfaLastUsedStep; }
    public void setMfaLastUsedStep(Long mfaLastUsedStep) { this.mfaLastUsedStep = mfaLastUsedStep; }
    public Instant getMfaEnrolledAt() { return mfaEnrolledAt; }
    public void setMfaEnrolledAt(Instant mfaEnrolledAt) { this.mfaEnrolledAt = mfaEnrolledAt; }
    public UserStatus getStatus() { return status; }
    public void setStatus(UserStatus status) { this.status = status; }
    public boolean isMarketingConsent() { return marketingConsent; }
    public void setMarketingConsent(boolean marketingConsent) { this.marketingConsent = marketingConsent; }
    public boolean isNotifyOrderUpdates() { return notifyOrderUpdates; }
    public void setNotifyOrderUpdates(boolean v) { notifyOrderUpdates = v; }
    public boolean isNotifyDeliveryUpdates() { return notifyDeliveryUpdates; }
    public void setNotifyDeliveryUpdates(boolean v) { notifyDeliveryUpdates = v; }
    public boolean isNotifyPaymentUpdates() { return notifyPaymentUpdates; }
    public void setNotifyPaymentUpdates(boolean v) { notifyPaymentUpdates = v; }
    public boolean isNotifyRefundUpdates() { return notifyRefundUpdates; }
    public void setNotifyRefundUpdates(boolean v) { notifyRefundUpdates = v; }
    public boolean isNotifyPromotions() { return notifyPromotions; }
    public void setNotifyPromotions(boolean v) { notifyPromotions = v; }
    public boolean isNotifyNewProducts() { return notifyNewProducts; }
    public void setNotifyNewProducts(boolean v) { notifyNewProducts = v; }
    public boolean isNotifyAnnouncements() { return notifyAnnouncements; }
    public void setNotifyAnnouncements(boolean v) { notifyAnnouncements = v; }
    public boolean isNotifySupportUpdates() { return notifySupportUpdates; }
    public void setNotifySupportUpdates(boolean v) { notifySupportUpdates = v; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
    public Set<Role> getRoles() { return roles; }
    public void addRole(Role role) { roles.add(role); }
    public void removeRole(Role role) { roles.remove(role); }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }
}
