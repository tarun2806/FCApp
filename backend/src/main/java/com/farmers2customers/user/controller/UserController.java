package com.farmers2customers.user.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmers2customers.auth.dto.UserProfileDto;
import com.farmers2customers.auth.service.ProfileAssembler;
import com.farmers2customers.common.security.AppUserPrincipal;
import com.farmers2customers.user.dto.AddressInput;
import com.farmers2customers.user.dto.AddressResponse;
import com.farmers2customers.user.dto.ProfileUpdateRequest;
import com.farmers2customers.user.service.AddressService;
import com.farmers2customers.user.service.UserAccountService;

import jakarta.validation.Valid;

/** Authenticated customer self-service: profile and addresses (contract §users/addresses). */
@RestController
@RequestMapping("/api/v1")
public class UserController {

    private final UserAccountService userAccountService;
    private final ProfileAssembler profileAssembler;
    private final AddressService addressService;
    private final com.farmers2customers.user.service.EmailVerificationService emailVerificationService;

    public UserController(UserAccountService userAccountService, ProfileAssembler profileAssembler,
                          AddressService addressService,
                          com.farmers2customers.user.service.EmailVerificationService emailVerificationService) {
        this.userAccountService = userAccountService;
        this.profileAssembler = profileAssembler;
        this.addressService = addressService;
        this.emailVerificationService = emailVerificationService;
    }

    @GetMapping("/users/me")
    public UserProfileDto me(@AuthenticationPrincipal AppUserPrincipal principal) {
        return profileAssembler.toProfile(principal.userId());
    }

    @org.springframework.web.bind.annotation.PatchMapping("/users/me")
    public UserProfileDto updateMe(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @Valid @RequestBody ProfileUpdateRequest req) {
        userAccountService.updateProfile(principal.userId(), req.fullName(), req.email(),
                req.marketingConsent());
        return profileAssembler.toProfile(principal.userId());
    }

    /** Sends a verification link to the profile email (optional field). */
    @PostMapping("/users/me/email/verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestEmailVerification(@AuthenticationPrincipal AppUserPrincipal principal) {
        emailVerificationService.requestVerification(principal.userId());
    }

    /** Confirms email ownership via the token from the emailed link. */
    @PostMapping("/users/me/email/verification/confirm")
    public UserProfileDto confirmEmailVerification(@AuthenticationPrincipal AppUserPrincipal principal,
                                                   @Valid @RequestBody EmailVerificationConfirmRequest req) {
        emailVerificationService.confirmVerification(principal.userId(), req.token());
        return profileAssembler.toProfile(principal.userId());
    }

    public record EmailVerificationConfirmRequest(@jakarta.validation.constraints.NotBlank String token) {}

    @DeleteMapping("/users/me")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void deleteMe(@AuthenticationPrincipal AppUserPrincipal principal) {
        userAccountService.requestAccountDeletion(principal.userId());
    }

    @GetMapping("/users/me/notification-preferences")
    public com.farmers2customers.user.dto.NotificationPrefsDto notificationPrefs(
            @AuthenticationPrincipal AppUserPrincipal principal) {
        return userAccountService.notificationPrefs(principal.userId());
    }

    @org.springframework.web.bind.annotation.PatchMapping("/users/me/notification-preferences")
    public com.farmers2customers.user.dto.NotificationPrefsDto updateNotificationPrefs(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @Valid @RequestBody com.farmers2customers.user.dto.NotificationPrefsUpdate req) {
        return userAccountService.updateNotificationPrefs(principal.userId(), req);
    }

    @GetMapping("/addresses")
    public java.util.Map<String, List<AddressResponse>> listAddresses(
            @AuthenticationPrincipal AppUserPrincipal principal) {
        return java.util.Map.of("content", addressService.listForUser(principal.userId()));
    }

    @PostMapping("/addresses")
    public ResponseEntity<AddressResponse> createAddress(@AuthenticationPrincipal AppUserPrincipal principal,
                                                         @Valid @RequestBody AddressInput input) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(addressService.create(principal.userId(), input));
    }

    @GetMapping("/addresses/{id}")
    public AddressResponse getAddress(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @PathVariable Long id) {
        return addressService.get(principal.userId(), id);
    }

    @PutMapping("/addresses/{id}")
    public AddressResponse updateAddress(@AuthenticationPrincipal AppUserPrincipal principal,
                                         @PathVariable Long id,
                                         @Valid @RequestBody AddressInput input) {
        return addressService.update(principal.userId(), id, input);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable Long id) {
        addressService.delete(principal.userId(), id);
    }

    @PostMapping("/addresses/{id}/default")
    public AddressResponse setDefault(@AuthenticationPrincipal AppUserPrincipal principal,
                                      @PathVariable Long id) {
        return addressService.setDefault(principal.userId(), id);
    }
}
