package com.farmers2customers.user.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmers2customers.auth.service.EmailSender;
import com.farmers2customers.auth.service.TokenService;
import com.farmers2customers.common.error.ApiException;
import com.farmers2customers.common.error.ErrorCode;
import com.farmers2customers.user.entity.EmailVerificationToken;
import com.farmers2customers.user.entity.User;
import com.farmers2customers.user.repository.EmailVerificationTokenRepository;
import com.farmers2customers.user.repository.UserRepository;

/**
 * Optional profile-email ownership verification. Email is never a login
 * credential — verification only unlocks email-based transactional
 * communication (delivery confirmation, feedback requests). Tokens are
 * single-use, expire after 24h, and only their SHA-256 hash is persisted.
 */
@Service
public class EmailVerificationService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration TOKEN_TTL = Duration.ofHours(24);
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);

    private final EmailVerificationTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final EmailSender emailSender;
    private final String customerWebUrl;

    public EmailVerificationService(EmailVerificationTokenRepository tokenRepository,
                                    UserRepository userRepository, EmailSender emailSender,
                                    @Value("${f2c.web.customer-url:http://localhost:5173}")
                                    String customerWebUrl) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.emailSender = emailSender;
        this.customerWebUrl = customerWebUrl;
    }

    /** Sends a verification link to the user's current profile email. */
    @Transactional
    public void requestVerification(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "User not found"));
        String email = user.getEmail();
        if (email == null || email.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Add an email address to your profile before verifying it");
        }
        tokenRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .findFirst()
                .filter(t -> t.getCreatedAt().isAfter(Instant.now().minus(RESEND_COOLDOWN)))
                .ifPresent(t -> {
                    throw new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                            ErrorCode.RATE_LIMITED,
                            "Please wait before requesting another verification email");
                });

        String raw = newToken();
        tokenRepository.save(new EmailVerificationToken(userId, email,
                TokenService.sha256Hex(raw), Instant.now().plus(TOKEN_TTL)));

        String link = customerWebUrl + "/verify-email?token=" + raw;
        emailSender.send(EmailSender.Message.of(email,
                "Verify your Farmers2Customers email",
                "Hi" + (user.getFullName() != null && !user.getFullName().isBlank()
                        ? " " + user.getFullName() : "") + ",\n\n"
                        + "Confirm this email address for your Farmers2Customers account "
                        + "by opening the link below (valid for 24 hours):\n\n"
                        + link + "\n\n"
                        + "If you did not request this, you can ignore this email — "
                        + "your email stays unverified and unused for communications.\n\n"
                        + "— Farmers2Customers"));
    }

    /** Confirms a verification token and marks the email verified. */
    @Transactional
    public void confirmVerification(Long userId, String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR, "Verification token is required");
        }
        EmailVerificationToken token = tokenRepository
                .findByTokenHash(TokenService.sha256Hex(rawToken.trim()))
                .orElseThrow(() -> ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                        "Invalid or expired verification link"));
        if (!token.getUserId().equals(userId) || !token.isUsable(Instant.now())) {
            throw ApiException.badRequest(ErrorCode.VALIDATION_ERROR,
                    "Invalid or expired verification link");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound(ErrorCode.NOT_FOUND, "User not found"));
        // The token is bound to the email it was issued for; if the profile
        // email changed since, the pending verification no longer applies.
        if (user.getEmail() == null
                || !user.getEmail().equalsIgnoreCase(token.getEmail())) {
            throw ApiException.conflict(ErrorCode.CONFLICT,
                    "Your profile email changed — request a new verification link");
        }
        token.consume();
        tokenRepository.save(token);
        user.setEmailVerifiedAt(Instant.now());
        userRepository.save(user);
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
