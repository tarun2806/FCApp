package com.farmers2customers.user.service;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.auth.repository.RefreshTokenRepository;
import com.farmers2customers.cart.repository.CartRepository;
import com.farmers2customers.cart.repository.WishlistRepository;
import com.farmers2customers.common.audit.AuditService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.notification.repository.DeviceTokenRepository;
import com.farmers2customers.user.entity.ConsentRecord;
import com.farmers2customers.user.entity.Role;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.entity.UserStatus;
import com.farmers2customers.user.entity.UserType;
import com.farmers2customers.user.repository.AddressRepository;
import com.farmers2customers.user.repository.ConsentRecordRepository;
import com.farmers2customers.user.repository.RoleRepository;
import com.farmers2customers.user.repository.UserRepository;

import jakarta.persistence.EntityNotFoundException;

@Service
@Transactional(readOnly = true)
public class UserAccountServiceImpl implements UserAccountService {

    public static final String ROLE_CUSTOMER = "CUSTOMER";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ConsentRecordRepository consentRepository;
    private final com.farmers2customers.common.event.DomainEvents domainEvents;
    private final RefreshTokenRepository refreshTokenRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final AddressRepository addressRepository;
    private final WishlistRepository wishlistRepository;
    private final CartRepository cartRepository;
    private final AuditService auditService;

    public UserAccountServiceImpl(UserRepository userRepository, RoleRepository roleRepository,
                                  ConsentRecordRepository consentRepository,
                                  com.farmers2customers.common.event.DomainEvents domainEvents,
                                  RefreshTokenRepository refreshTokenRepository,
                                  DeviceTokenRepository deviceTokenRepository,
                                  AddressRepository addressRepository,
                                  WishlistRepository wishlistRepository,
                                  CartRepository cartRepository,
                                  AuditService auditService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.consentRepository = consentRepository;
        this.domainEvents = domainEvents;
        this.refreshTokenRepository = refreshTokenRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.addressRepository = addressRepository;
        this.wishlistRepository = wishlistRepository;
        this.cartRepository = cartRepository;
        this.auditService = auditService;
    }

    @Override
    public Optional<UserAccount> findByPhone(String phone) {
        return userRepository.findByPhoneWithRoles(phone).map(this::toAccount);
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
        return userRepository.findByEmailWithRoles(email).map(this::toAccount);
    }

    @Override
    public Optional<UserAccount> findById(Long id) {
        return userRepository.findByIdWithRoles(id).map(this::toAccount);
    }

    @Override
    @Transactional
    public UserAccount findOrCreateCustomerByPhone(String phone) {
        return userRepository.findByPhoneWithRoles(phone)
                .map(u -> {
                    if (u.getPhoneVerifiedAt() == null) {
                        u.setPhoneVerifiedAt(Instant.now());
                        userRepository.save(u);
                    }
                    return toAccount(u);
                })
                .orElseGet(() -> {
                    User user = new User(UserType.CUSTOMER);
                    user.setPhone(phone);
                    user.setPhoneVerifiedAt(Instant.now());
                    Role customerRole = roleRepository.findByCode(ROLE_CUSTOMER)
                            .orElseThrow(() -> new IllegalStateException("CUSTOMER role not seeded"));
                    user.addRole(customerRole);
                    User saved = userRepository.save(user);
                    domainEvents.emit(new com.farmers2customers.common.event.CustomerRegisteredEvent(
                            saved.getId(), "SMS"), "USER", String.valueOf(saved.getId()));
                    return toAccount(saved);
                });
    }

    @Override
    @Transactional
    public UserAccount findOrCreateCustomerByEmail(String email) {
        String normalized = email.trim().toLowerCase();
        return userRepository.findByEmailWithRoles(normalized)
                .map(u -> {
                    if (u.getEmailVerifiedAt() == null) {
                        // Email exists but ownership was never proven — refuse
                        // rather than risk account takeover via email OTP.
                        throw ApiException.conflict(ErrorCode.CONFLICT,
                                "This email is registered but not verified. "
                                        + "Sign in with your phone number to verify it.");
                    }
                    return toAccount(u);
                })
                .orElseGet(() -> {
                    User user = new User(UserType.CUSTOMER);
                    user.setEmail(normalized);
                    user.setEmailVerifiedAt(Instant.now());
                    Role customerRole = roleRepository.findByCode(ROLE_CUSTOMER)
                            .orElseThrow(() -> new IllegalStateException("CUSTOMER role not seeded"));
                    user.addRole(customerRole);
                    User saved = userRepository.save(user);
                    domainEvents.emit(new com.farmers2customers.common.event.CustomerRegisteredEvent(
                            saved.getId(), "EMAIL"), "USER", String.valueOf(saved.getId()));
                    return toAccount(saved);
                });
    }

    @Override
    @Transactional
    public void recordConsent(Long userId, String consentType, boolean granted, String source, String ipAddress) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));
        consentRepository.save(new ConsentRecord(user.getId(), consentType, granted, source, ipAddress));
        if (ConsentRecord.MARKETING.equals(consentType)) {
            user.setMarketingConsent(granted);
            userRepository.save(user);
        }
    }

    @Override
    @Transactional
    public void touchLastLogin(Long userId) {
        userRepository.findById(userId).ifPresent(u -> {
            u.setLastLoginAt(Instant.now());
            userRepository.save(u);
        });
    }

    @Override
    @Transactional
    public UserAccount updateProfile(Long userId, String fullName, String email, Boolean marketingConsent) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));
        if (fullName != null && !fullName.isBlank()) {
            user.setFullName(fullName.trim());
        }
        if (email != null && !email.isBlank()) {
            String normalized = email.trim().toLowerCase();
            if (!normalized.equalsIgnoreCase(user.getEmail())
                    && userRepository.existsByEmailIgnoreCase(normalized)) {
                throw ApiException.conflict(ErrorCode.CONFLICT, "A user with this email already exists");
            }
            user.setEmail(normalized);
            user.setEmailVerifiedAt(null);
        }
        if (marketingConsent != null && marketingConsent != user.isMarketingConsent()) {
            user.setMarketingConsent(marketingConsent);
            // DPDP: consent changes must leave an auditable record
            consentRepository.save(new ConsentRecord(user.getId(), ConsentRecord.MARKETING,
                    marketingConsent, "PROFILE", null));
        }
        return toAccount(userRepository.save(user));
    }

    @Override
    @Transactional(readOnly = true)
    public com.farmers2customers.user.dto.NotificationPrefsDto notificationPrefs(Long userId) {
        User u = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));
        return toPrefs(u);
    }

    @Override
    @Transactional
    public com.farmers2customers.user.dto.NotificationPrefsDto updateNotificationPrefs(
            Long userId, com.farmers2customers.user.dto.NotificationPrefsUpdate req) {
        User u = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));
        u.setNotifyOrderUpdates(req.orderUpdates());
        u.setNotifyDeliveryUpdates(req.deliveryUpdates());
        u.setNotifyPaymentUpdates(req.paymentUpdates());
        u.setNotifyRefundUpdates(req.refundUpdates());
        u.setNotifyPromotions(req.promotions());
        u.setNotifyNewProducts(req.newProducts());
        u.setNotifyAnnouncements(req.announcements());
        u.setNotifySupportUpdates(req.supportUpdates());
        return toPrefs(userRepository.save(u));
    }

    private static com.farmers2customers.user.dto.NotificationPrefsDto toPrefs(User u) {
        return new com.farmers2customers.user.dto.NotificationPrefsDto(
                u.isNotifyOrderUpdates(), u.isNotifyDeliveryUpdates(), u.isNotifyPaymentUpdates(),
                u.isNotifyRefundUpdates(), u.isNotifyPromotions(), u.isNotifyNewProducts(),
                u.isNotifyAnnouncements(), u.isNotifySupportUpdates(), u.isMarketingConsent());
    }

    @Override
    @Transactional
    public void requestAccountDeletion(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));
        if (user.getStatus() == UserStatus.DELETED) {
            return;
        }
        user.setStatus(UserStatus.DELETED);
        user.setPhone(null);
        user.setEmail(null);
        user.setFullName("Deleted User");
        user.setEmailVerifiedAt(null);
        user.setNotifyOrderUpdates(false);
        user.setNotifyDeliveryUpdates(false);
        user.setNotifyPaymentUpdates(false);
        user.setNotifyRefundUpdates(false);
        user.setNotifyPromotions(false);
        user.setNotifyNewProducts(false);
        user.setNotifyAnnouncements(false);
        user.setMarketingConsent(false);
        userRepository.save(user);

        refreshTokenRepository.findByUserIdAndRevokedAtIsNull(userId)
                .forEach(t -> {
                    t.revoke();
                    refreshTokenRepository.save(t);
                });
        deviceTokenRepository.deleteByUserId(userId);
        cartRepository.findByUserId(userId).ifPresent(cartRepository::delete);
        wishlistRepository.findByUserId(userId).ifPresent(wishlistRepository::delete);
        Instant now = Instant.now();
        addressRepository.findByUserIdAndDeletedAtIsNullOrderByIsDefaultDescCreatedAtAsc(userId)
                .forEach(a -> {
                    a.setDeletedAt(now);
                    a.setDefault(false);
                    addressRepository.save(a);
                });
        auditService.recordAuth("ACCOUNT_DELETED", userId, null, null, null);
    }

    /** For status enforcement: throws when the account is not ACTIVE. */
    @Transactional(readOnly = true)
    public void requireActive(Long userId) {
        UserAccount account = findById(userId)
                .orElseThrow(() -> ApiException.unauthorized(ErrorCode.UNAUTHENTICATED, "Account not found"));
        if (!account.isActive()) {
            throw ApiException.forbidden(ErrorCode.ACCOUNT_DISABLED, "Account is disabled");
        }
    }

    private UserAccount toAccount(User u) {
        Set<String> roleCodes = u.getRoles().stream()
                .map(Role::getCode)
                .collect(Collectors.toSet());
        return new UserAccount(u.getId(), u.getUserType().name(), u.getStatus().name(),
                u.getFullName(), u.getPhone(), u.getEmail(), u.getPasswordHash(), roleCodes);
    }

    /** Used by the bootstrap runner and future admin user management. */
    @Transactional
    public User createStaffUser(String email, String passwordHash, String fullName, String roleCode) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict(ErrorCode.CONFLICT, "A user with this email already exists");
        }
        Role role = roleRepository.findByCode(roleCode)
                .orElseThrow(() -> new IllegalArgumentException("Unknown role: " + roleCode));
        User user = new User(UserType.STAFF);
        user.setEmail(email.trim().toLowerCase());
        user.setPasswordHash(passwordHash);
        user.setFullName(fullName);
        user.setStatus(UserStatus.ACTIVE);
        user.addRole(role);
        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public boolean existsUserWithRole(String roleCode) {
        return userRepository.existsByRolesCode(roleCode);
    }
}
